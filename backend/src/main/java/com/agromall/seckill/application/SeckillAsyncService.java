package com.agromall.seckill.application;

import com.agromall.common.exception.BusinessException;
import com.agromall.common.exception.ErrorCode;
import com.agromall.order.domain.Order;
import com.agromall.order.domain.OrderItem;
import com.agromall.order.infrastructure.OrderItemMapper;
import com.agromall.order.infrastructure.OrderMapper;
import com.agromall.platform.infrastructure.PlatformInventoryMapper;
import com.agromall.product.domain.Product;
import com.agromall.product.infrastructure.ProductMapper;
import com.agromall.seckill.api.SeckillRequest;
import com.agromall.seckill.api.SeckillRushResult;
import com.agromall.seckill.domain.SeckillActivity;
import com.agromall.seckill.domain.SeckillOrder;
import com.agromall.seckill.domain.SeckillRushRequest;
import com.agromall.seckill.infrastructure.SeckillActivityMapper;
import com.agromall.seckill.infrastructure.SeckillOrderMapper;
import com.agromall.seckill.infrastructure.SeckillRushRequestMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class SeckillAsyncService {
    private static final Logger log = LoggerFactory.getLogger(SeckillAsyncService.class);
    private final SeckillActivityMapper activities;
    private final SeckillRushRequestMapper requests;
    private final SeckillRedisReservation reservation;
    private final SeckillOrderMapper seckillOrders;
    private final ProductMapper products;
    private final OrderMapper orders;
    private final OrderItemMapper orderItems;
    private final PlatformInventoryMapper inventory;
    private final TransactionTemplate transactions;

    public SeckillAsyncService(SeckillActivityMapper activities, SeckillRushRequestMapper requests,
                               SeckillRedisReservation reservation, SeckillOrderMapper seckillOrders,
                               ProductMapper products, OrderMapper orders, OrderItemMapper orderItems,
                               PlatformInventoryMapper inventory, PlatformTransactionManager transactionManager) {
        this.activities = activities;
        this.requests = requests;
        this.reservation = reservation;
        this.seckillOrders = seckillOrders;
        this.products = products;
        this.orders = orders;
        this.orderItems = orderItems;
        this.inventory = inventory;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    public SeckillRushResult submit(Long activityId, Long buyerId, SeckillRequest receiver) {
        var latest = requests.findLatest(activityId, buyerId);
        if (latest != null && (latest.active() || "SUCCESS".equals(latest.getStatus()))) return toResult(latest);
        ensureNotBought(activityId, buyerId);
        validateRunning(activity(activityId));
        reservation.reserve(activityId, buyerId);
        try {
            var request = transactions.execute(status -> prepare(activityId, buyerId, receiver));
            if (request == null) throw new BusinessException(ErrorCode.SECKILL_ORDER_FAILED);
            return toResult(request);
        } catch (BusinessException exception) {
            compensateAfterPrepareFailure(activityId, buyerId, exception);
            throw exception;
        } catch (RuntimeException exception) {
            compensateAfterPrepareFailure(activityId, buyerId, exception);
            log.error("Unable to prepare async seckill order for activity {} and buyer {}", activityId, buyerId, exception);
            throw new BusinessException(ErrorCode.SECKILL_ORDER_FAILED);
        }
    }

    private SeckillRushRequest prepare(Long activityId, Long buyerId, SeckillRequest receiver) {
        var activity = activity(activityId);
        validateRunning(activity);
        ensureNotBought(activityId, buyerId);
        Product product = products.selectById(activity.getProductId());
        if (!platformProduct(product) || activities.deductRemaining(activityId) != 1
                || inventory.lockForOrder(activity.getProductId(), 1) != 1) {
            throw new BusinessException(ErrorCode.INSUFFICIENT_STOCK);
        }
        var request = SeckillRushRequest.pending(UUID.randomUUID().toString(), activityId, buyerId, receiver);
        requests.insert(request);
        ledger(product.getId(), "ASYNC_ORDER_LOCK", request.getId(), buyerId);
        return request;
    }

    public SeckillRushResult complete(String requestId) {
        var result = transactions.execute(status -> {
            var request = requests.lockByRequestId(requestId);
            if (request == null || "FAILED".equals(request.getStatus())) return request;
            if ("SUCCESS".equals(request.getStatus())) return request;
            var activity = activity(request.getActivityId());
            Product product = products.selectById(activity.getProductId());
            if (!platformProduct(product)) throw new BusinessException(ErrorCode.SECKILL_ORDER_FAILED);
            ensureNotBought(request.getActivityId(), request.getBuyerId());
            Order order = Order.createPlatformSeckill(nextOrderNo(), request.getBuyerId(), activity.getSeckillPrice(),
                    request.getReceiverName(), request.getReceiverPhone(), request.getReceiverAddress());
            order.setPlatformBusinessId(activity.getPlatformBusinessId());
            orders.insert(order);
            OrderItem item = OrderItem.create(order.getId(), product.getId(), product.getName(), product.getImageUrl(),
                    product.getOriginPlace(), activity.getSeckillPrice(), 1);
            orderItems.insert(item);
            seckillOrders.insert(SeckillOrder.create(request.getActivityId(), order.getId(), request.getBuyerId()));
            if (requests.markSuccess(requestId, order.getId()) != 1)
                throw new BusinessException(ErrorCode.INVALID_ORDER_STATUS);
            request.setStatus("SUCCESS");
            request.setOrderId(order.getId());
            request.setOrderNoForView(order.getOrderNo());
            return request;
        });
        return toResult(result);
    }

    public SeckillRushResult fail(String requestId, String reason) {
        var result = transactions.execute(status -> {
            var request = requests.lockByRequestId(requestId);
            if (request == null || "SUCCESS".equals(request.getStatus()) || "FAILED".equals(request.getStatus())) return request;
            var activity = activity(request.getActivityId());
            boolean running = "PUBLISHED".equals(activity.getStatus()) && LocalDateTime.now().isBefore(activity.getEndAt());
            int updated = running ? inventory.restoreToActivity(activity.getProductId(), 1)
                    : inventory.restoreToAvailable(activity.getProductId(), 1);
            if (updated != 1 || (running && activities.restoreRemaining(activity.getId(), 1) != 1))
                throw new BusinessException(ErrorCode.INVALID_ORDER_STATUS);
            if (requests.markFailed(requestId, normalizeReason(reason)) != 1)
                throw new BusinessException(ErrorCode.INVALID_ORDER_STATUS);
            ledger(activity.getProductId(), "ASYNC_ORDER_RELEASE", request.getId(), request.getBuyerId());
            request.setStatus("FAILED");
            request.setFailureReason(normalizeReason(reason));
            // Finish Redis compensation before FAILED is visible to a buyer retry.
            // A Redis failure rolls back the database transition for message redelivery.
            if (running) reservation.compensate(request.getActivityId(), request.getBuyerId());
            else reservation.closeActivity(request.getActivityId());
            return request;
        });
        return toResult(result);
    }

    public SeckillRushResult getResult(String requestId, Long buyerId) {
        var request = requests.findByRequestId(requestId);
        if (request == null || !request.getBuyerId().equals(buyerId))
            throw new BusinessException(ErrorCode.ORDER_NOT_FOUND);
        return toResult(request);
    }

    public SeckillRushResult getLatestResult(Long activityId, Long buyerId) {
        var request = requests.findLatest(activityId, buyerId);
        if (request == null) throw new BusinessException(ErrorCode.ORDER_NOT_FOUND);
        return toResult(request);
    }

    private SeckillRushResult toResult(SeckillRushRequest request) {
        if (request == null) return null;
        String orderNo = request.getOrderNoForView();
        if (orderNo == null && request.getOrderId() != null) {
            var order = orders.selectById(request.getOrderId());
            orderNo = order == null ? null : order.getOrderNo();
        }
        return new SeckillRushResult(request.getRequestId(), request.getStatus(), request.getOrderId(), orderNo,
                request.getFailureReason());
    }

    private SeckillActivity activity(Long id) {
        var activity = activities.selectById(id);
        if (activity == null) throw new BusinessException(ErrorCode.SECKILL_ACTIVITY_NOT_FOUND);
        return activity;
    }

    private void validateRunning(SeckillActivity activity) {
        var now = LocalDateTime.now();
        if (!"PUBLISHED".equals(activity.getStatus()) || now.isBefore(activity.getStartAt()))
            throw new BusinessException(ErrorCode.SECKILL_NOT_STARTED);
        if (!now.isBefore(activity.getEndAt())) throw new BusinessException(ErrorCode.SECKILL_ENDED);
    }

    private void ensureNotBought(Long activityId, Long buyerId) {
        if (seckillOrders.selectCount(new LambdaQueryWrapper<SeckillOrder>()
                .eq(SeckillOrder::getActivityId, activityId).eq(SeckillOrder::getBuyerId, buyerId)) > 0)
            throw new BusinessException(ErrorCode.SECKILL_ALREADY_BOUGHT);
    }

    private boolean platformProduct(Product product) {
        return product != null && "PLATFORM".equals(product.getOwnerType()) && "SECKILL_ONLY".equals(product.getSaleMode());
    }

    private void ledger(Long productId, String type, Long requestId, Long buyerId) {
        if (inventory.recordLedger(productId, type, 1, "SECKILL_REQUEST", requestId, buyerId) != 1)
            throw new BusinessException(ErrorCode.INVALID_ORDER_STATUS);
    }

    private void compensateAfterPrepareFailure(Long activityId, Long buyerId, RuntimeException original) {
        try {
            reservation.compensate(activityId, buyerId);
        } catch (RuntimeException compensationFailure) {
            original.addSuppressed(compensationFailure);
            log.error("Unable to compensate Redis reservation for activity {} and buyer {}", activityId, buyerId, compensationFailure);
        }
    }

    private String normalizeReason(String reason) {
        if (reason == null || reason.isBlank()) return "Async seckill order failed";
        return reason.length() <= 255 ? reason : reason.substring(0, 255);
    }

    private String nextOrderNo() {
        return "SK" + DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS").format(LocalDateTime.now())
                + "%06d".formatted(ThreadLocalRandom.current().nextInt(1_000_000));
    }
}
