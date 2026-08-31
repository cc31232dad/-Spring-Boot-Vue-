package com.agromall.seckill.application;

import com.agromall.common.exception.BusinessException;
import com.agromall.common.exception.ErrorCode;
import com.agromall.product.domain.Product;
import com.agromall.product.domain.ProductStatus;
import com.agromall.product.infrastructure.ProductMapper;
import com.agromall.order.api.OrderItemView;
import com.agromall.order.api.OrderView;
import com.agromall.order.domain.Order;
import com.agromall.order.domain.OrderItem;
import com.agromall.order.infrastructure.OrderItemMapper;
import com.agromall.order.infrastructure.OrderMapper;
import com.agromall.seckill.api.SeckillActivityView;
import com.agromall.seckill.api.SeckillRequest;
import com.agromall.seckill.domain.SeckillActivity;
import com.agromall.seckill.domain.SeckillActivityStatus;
import com.agromall.seckill.domain.SeckillOrder;
import com.agromall.seckill.infrastructure.SeckillActivityMapper;
import com.agromall.seckill.infrastructure.SeckillOrderMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.agromall.platform.infrastructure.PlatformInventoryMapper;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ThreadLocalRandom;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

@Service
public class SeckillService {

    private final SeckillActivityMapper activityMapper;
    private final ProductMapper productMapper;
    private final SeckillRedisReservation reservation;
    private final OrderMapper orderMapper;
    private final OrderItemMapper orderItemMapper;
    private final SeckillOrderMapper seckillOrderMapper;
    private final PlatformInventoryMapper platformInventoryMapper;

    public SeckillService(SeckillActivityMapper activityMapper, ProductMapper productMapper,
                          SeckillRedisReservation reservation, OrderMapper orderMapper,
                          OrderItemMapper orderItemMapper, SeckillOrderMapper seckillOrderMapper, PlatformInventoryMapper platformInventoryMapper) {
        this.activityMapper = activityMapper;
        this.productMapper = productMapper;
        this.reservation = reservation;
        this.orderMapper = orderMapper;
        this.orderItemMapper = orderItemMapper;
        this.seckillOrderMapper = seckillOrderMapper;
        this.platformInventoryMapper = platformInventoryMapper;
    }

    public SeckillActivity createActivity(Long farmerId, Long productId, BigDecimal price, int stock,
                                          LocalDateTime startAt, LocalDateTime endAt) {
        return createActivity(farmerId, false, productId, price, stock, startAt, endAt);
    }

    public SeckillActivity createActivity(Long actorId, boolean admin, Long productId, BigDecimal price, int stock,
                                          LocalDateTime startAt, LocalDateTime endAt) {
        Product product = productMapper.selectById(productId);
        if (product == null || !"PLATFORM".equals(product.getOwnerType()) || !"SECKILL_ONLY".equals(product.getSaleMode())) {
            throw new BusinessException(ErrorCode.PRODUCT_NOT_FOUND);
        }
        var inventory = platformInventoryMapper.findByProductId(productId);
        if (inventory == null || stock <= 0 || stock > inventory.getAvailableStock() || !endAt.isAfter(startAt)
                || price.signum() < 0) {
            throw new BusinessException(ErrorCode.SECKILL_NOT_PUBLISHABLE);
        }
        SeckillActivity activity = SeckillActivity.draft(productId, null, price, stock, 1, startAt, endAt); activity.setPlatformBusinessId(1L);
        activityMapper.insert(activity);
        return activity;
    }

    public void publish(Long activityId) {
        SeckillActivity activity = get(activityId);
        Product product = productMapper.selectById(activity.getProductId());
        if (product == null || !"PLATFORM".equals(product.getOwnerType())) {
            throw new BusinessException(ErrorCode.SECKILL_NOT_PUBLISHABLE);
        }
        if (platformInventoryMapper.reserveForActivity(product.getId(), activity.getTotalStock()) != 1) {
            throw new BusinessException(ErrorCode.SECKILL_NOT_PUBLISHABLE);
        }
        try {
            if (activityMapper.markPublished(activityId) != 1) {
                throw new BusinessException(ErrorCode.SECKILL_NOT_PUBLISHABLE);
            }
            reservation.warmStock(activityId, activity.getTotalStock());
        } catch (RuntimeException exception) {
            platformInventoryMapper.releaseActivity(product.getId(), activity.getTotalStock());
            throw exception;
        }
    }

    public void end(Long activityId) {
        SeckillActivity activity = get(activityId);
        if (activityMapper.markEnded(activityId) != 1) {
            throw new BusinessException(ErrorCode.SECKILL_ACTIVITY_NOT_FOUND);
        }
        var stock = platformInventoryMapper.findByProductId(activity.getProductId());
        if (stock != null && stock.getActivityReservedStock() != null && stock.getActivityReservedStock() > 0) {
            platformInventoryMapper.releaseActivity(activity.getProductId(), stock.getActivityReservedStock());
        }
        reservation.closeActivity(activityId);
    }

    public SeckillActivity get(Long activityId) {
        SeckillActivity activity = activityMapper.selectById(activityId);
        if (activity == null) {
            throw new BusinessException(ErrorCode.SECKILL_ACTIVITY_NOT_FOUND);
        }
        return activity;
    }

    public List<SeckillActivity> listPublished() {
        return activityMapper.selectList(new LambdaQueryWrapper<SeckillActivity>()
                .eq(SeckillActivity::getStatus, SeckillActivityStatus.PUBLISHED.name())
                .orderByAsc(SeckillActivity::getStartAt));
    }

    public SeckillActivityView toView(SeckillActivity activity) {
        return new SeckillActivityView(activity.getId(), activity.getProductId(), activity.getFarmerId(),
                activity.getStatus(), activity.getSeckillPrice(), activity.getTotalStock(), activity.getLimitPerUser(),
                activity.getStartAt(), activity.getEndAt());
    }

    @org.springframework.transaction.annotation.Transactional
    public OrderView rush(Long activityId, Long userId, SeckillRequest request) {
        SeckillActivity activity = get(activityId);
        reserve(activityId, userId);
        boolean stockDeducted = false;
        try {
            Product product = productMapper.selectById(activity.getProductId());
            if (product == null || platformInventoryMapper.lockForOrder(product.getId(), 1) != 1) {
                throw new BusinessException(ErrorCode.INSUFFICIENT_STOCK);
            }
            stockDeducted = true;
            Order order = Order.createPlatformSeckill(nextOrderNo(), userId, activity.getSeckillPrice(),
                    request.receiverName(), request.receiverPhone(), request.receiverAddress());
            orderMapper.insert(order);
            OrderItem item = OrderItem.create(order.getId(), product.getId(), product.getName(), product.getImageUrl(),
                    product.getOriginPlace(), activity.getSeckillPrice(), 1);
            orderItemMapper.insert(item);
            seckillOrderMapper.insert(SeckillOrder.create(activityId, order.getId(), userId));
            OrderItemView itemView = new OrderItemView(item.getId(), item.getProductId(), item.getProductName(),
                    item.getProductImageUrl(), item.getOriginPlace(), item.getUnitPrice(), item.getQuantity(), item.getSubtotal());
            return new OrderView(order.getId(), order.getOrderNo(), order.getBuyerId(), order.getFarmerId(),
                    order.getStatus(), order.getOrderType(), order.getTotalAmount(), order.getReceiverName(),
                    order.getReceiverPhone(), order.getReceiverAddress(), List.of(itemView));
        } catch (RuntimeException exception) {
            if (stockDeducted) {
                platformInventoryMapper.restoreToActivity(activity.getProductId(), 1);
            }
            reservation.compensate(activityId, userId);
            throw new BusinessException(ErrorCode.SECKILL_ORDER_FAILED);
        }
    }

    public void reserve(Long activityId, Long userId) {
        SeckillActivity activity = get(activityId);
        LocalDateTime now = LocalDateTime.now();
        if (!SeckillActivityStatus.PUBLISHED.name().equals(activity.getStatus()) || now.isBefore(activity.getStartAt())) {
            throw new BusinessException(ErrorCode.SECKILL_NOT_STARTED);
        }
        if (!now.isBefore(activity.getEndAt())) {
            throw new BusinessException(ErrorCode.SECKILL_ENDED);
        }
        reservation.reserve(activityId, userId);
    }

    @org.springframework.transaction.annotation.Transactional
    public void cancel(Long activityId, Long userId) {
        SeckillOrder seckillOrder = seckillOrderMapper.selectOne(new LambdaQueryWrapper<SeckillOrder>()
                .eq(SeckillOrder::getActivityId, activityId).eq(SeckillOrder::getBuyerId, userId));
        if (seckillOrder == null || orderMapper.markCancelledIfPending(seckillOrder.getOrderId()) != 1) {
            throw new BusinessException(ErrorCode.INVALID_ORDER_STATUS);
        }
        SeckillActivity activity = get(activityId);
        platformInventoryMapper.restoreToActivity(activity.getProductId(), 1);
        reservation.release(activityId, userId);
    }

    @org.springframework.transaction.annotation.Transactional
    public void cancelExpired() {
        // 平台秒杀直接生成待发货订单，不存在待支付超时取消。
    }

    private String nextOrderNo() {
        return "SK" + DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS").format(LocalDateTime.now())
                + "%06d".formatted(ThreadLocalRandom.current().nextInt(1_000_000));
    }
}
