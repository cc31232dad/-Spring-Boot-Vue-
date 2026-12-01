package com.agromall.aftersale;

import com.agromall.aftersale.application.AfterSaleService;
import com.agromall.aftersale.domain.AfterSale;
import com.agromall.aftersale.infrastructure.AfterSaleMapper;
import com.agromall.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class AfterSaleConcurrencyIntegrationTest {
    @Autowired AfterSaleService service;
    @Autowired AfterSaleMapper requests;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactionManager;

    @Test
    void cancellationWaitsForConcurrentReviewAndCannotOverwriteRefundedState() throws Exception {
        var request = AfterSale.create("AS" + UUID.randomUUID().toString().substring(0, 18),
                -System.nanoTime(), 900001L, "REFUND", "并发状态测试", null);
        requests.insert(request);
        try (var pool = Executors.newSingleThreadExecutor()) {
            var started = new CountDownLatch(1);
            var finished = new CountDownLatch(1);
            var cancelled = new java.util.concurrent.atomic.AtomicBoolean();
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                jdbc.queryForList("SELECT id FROM after_sales WHERE id=? FOR UPDATE", request.getId());
                pool.submit(() -> {
                    started.countDown();
                    try {
                        service.cancel(900001L, request.getId());
                        cancelled.set(true);
                    } catch (BusinessException expected) {
                        // The committed REFUNDED state rejects the waiting cancellation.
                    } finally {
                        finished.countDown();
                    }
                });
                try {
                    assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
                    // Give the cancellation time to read before the reviewer commits.
                    Thread.sleep(300);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(exception);
                }
                jdbc.update("UPDATE after_sales SET status='REFUNDED' WHERE id=?", request.getId());
            });
            assertThat(finished.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(cancelled.get()).isFalse();
            assertThat(requests.selectById(request.getId()).getStatus()).isEqualTo("REFUNDED");
        } finally {
            requests.deleteById(request.getId());
        }
    }
}
