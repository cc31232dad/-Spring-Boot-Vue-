package com.agromall.seckill;

import com.agromall.platform.domain.PlatformInventory;
import com.agromall.platform.infrastructure.PlatformInventoryMapper;
import com.agromall.product.domain.Product;
import com.agromall.product.infrastructure.ProductMapper;
import com.agromall.common.exception.BusinessException;
import com.agromall.seckill.api.SeckillRequest;
import com.agromall.seckill.api.SeckillRushResult;
import com.agromall.seckill.application.SeckillAsyncService;
import com.agromall.seckill.application.SeckillRedisReservation;
import com.agromall.seckill.application.SeckillService;
import com.agromall.seckill.config.SeckillMessagingConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import com.agromall.seckill.api.SeckillRushMessage;

import org.springframework.test.annotation.DirtiesContext;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.doAnswer;

@SpringBootTest(properties = {
        "agromall.seckill.publisher-enabled=true",
        "spring.rabbitmq.listener.simple.auto-startup=true"
})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class SeckillRabbitIntegrationTest {
    @MockitoSpyBean SeckillAsyncService asyncService;
    @Autowired SeckillService service;
    @Autowired ProductMapper products;
    @Autowired PlatformInventoryMapper inventory;
    @Autowired SeckillRedisReservation reservation;
    @Autowired StringRedisTemplate redis;
    @Autowired JdbcTemplate jdbc;
    @Autowired RabbitAdmin rabbitAdmin;
    @Autowired RabbitTemplate rabbitTemplate;
    @Autowired org.springframework.transaction.PlatformTransactionManager transactionManager;
    Product product;

    @BeforeEach
    void prepare() {
        rabbitAdmin.purgeQueue(SeckillMessagingConfig.ORDER_QUEUE);
        rabbitAdmin.purgeQueue(SeckillMessagingConfig.DEAD_LETTER_QUEUE);
        Product source = Product.create(1L, 1L, "真实消息秒杀苹果", "测试", BigDecimal.TEN, 0, "测试产地", "/uploads/apple.png");
        product = Product.createPlatformSeckill(source, 1L);
        products.insert(product);
        var stock = new PlatformInventory();
        stock.setPlatformProductId(product.getId());
        stock.setAvailableStock(10);
        stock.setActivityReservedStock(0);
        stock.setOrderLockedStock(0);
        stock.setVersion(0L);
        inventory.insert(stock);
    }

    @AfterEach
    void clean() {
        jdbc.update("DELETE r FROM seckill_rush_requests r JOIN seckill_activity a ON a.id=r.activity_id WHERE a.product_id=?", product.getId());
        jdbc.update("DELETE oi FROM order_items oi JOIN orders o ON o.id=oi.order_id JOIN seckill_orders so ON so.order_id=o.id JOIN seckill_activity a ON a.id=so.activity_id WHERE a.product_id=?", product.getId());
        jdbc.update("DELETE o FROM orders o JOIN seckill_orders so ON so.order_id=o.id JOIN seckill_activity a ON a.id=so.activity_id WHERE a.product_id=?", product.getId());
        jdbc.update("DELETE so FROM seckill_orders so JOIN seckill_activity a ON a.id=so.activity_id WHERE a.product_id=?", product.getId());
        jdbc.update("DELETE FROM platform_stock_ledger WHERE platform_product_id=?", product.getId());
        jdbc.queryForList("SELECT id FROM seckill_activity WHERE product_id=?", product.getId()).forEach(row -> {
            Long id = ((Number) row.get("id")).longValue();
            redis.delete(List.of(reservation.stockKey(id), reservation.buyersKey(id)));
        });
        jdbc.update("DELETE FROM seckill_activity WHERE product_id=?", product.getId());
        jdbc.update("DELETE FROM platform_inventory WHERE platform_product_id=?", product.getId());
        products.deleteById(product.getId());
    }

    @Test
    void deadLetterCompensationSurvivesAnEntireRetryCycleOfInfrastructureFailure() throws Exception {
        var activity = service.createActivity(1L, true, product.getId(), BigDecimal.ONE, 5, 1,
                LocalDateTime.now().plusMinutes(5), LocalDateTime.now().plusHours(1));
        service.publish(activity.getId());
        jdbc.update("UPDATE seckill_activity SET start_at=? WHERE id=?", LocalDateTime.now().minusMinutes(1), activity.getId());
        // Commit as QUEUED so the outbox publisher cannot race with this DLQ delivery.
        var accepted = new org.springframework.transaction.support.TransactionTemplate(transactionManager).execute(status -> {
            var result = asyncService.submit(activity.getId(), 650L,
                    new SeckillRequest("补偿买家", "13800000000", "消息恢复测试地址"));
            jdbc.update("UPDATE seckill_rush_requests SET status='QUEUED' WHERE request_id=?", result.requestId());
            return result;
        });
        var attempts = new java.util.concurrent.atomic.AtomicInteger();
        doAnswer(invocation -> {
            if (attempts.incrementAndGet() <= 5) throw new RedisConnectionFailureException("temporary test outage");
            return invocation.callRealMethod();
        }).when(asyncService).fail(eq(accepted.requestId()), anyString());
        rabbitTemplate.convertAndSend(SeckillMessagingConfig.DEAD_LETTER_EXCHANGE,
                SeckillMessagingConfig.DEAD_LETTER_ROUTING_KEY, new SeckillRushMessage(accepted.requestId()));
        long deadline = System.currentTimeMillis() + 20000;
        while (!"FAILED".equals(asyncService.getResult(accepted.requestId(), 650L).status())
                && System.currentTimeMillis() < deadline) Thread.sleep(100);
        assertThat(asyncService.getResult(accepted.requestId(), 650L).status()).isEqualTo("FAILED");
        assertThat(attempts.get()).isGreaterThan(5);
        assertThat(inventory.findByProductId(product.getId()).getOrderLockedStock()).isZero();
        assertThat(redis.opsForValue().get(reservation.stockKey(activity.getId()))).isEqualTo("5");
    }

    @Test
    void rabbitOutboxAndListenerCreateRealOrder() throws Exception {
        var activity = service.createActivity(1L, true, product.getId(), BigDecimal.ONE, 5, 1,
                LocalDateTime.now().plusMinutes(5), LocalDateTime.now().plusHours(1));
        service.publish(activity.getId());
        jdbc.update("UPDATE seckill_activity SET start_at=? WHERE id=?", LocalDateTime.now().minusMinutes(1), activity.getId());
        var accepted = asyncService.submit(activity.getId(), 600L,
                new SeckillRequest("消息买家", "13800000000", "RabbitMQ 测试地址"));
        var result = accepted;
        long deadline = System.currentTimeMillis() + 20000;
        while (!"SUCCESS".equals(result.status()) && !"FAILED".equals(result.status()) && System.currentTimeMillis() < deadline) {
            Thread.sleep(100);
            result = asyncService.getResult(accepted.requestId(), 600L);
        }
        assertThat(result.status()).isEqualTo("SUCCESS");
        assertThat(result.orderId()).isNotNull();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM seckill_orders WHERE activity_id=?", Integer.class, activity.getId())).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT status FROM seckill_rush_requests WHERE request_id=?", String.class, accepted.requestId())).isEqualTo("SUCCESS");
        System.out.printf("RABBIT_ASYNC_SECKILL request=%s status=SUCCESS order=%d%n", accepted.requestId(), result.orderId());
    }

    @Test
    void oneHundredConcurrentSubmissionsSettleThroughRealRabbitWithoutOverselling() throws Exception {
        jdbc.update("UPDATE platform_inventory SET available_stock=100 WHERE platform_product_id=?", product.getId());
        var activity = service.createActivity(1L, true, product.getId(), BigDecimal.ONE, 50, 1,
                LocalDateTime.now().plusMinutes(5), LocalDateTime.now().plusHours(1));
        service.publish(activity.getId());
        jdbc.update("UPDATE seckill_activity SET start_at=? WHERE id=?", LocalDateTime.now().minusMinutes(1), activity.getId());
        var latch = new CountDownLatch(1);
        long startedAt = System.nanoTime();
        List<SeckillRushResult> accepted = new ArrayList<>();
        try (var pool = Executors.newFixedThreadPool(100)) {
            var tasks = new ArrayList<Future<SeckillRushResult>>();
            for (long buyer = 1000; buyer < 1100; buyer++) {
                long buyerId = buyer;
                tasks.add(pool.submit(() -> {
                    latch.await();
                    try {
                        return asyncService.submit(activity.getId(), buyerId,
                                new SeckillRequest("压测买家", "13800000000", "并发测试地址"));
                    } catch (BusinessException exception) {
                        return null;
                    }
                }));
            }
            latch.countDown();
            for (var task : tasks) {
                var result = task.get(60, TimeUnit.SECONDS);
                if (result != null) accepted.add(result);
            }
        }
        long submittedAt = System.nanoTime();
        assertThat(accepted).hasSize(50);
        assertThat(accepted.stream().map(SeckillRushResult::requestId)).doesNotHaveDuplicates();

        int terminal = 0;
        long deadline = System.currentTimeMillis() + 60000;
        while (terminal < 50 && System.currentTimeMillis() < deadline) {
            Thread.sleep(100);
            terminal = jdbc.queryForObject("SELECT COUNT(*) FROM seckill_rush_requests WHERE activity_id=? AND status IN ('SUCCESS','FAILED')",
                    Integer.class, activity.getId());
        }
        long finishedAt = System.nanoTime();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM seckill_rush_requests WHERE activity_id=? AND status='SUCCESS'", Integer.class, activity.getId())).isEqualTo(50);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM seckill_rush_requests WHERE activity_id=? AND status='FAILED'", Integer.class, activity.getId())).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM seckill_orders WHERE activity_id=?", Integer.class, activity.getId())).isEqualTo(50);
        assertThat(jdbc.queryForObject("SELECT COUNT(DISTINCT buyer_id) FROM seckill_orders WHERE activity_id=?", Integer.class, activity.getId())).isEqualTo(50);
        assertThat(service.get(activity.getId()).getRemainingStock()).isZero();
        assertThat(redis.opsForValue().get(reservation.stockKey(activity.getId()))).isEqualTo("0");
        var stock = inventory.findByProductId(product.getId());
        assertThat(stock.getAvailableStock()).isEqualTo(50);
        assertThat(stock.getActivityReservedStock()).isZero();
        assertThat(stock.getOrderLockedStock()).isEqualTo(50);
        System.out.printf("ASYNC_RABBIT_LOAD buyers=100 accepted=50 rejected=50 orders=50 submit_ms=%d settle_ms=%d remaining=0%n",
                (submittedAt - startedAt) / 1_000_000, (finishedAt - startedAt) / 1_000_000);
    }
}
