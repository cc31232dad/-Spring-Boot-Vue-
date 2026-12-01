package com.agromall.seckill;

import com.agromall.common.exception.BusinessException;
import com.agromall.order.application.OrderService;
import com.agromall.platform.domain.PlatformInventory;
import com.agromall.platform.infrastructure.PlatformInventoryMapper;
import com.agromall.product.domain.Product;
import com.agromall.product.infrastructure.ProductMapper;
import com.agromall.seckill.api.SeckillRequest;
import com.agromall.seckill.api.SeckillRushMessage;
import com.agromall.seckill.api.SeckillRushResult;
import com.agromall.seckill.application.SeckillAsyncService;
import com.agromall.seckill.application.SeckillMessageConsumer;
import com.agromall.seckill.application.SeckillRedisReservation;
import com.agromall.seckill.application.SeckillService;
import com.agromall.seckill.domain.SeckillActivity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class SeckillAsyncIntegrationTest {
    @Autowired SeckillAsyncService asyncService;
    @Autowired SeckillService service;
    @Autowired SeckillMessageConsumer consumer;
    @Autowired OrderService orders;
    @Autowired ProductMapper products;
    @Autowired PlatformInventoryMapper inventory;
    @Autowired SeckillRedisReservation reservation;
    @Autowired StringRedisTemplate redis;
    @Autowired JdbcTemplate jdbc;
    Product product;
    SeckillRequest receiver = new SeckillRequest("异步买家", "13800000000", "异步测试地址");

    @BeforeEach
    void prepare() {
        Product source = Product.create(1L, 1L, "异步秒杀苹果", "测试", BigDecimal.TEN, 0, "测试产地", "/uploads/apple.png");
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

    SeckillActivity running() {
        var activity = service.createActivity(1L, true, product.getId(), BigDecimal.ONE, 5, 1,
                LocalDateTime.now().plusMinutes(5), LocalDateTime.now().plusHours(1));
        service.publish(activity.getId());
        jdbc.update("UPDATE seckill_activity SET start_at=? WHERE id=?", LocalDateTime.now().minusMinutes(1), activity.getId());
        return service.get(activity.getId());
    }

    @Test
    void twelveBuyersSubmitConcurrentlyThenDuplicateMessagesCreateOnlyFiveOrders() throws Exception {
        var activity = running();
        var submitted = submitConcurrently(activity.getId(), 200, 12);
        var accepted = submitted.stream().filter(result -> result != null).toList();
        assertThat(accepted).hasSize(5);
        assertThat(accepted.stream().map(SeckillRushResult::requestId)).doesNotHaveDuplicates();
        assertThat(count("seckill_rush_requests", activity.getId())).isEqualTo(5);
        assertThat(count("seckill_orders", activity.getId())).isZero();
        assertThat(service.get(activity.getId()).getRemainingStock()).isZero();
        assertThat(redisStock(activity.getId())).isZero();
        assertThat(inventory.findByProductId(product.getId()).getOrderLockedStock()).isEqualTo(5);

        for (var result : accepted) consumer.createOrder(new SeckillRushMessage(result.requestId()));
        for (var result : accepted) consumer.createOrder(new SeckillRushMessage(result.requestId()));

        assertThat(count("seckill_orders", activity.getId())).isEqualTo(5);
        assertThat(jdbc.queryForObject("SELECT COUNT(DISTINCT buyer_id) FROM seckill_orders WHERE activity_id=?", Integer.class, activity.getId())).isEqualTo(5);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM seckill_rush_requests WHERE activity_id=? AND status='SUCCESS'", Integer.class, activity.getId())).isEqualTo(5);
        var stock = inventory.findByProductId(product.getId());
        assertThat(stock.getAvailableStock()).isEqualTo(5);
        assertThat(stock.getActivityReservedStock()).isZero();
        assertThat(stock.getOrderLockedStock()).isEqualTo(5);
        assertThatThrownBy(() -> asyncService.getResult(accepted.getFirst().requestId(), 999999L)).isInstanceOf(BusinessException.class);
        System.out.printf("ASYNC_MULTI_BUYER buyers=12 accepted=%d rejected=%d orders=5 duplicates=5 remaining=0%n",
                accepted.size(), 12 - accepted.size());
    }

    @Test
    void sameBuyerConcurrentSubmissionIsIdempotent() throws Exception {
        var activity = running();
        var submitted = submitBuyers(activity.getId(), List.of(300L, 300L));
        var requestIds = submitted.stream().filter(result -> result != null).map(SeckillRushResult::requestId).distinct().toList();
        assertThat(requestIds).hasSize(1);
        assertThat(count("seckill_rush_requests", activity.getId())).isEqualTo(1);
        consumer.createOrder(new SeckillRushMessage(requestIds.getFirst()));
        consumer.createOrder(new SeckillRushMessage(requestIds.getFirst()));
        assertThat(count("seckill_orders", activity.getId())).isEqualTo(1);
        assertThat(inventory.findByProductId(product.getId()).getOrderLockedStock()).isEqualTo(1);
    }

    @Test
    void acceptedRequestCanFinishAfterActivityEnds() {
        var activity = running();
        var accepted = asyncService.submit(activity.getId(), 400L, receiver);
        service.end(activity.getId());
        consumer.createOrder(new SeckillRushMessage(accepted.requestId()));
        var result = asyncService.getResult(accepted.requestId(), 400L);
        assertThat(result.status()).isEqualTo("SUCCESS");
        assertThat(result.orderId()).isNotNull();
        var stock = inventory.findByProductId(product.getId());
        assertThat(stock.getAvailableStock()).isEqualTo(9);
        assertThat(stock.getActivityReservedStock()).isZero();
        assertThat(stock.getOrderLockedStock()).isEqualTo(1);
        assertThat(redis.hasKey(reservation.stockKey(activity.getId()))).isFalse();
    }

    @Test
    void failedRequestRestoresDatabaseAndRedisExactlyOnceAndAllowsRetry() {
        var activity = running();
        var accepted = asyncService.submit(activity.getId(), 500L, receiver);
        asyncService.fail(accepted.requestId(), "test failure");
        asyncService.fail(accepted.requestId(), "test failure");
        assertThat(asyncService.getResult(accepted.requestId(), 500L).status()).isEqualTo("FAILED");
        assertThat(service.get(activity.getId()).getRemainingStock()).isEqualTo(5);
        assertThat(redisStock(activity.getId())).isEqualTo(5);
        var stock = inventory.findByProductId(product.getId());
        assertThat(stock.getActivityReservedStock()).isEqualTo(5);
        assertThat(stock.getOrderLockedStock()).isZero();
        assertThat(count("seckill_orders", activity.getId())).isZero();
        var retry = asyncService.submit(activity.getId(), 500L, receiver);
        assertThat(retry.status()).isEqualTo("PENDING");
        assertThat(retry.requestId()).isNotEqualTo(accepted.requestId());
        asyncService.fail(accepted.requestId(), "redelivered old failure");
        assertThat(redisStock(activity.getId())).isEqualTo(4);
        assertThat(redis.opsForSet().isMember(reservation.buyersKey(activity.getId()), "500")).isTrue();
        assertThat(service.get(activity.getId()).getRemainingStock()).isEqualTo(4);
    }

    @Test
    void cancellationCompetingWithAsyncSubmissionKeepsRedisAndDatabaseAligned() throws Exception {
        var activity = running();
        asyncService.submit(activity.getId(), 700L, receiver);
        var first = requestsForActivity(activity.getId());
        consumer.createOrder(new SeckillRushMessage(first));
        var created = asyncService.getResult(first, 700L);
        var latch = new CountDownLatch(1);
        SeckillRushResult second;
        try (var pool = Executors.newFixedThreadPool(2)) {
            var cancelTask = pool.submit(() -> {
                latch.await();
                orders.cancel(700L, created.orderId());
                return true;
            });
            var submitTask = pool.submit(() -> {
                latch.await();
                return asyncService.submit(activity.getId(), 701L, receiver);
            });
            latch.countDown();
            assertThat(cancelTask.get(20, TimeUnit.SECONDS)).isTrue();
            second = submitTask.get(20, TimeUnit.SECONDS);
        }
        assertThat(second.status()).isEqualTo("PENDING");
        assertThat(service.get(activity.getId()).getRemainingStock()).isEqualTo(4);
        assertThat(redisStock(activity.getId())).isEqualTo(4);
        var stock = inventory.findByProductId(product.getId());
        assertThat(stock.getActivityReservedStock()).isEqualTo(4);
        assertThat(stock.getOrderLockedStock()).isEqualTo(1);
        consumer.createOrder(new SeckillRushMessage(second.requestId()));
        assertThat(asyncService.getResult(second.requestId(), 701L).status()).isEqualTo("SUCCESS");
        assertThat(count("seckill_orders", activity.getId())).isEqualTo(2);
    }

    String requestsForActivity(Long activityId) {
        return jdbc.queryForObject("SELECT request_id FROM seckill_rush_requests WHERE activity_id=? ORDER BY id DESC LIMIT 1", String.class, activityId);
    }

    List<SeckillRushResult> submitConcurrently(Long activityId, long firstBuyer, int count) throws Exception {
        var buyers = new ArrayList<Long>();
        for (long buyer = firstBuyer; buyer < firstBuyer + count; buyer++) buyers.add(buyer);
        return submitBuyers(activityId, buyers);
    }

    List<SeckillRushResult> submitBuyers(Long activityId, List<Long> buyers) throws Exception {
        var latch = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(buyers.size())) {
            var tasks = new ArrayList<Future<SeckillRushResult>>();
            for (long buyer : buyers) {
                long buyerId = buyer;
                tasks.add(pool.submit(() -> {
                    latch.await();
                    try {
                        return asyncService.submit(activityId, buyerId, receiver);
                    } catch (BusinessException exception) {
                        return null;
                    }
                }));
            }
            latch.countDown();
            var results = new ArrayList<SeckillRushResult>();
            for (var task : tasks) results.add(task.get(30, TimeUnit.SECONDS));
            return results;
        }
    }

    int count(String table, Long activityId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE activity_id=?", Integer.class, activityId);
    }

    int redisStock(Long activityId) {
        return Integer.parseInt(redis.opsForValue().get(reservation.stockKey(activityId)));
    }
}
