package com.agromall.seckill;

import com.agromall.common.exception.BusinessException;
import com.agromall.order.application.OrderService;
import com.agromall.order.api.OrderView;
import com.agromall.order.domain.Order;
import com.agromall.order.domain.OrderItem;
import com.agromall.order.infrastructure.OrderMapper;
import com.agromall.order.infrastructure.OrderItemMapper;
import com.agromall.platform.domain.PlatformInventory;
import com.agromall.platform.infrastructure.PlatformInventoryMapper;
import com.agromall.product.domain.Product;
import com.agromall.product.infrastructure.ProductMapper;
import com.agromall.seckill.api.SeckillRequest;
import com.agromall.seckill.application.*;
import com.agromall.seckill.domain.SeckillActivity;
import com.agromall.seckill.infrastructure.SeckillActivityMapper;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.*;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import com.agromall.auth.security.JwtService;
import com.agromall.user.domain.User;
import com.agromall.user.infrastructure.UserMapper;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class SeckillLifecycleIntegrationTest {
    @Autowired SeckillService service;
    @Autowired OrderService orders;
    @Autowired OrderMapper orderMapper;
    @Autowired OrderItemMapper orderItemMapper;
    @Autowired SeckillActivityMapper activities;
    @Autowired ProductMapper products;
    @Autowired PlatformInventoryMapper inventory;
    @Autowired JdbcTemplate jdbc;
    @Autowired StringRedisTemplate redis;
    @Autowired PlatformTransactionManager transactionManager;
    @Autowired MockMvc mvc;
    @Autowired JwtService jwt;
    @Autowired UserMapper userMapper;
    @MockitoSpyBean SeckillRedisReservation reservation;
    Product product;
    List<Long> ids=new ArrayList<>();
    SeckillRequest request=new SeckillRequest("买家","13800000000","测试地址");

    @BeforeEach void prepare() {
        Product source=Product.create(1L,1L,"隔离秒杀苹果","测试",BigDecimal.TEN,0,"测试产地","/uploads/apple.png");
        product=Product.createPlatformSeckill(source,1L); products.insert(product);
        var stock=new PlatformInventory(); stock.setPlatformProductId(product.getId()); stock.setAvailableStock(10);
        stock.setActivityReservedStock(0); stock.setOrderLockedStock(0); stock.setVersion(0L); inventory.insert(stock);
    }
    @AfterEach void clean() {
        reset(reservation);
        for (Long id:ids) { redis.delete(List.of(reservation.stockKey(id),reservation.buyersKey(id))); }
        jdbc.update("DELETE oi FROM order_items oi JOIN orders o ON o.id=oi.order_id JOIN seckill_orders so ON so.order_id=o.id JOIN seckill_activity a ON a.id=so.activity_id WHERE a.product_id=?",product.getId());
        jdbc.update("DELETE o FROM orders o JOIN seckill_orders so ON so.order_id=o.id JOIN seckill_activity a ON a.id=so.activity_id WHERE a.product_id=?",product.getId());
        jdbc.update("DELETE so FROM seckill_orders so JOIN seckill_activity a ON a.id=so.activity_id WHERE a.product_id=?",product.getId());
        jdbc.update("DELETE FROM platform_stock_ledger WHERE platform_product_id=?",product.getId());
        jdbc.update("DELETE FROM seckill_activity WHERE product_id=?",product.getId());
        jdbc.update("DELETE FROM platform_inventory WHERE platform_product_id=?",product.getId());
        products.deleteById(product.getId());
    }
    SeckillActivity draft() {
        var activity=service.createActivity(1L,true,product.getId(),BigDecimal.ONE,5,1,
                LocalDateTime.now().plusMinutes(5),LocalDateTime.now().plusHours(1));
        ids.add(activity.getId()); return activity;
    }
    SeckillActivity running() {
        var activity=draft(); service.publish(activity.getId());
        jdbc.update("UPDATE seckill_activity SET start_at=? WHERE id=?",LocalDateTime.now().minusMinutes(1),activity.getId());
        return service.get(activity.getId());
    }
    int available() { return inventory.findByProductId(product.getId()).getAvailableStock(); }
    int remaining(Long id) { return service.get(id).getRemainingStock(); }
    int redisStock(Long id) { return Integer.parseInt(redis.opsForValue().get(reservation.stockKey(id))); }

    @Test void actualBuyerCancelRestoresActivityAndKeepsParticipation() {
        var activity=running(); OrderView order=service.rush(activity.getId(),101L,request);
        assertThat(order.sellerType()).isEqualTo("PLATFORM"); assertThat(order.platformBusinessId()).isEqualTo(1L);
        assertThat(orders.getMyOrder(101L,order.id()).sellerType()).isEqualTo("PLATFORM");
        orders.cancel(101L,order.id());
        assertThat(remaining(activity.getId())).isEqualTo(5); assertThat(redisStock(activity.getId())).isEqualTo(5);
        assertThat(redis.opsForSet().isMember(reservation.buyersKey(activity.getId()),"101")).isTrue();
        assertThatThrownBy(() -> service.rush(activity.getId(),101L,request)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> orders.cancel(101L,order.id())).isInstanceOf(BusinessException.class);
        assertThat(available()).isEqualTo(5);
        service.end(activity.getId()); assertThat(available()).isEqualTo(10);
    }
    @Test void expiredCancelRestoresAvailableAndEndOnlyReleasesUnsoldStock() {
        var activity=running(); var order=service.rush(activity.getId(),102L,request);
        jdbc.update("UPDATE seckill_activity SET end_at=? WHERE id=?",LocalDateTime.now().minusSeconds(1),activity.getId());
        orders.cancel(102L,order.id()); assertThat(available()).isEqualTo(6);
        service.cancelExpired(); assertThat(available()).isEqualTo(10);
        assertThat(inventory.findByProductId(product.getId()).getOrderLockedStock()).isZero();
        service.end(activity.getId()); assertThat(available()).isEqualTo(10);
    }
    @Test void publishedCancellationReleasesOnlyActivityInventory() {
        var activity=running(); var order=service.rush(activity.getId(),103L,request);
        service.cancelActivity(activity.getId()); assertThat(available()).isEqualTo(9);
        orders.shipPlatformOrder(order.id()); assertThat(available()).isEqualTo(9);
        assertThat(inventory.findByProductId(product.getId()).getOrderLockedStock()).isZero();
        assertThatThrownBy(() -> orders.cancel(103L,order.id())).isInstanceOf(BusinessException.class);
        orders.complete(103L,order.id());
    }
    @Test void failedRedisWarmupRollsBackPublishedStateAndInventory() {
        var activity=draft(); doThrow(new IllegalStateException("test Redis failure")).when(reservation).warmStock(activity.getId(),5);
        assertThatThrownBy(() -> service.publish(activity.getId())).isInstanceOf(IllegalStateException.class);
        assertThat(service.get(activity.getId()).getStatus()).isEqualTo("DRAFT"); assertThat(available()).isEqualTo(10);
        assertThat(redis.hasKey(reservation.stockKey(activity.getId()))).isFalse();
    }
    @Test void rollbackCleanupCannotDeleteConcurrentSuccessfulPublishStock() throws Exception {
        var activity=draft(); var cleaning=new CountDownLatch(1); var proceed=new CountDownLatch(1);
        var warmCalls=new java.util.concurrent.atomic.AtomicInteger();
        doAnswer(call -> { call.callRealMethod(); if (warmCalls.incrementAndGet()==1) throw new IllegalStateException("warm failed"); return null; })
                .when(reservation).warmStock(activity.getId(),5);
        doAnswer(call -> { cleaning.countDown(); assertThat(proceed.await(10,TimeUnit.SECONDS)).isTrue(); call.callRealMethod(); return null; })
                .when(reservation).closeActivity(activity.getId());
        try(var pool=Executors.newFixedThreadPool(2)) {
            var failed=pool.submit(() -> { try { service.publish(activity.getId()); } catch(IllegalStateException expected) { } });
            assertThat(cleaning.await(10,TimeUnit.SECONDS)).isTrue();
            var retry=pool.submit(() -> service.publish(activity.getId()));
            assertThatThrownBy(() -> retry.get(1,TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class);
            proceed.countDown(); failed.get(10,TimeUnit.SECONDS); retry.get(10,TimeUnit.SECONDS);
        }
        assertThat(service.get(activity.getId()).getStatus()).isEqualTo("PUBLISHED");
        assertThat(redis.opsForValue().get(reservation.stockKey(activity.getId()))).isEqualTo("5");
    }
    @Test void concurrentPublishAllowsOnlyOneProductActivity() throws Exception {
        var first=draft(); var second=draft();
        var results=race(() -> service.publish(first.getId()), () -> service.publish(second.getId()));
        assertThat(results).containsExactlyInAnyOrder(true,false); assertThat(available()).isEqualTo(5);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM seckill_activity WHERE product_id=? AND status='PUBLISHED'",Integer.class,product.getId())).isEqualTo(1);
    }
    @Test void reserveNetworkFailureAfterLuaExecutionRestoresStockAndBuyerEligibility() {
        var activity=running();
        doAnswer(call -> { call.callRealMethod(); throw new IllegalStateException("lost Redis response"); })
                .when(reservation).reserve(activity.getId(),105L);
        assertThatThrownBy(() -> service.rush(activity.getId(),105L,request)).isInstanceOf(IllegalStateException.class);
        assertThat(redisStock(activity.getId())).isEqualTo(5);
        assertThat(redis.opsForSet().isMember(reservation.buyersKey(activity.getId()),"105")).isFalse();
    }
    @Test void endAndBuyerCancelPreserveInventoryUnderCompetition() throws Exception {
        var activity=running(); var order=service.rush(activity.getId(),104L,request);
        assertThat(race(() -> service.end(activity.getId()), () -> orders.cancel(104L,order.id()))).containsOnly(true);
        assertThat(available()).isEqualTo(10); assertThat(inventory.findByProductId(product.getId()).getActivityReservedStock()).isZero();
        assertThat(redis.hasKey(reservation.stockKey(activity.getId()))).isFalse();
    }
    @Test void transactionFinalizationFailureAfterWarmupRollsBackRedisAndDatabase() {
        var activity=draft();
        assertThatThrownBy(() -> new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            service.publish(activity.getId());
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void beforeCommit(boolean readOnly) { throw new IllegalStateException("commit failed"); }
            });
        })).isInstanceOf(IllegalStateException.class);
        assertThat(available()).isEqualTo(10); assertThat(service.get(activity.getId()).getStatus()).isEqualTo("DRAFT");
        assertThat(redis.hasKey(reservation.stockKey(activity.getId()))).isFalse();
    }
    @Test void sameBuyerConcurrentRushCreatesExactlyOneOrder() throws Exception {
        var activity=running();
        assertThat(race(() -> service.rush(activity.getId(),107L,request), () -> service.rush(activity.getId(),107L,request)))
                .containsExactlyInAnyOrder(true,false);
        assertThat(remaining(activity.getId())).isEqualTo(4); assertThat(redisStock(activity.getId())).isEqualTo(4);
        assertThat(inventory.findByProductId(product.getId()).getOrderLockedStock()).isEqualTo(1);
    }
    @Test void multipleBuyersConcurrentRushAllowsFiveUniqueBuyersAndNeverOversells() throws Exception {
        var activity=running();
        int buyerCount=12;
        var latch=new CountDownLatch(1);
        List<Long> successfulBuyers=new ArrayList<>();
        try(var pool=Executors.newFixedThreadPool(buyerCount)) {
            var tasks=new ArrayList<Future<Long>>();
            for(long buyer=200;buyer<200+buyerCount;buyer++) {
                long buyerId=buyer;
                tasks.add(pool.submit(() -> {
                    latch.await();
                    try {
                        service.rush(activity.getId(),buyerId,request);
                        return buyerId;
                    } catch (BusinessException exception) {
                        return null;
                    }
                }));
            }
            latch.countDown();
            for(var task:tasks) {
                Long buyer=task.get(30,TimeUnit.SECONDS);
                if(buyer!=null) successfulBuyers.add(buyer);
            }
        }
        assertThat(successfulBuyers).hasSize(5).doesNotHaveDuplicates();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM seckill_orders WHERE activity_id=?",Integer.class,activity.getId())).isEqualTo(5);
        assertThat(jdbc.queryForObject("SELECT COUNT(DISTINCT buyer_id) FROM seckill_orders WHERE activity_id=?",Integer.class,activity.getId())).isEqualTo(5);
        assertThat(remaining(activity.getId())).isZero();
        assertThat(redisStock(activity.getId())).isZero();
        assertThat(redis.opsForSet().size(reservation.buyersKey(activity.getId()))).isEqualTo(5);
        var stock=inventory.findByProductId(product.getId());
        assertThat(stock.getAvailableStock()).isEqualTo(5);
        assertThat(stock.getActivityReservedStock()).isZero();
        assertThat(stock.getOrderLockedStock()).isEqualTo(5);
        System.out.printf("MULTI_BUYER_SECKILL buyers=%d success=%d failed=%d orders=5 remaining=0 locked=5%n",
                buyerCount,successfulBuyers.size(),buyerCount-successfulBuyers.size());
    }

    @Test void rushCompetingWithEndCannotLeaveActivityInventory() throws Exception {
        var activity=running();
        race(() -> service.rush(activity.getId(),108L,request), () -> service.end(activity.getId()));
        var stock=inventory.findByProductId(product.getId());
        assertThat(stock.getActivityReservedStock()).isZero();
        assertThat(stock.getAvailableStock()+stock.getOrderLockedStock()).isEqualTo(10);
        assertThat(redis.hasKey(reservation.stockKey(activity.getId()))).isFalse();
    }
    @Test void shipmentCompetingWithCancellationChangesInventoryOnlyOnce() throws Exception {
        var activity=running(); var order=service.rush(activity.getId(),109L,request);
        assertThat(race(() -> orders.shipPlatformOrder(order.id()), () -> orders.cancel(109L,order.id())))
                .containsExactlyInAnyOrder(true,false);
        assertThat(inventory.findByProductId(product.getId()).getOrderLockedStock()).isZero();
        var state=orders.getMyOrder(109L,order.id()).status();
        assertThat(remaining(activity.getId())).isEqualTo("CANCELLED".equals(state)?5:4);
    }
    @Test void oldCancelEntryAndActualEntryHaveSameStockAndQualificationRules() {
        var activity=running(); service.rush(activity.getId(),110L,request); service.cancel(activity.getId(),110L);
        assertThat(remaining(activity.getId())).isEqualTo(5); assertThat(redisStock(activity.getId())).isEqualTo(5);
        assertThatThrownBy(() -> service.rush(activity.getId(),110L,request)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.cancel(activity.getId(),110L)).isInstanceOf(BusinessException.class);
    }
    @Test void failedCancellationRedisUpdateRollsBackOrderAndStock() {
        var activity=running(); var order=service.rush(activity.getId(),111L,request);
        doAnswer(call -> { call.callRealMethod(); throw new IllegalStateException("release response lost"); })
                .when(reservation).releaseOrRestore(activity.getId(),5);
        assertThatThrownBy(() -> orders.cancel(111L,order.id())).isInstanceOf(IllegalStateException.class);
        assertThat(orders.getMyOrder(111L,order.id()).status()).isEqualTo("PENDING_SHIPMENT");
        assertThat(remaining(activity.getId())).isEqualTo(4); assertThat(redisStock(activity.getId())).isEqualTo(4);
        assertThat(inventory.findByProductId(product.getId()).getOrderLockedStock()).isEqualTo(1);
    }
    @Test void buyerCancelRebuildsMissingActivityRedisStock() {
        var activity=running(); var order=service.rush(activity.getId(),112L,request);
        redis.delete(reservation.stockKey(activity.getId()));
        orders.cancel(112L,order.id());
        assertThat(redis.opsForValue().get(reservation.stockKey(activity.getId()))).isEqualTo("5");
        assertThat(redis.opsForSet().isMember(reservation.buyersKey(activity.getId()),"112")).isTrue();
    }
    @Test void legacyMultiplePublishedActivitiesMigrationReturnsSharedPoolOnlyOnce() throws Exception {
        var first=draft(); var second=draft();
        jdbc.update("UPDATE seckill_activity SET status='PUBLISHED',remaining_stock=8 WHERE product_id=?",product.getId());
        jdbc.update("UPDATE platform_inventory SET available_stock=0,activity_reserved_stock=8,order_locked_stock=2 WHERE platform_product_id=?",product.getId());
        var script=new ClassPathResource("db/migration/V12__legacy_activity_inventory_reconciliation.sql");
        if (script.exists()) try(var connection=jdbc.getDataSource().getConnection()) { ScriptUtils.executeSqlScript(connection,script); }
        assertThat(service.get(first.getId()).getStatus()).isEqualTo("ENDED");
        assertThat(service.get(second.getId()).getRemainingStock()).isZero();
        var stock=inventory.findByProductId(product.getId());
        assertThat(stock.getAvailableStock()).isEqualTo(8); assertThat(stock.getActivityReservedStock()).isZero();
        assertThat(stock.getOrderLockedStock()).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM platform_stock_ledger WHERE platform_product_id=? AND type='MIGRATION_ACTIVITY_RELEASE'",Integer.class,product.getId())).isEqualTo(1);
    }
    @Test void soldOutViewUsesActualRemainingQuantity() {
        var activity=running(); for(long buyer=120;buyer<125;buyer++) service.rush(activity.getId(),buyer,request);
        var view=service.toView(service.get(activity.getId()));
        assertThat(view.totalStock()).isEqualTo(5); assertThat(view.remainingStock()).isZero();
        assertThat(view.productName()).isEqualTo(product.getName()); assertThat(view.originalPrice()).isEqualByComparingTo("10");
        assertThatThrownBy(() -> service.rush(activity.getId(),125L,request)).isInstanceOf(BusinessException.class);
        assertThat(redisStock(activity.getId())).isZero();
    }
    @Test void normalPendingPaymentOrderCanStillBeCancelled() {
        var order=Order.create("NORMAL-CANCEL-"+product.getId(),130L,131L,BigDecimal.ONE,"买家","13800000000","地址");
        order.setStatus("PENDING_PAYMENT"); orderMapper.insert(order);
        var item=OrderItem.create(order.getId(),product.getId(),"旧农户商品","/uploads/apple.png","测试",BigDecimal.ONE,1);
        orderItemMapper.insert(item);
        try {
            assertThat(orders.cancel(130L,order.getId()).status()).isEqualTo("CANCELLED");
            assertThatThrownBy(() -> orders.cancel(130L,order.getId())).isInstanceOf(BusinessException.class);
        } finally {
            orderItemMapper.deleteById(item.getId()); orderMapper.deleteById(order.getId());
        }
    }
    @Test void apiAllowsAnonymousPublishedBrowseButHidesDraftAndRequiresBuyerRole() throws Exception {
        var activity=draft();
        mvc.perform(get("/api/seckill/{id}",activity.getId())).andExpect(status().isNotFound());
        service.publish(activity.getId());
        mvc.perform(get("/api/seckill/{id}",activity.getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sellerType").value("PLATFORM"))
                .andExpect(jsonPath("$.data.productName").value(product.getName()));
        mvc.perform(post("/api/seckill/{id}/rush",activity.getId()).contentType("application/json")
                .content("{\"receiverName\":\"买家\",\"receiverPhone\":\"13800000000\",\"receiverAddress\":\"地址\"}"))
                .andExpect(status().isUnauthorized());
        var actor=User.create("unit-role","hash","13800000000");
        userMapper.insert(actor);
        try {
            for (String role:List.of("ADMIN","FARMER")) {
                jdbc.update("DELETE FROM user_roles WHERE user_id = ?", actor.getId());
                jdbc.update("INSERT INTO user_roles(user_id, role_id) SELECT ?, id FROM roles WHERE code = ?", actor.getId(), role);
                mvc.perform(post("/api/seckill/{id}/rush",activity.getId()).header("Authorization","Bearer "+jwt.issue(actor,Set.of(role)))
                        .contentType("application/json").content("{\"receiverName\":\"买家\",\"receiverPhone\":\"13800000000\",\"receiverAddress\":\"地址\"}"))
                        .andExpect(status().isForbidden());
                jdbc.update("INSERT INTO user_roles(user_id, role_id) SELECT ?, id FROM roles WHERE code = 'USER'", actor.getId());
                mvc.perform(post("/api/seckill/{id}/rush",activity.getId()).header("Authorization","Bearer "+jwt.issue(actor,Set.of("USER",role)))
                        .contentType("application/json").content("{\"receiverName\":\"买家\",\"receiverPhone\":\"13800000000\",\"receiverAddress\":\"地址\"}"))
                        .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(1014));
            }
            mvc.perform(patch("/api/admin/seckill/{id}/cancel",activity.getId())
                    .header("Authorization","Bearer "+jwt.issue(actor,Set.of("USER"))))
                    .andExpect(status().isForbidden());
        } finally {
            jdbc.update("DELETE FROM user_roles WHERE user_id = ?", actor.getId());
            userMapper.deleteById(actor.getId());
        }
    }

    @Test void superAdminCanCreatePlatformSeckillActivity() throws Exception {
        var actor = User.create("seckill_super_admin", "hash", "13800000997");
        userMapper.insert(actor);
        jdbc.update("INSERT INTO user_roles(user_id, role_id) SELECT ?, id FROM roles WHERE code = 'SUPER_ADMIN'", actor.getId());
        try {
            mvc.perform(post("/api/admin/seckill")
                            .header("Authorization", "Bearer " + jwt.issue(actor, Set.of("SUPER_ADMIN")))
                            .contentType("application/json")
                            .content("""
                                    {"productId":%d,"seckillPrice":1,"totalStock":2,"limitPerUser":1,
                                    "startAt":"%s","endAt":"%s"}
                                    """.formatted(product.getId(), LocalDateTime.now().plusMinutes(5),
                                    LocalDateTime.now().plusHours(1))))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("DRAFT"));
        } finally {
            jdbc.update("DELETE FROM user_roles WHERE user_id = ?", actor.getId());
            userMapper.deleteById(actor.getId());
        }
    }
    List<Boolean> race(Runnable one,Runnable two) throws Exception {
        var latch=new CountDownLatch(1);
        try(var pool=Executors.newFixedThreadPool(2)) {
            var tasks=List.of(one,two).stream().map(task -> pool.submit(() -> { latch.await(); try { task.run(); return true; } catch(BusinessException e) { return false; } })).toList();
            latch.countDown(); return List.of(tasks.get(0).get(20,TimeUnit.SECONDS),tasks.get(1).get(20,TimeUnit.SECONDS));
        }
    }
}
