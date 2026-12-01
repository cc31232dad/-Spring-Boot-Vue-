package com.agromall.aftersale.application;

import com.agromall.aftersale.api.AfterSaleReviewRequest;
import com.agromall.aftersale.api.AfterSaleView;
import com.agromall.aftersale.api.CreateAfterSaleRequest;
import com.agromall.aftersale.api.ReturnAfterSaleRequest;
import com.agromall.aftersale.domain.AfterSale;
import com.agromall.aftersale.infrastructure.AfterSaleMapper;
import com.agromall.common.exception.BusinessException;
import com.agromall.common.exception.ErrorCode;
import com.agromall.order.domain.Order;
import com.agromall.order.domain.OrderItem;
import com.agromall.order.infrastructure.OrderItemMapper;
import com.agromall.order.infrastructure.OrderMapper;
import com.agromall.payment.infrastructure.PaymentMapper;
import com.agromall.platform.domain.PlatformInventory;
import com.agromall.platform.infrastructure.PlatformInventoryMapper;
import com.agromall.product.infrastructure.ProductMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class AfterSaleService {
    private final AfterSaleMapper afterSaleMapper;
    private final OrderMapper orderMapper;
    private final OrderItemMapper orderItemMapper;
    private final ProductMapper productMapper;
    private final PaymentMapper paymentMapper;
    private final PlatformInventoryMapper platformInventoryMapper;

    public AfterSaleService(AfterSaleMapper afterSaleMapper, OrderMapper orderMapper,
                            OrderItemMapper orderItemMapper, ProductMapper productMapper,
                            PaymentMapper paymentMapper, PlatformInventoryMapper platformInventoryMapper) {
        this.afterSaleMapper = afterSaleMapper;
        this.orderMapper = orderMapper;
        this.orderItemMapper = orderItemMapper;
        this.productMapper = productMapper;
        this.paymentMapper = paymentMapper;
        this.platformInventoryMapper = platformInventoryMapper;
    }

    @Transactional
    public AfterSaleView apply(Long buyerId, CreateAfterSaleRequest request) {
        Order order = orderMapper.selectByIdForUpdate(request.orderId());
        if (order == null) throw new BusinessException(ErrorCode.ORDER_NOT_FOUND);
        if (!order.getBuyerId().equals(buyerId)) throw new BusinessException(ErrorCode.FORBIDDEN);
        boolean pendingShipment = "PENDING_SHIPMENT".equals(order.getStatus());
        boolean shippedOrCompleted = "SHIPPED".equals(order.getStatus()) || "COMPLETED".equals(order.getStatus());
        if ((pendingShipment && !"REFUND".equals(request.type()))
                || (shippedOrCompleted && !"RETURN_REFUND".equals(request.type()))
                || (!pendingShipment && !shippedOrCompleted)) {
            throw new BusinessException(ErrorCode.AFTER_SALE_INVALID);
        }
        if (afterSaleMapper.findByOrder(order.getId()) != null) {
            throw new BusinessException(ErrorCode.AFTER_SALE_INVALID);
        }
        String number = "AS" + UUID.randomUUID().toString().replace("-", "").substring(0, 18).toUpperCase();
        AfterSale afterSale = AfterSale.create(number, order.getId(), buyerId, request.type(),
                request.reason().trim(), request.evidenceUrl());
        try {
            afterSaleMapper.insert(afterSale);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(ErrorCode.AFTER_SALE_INVALID);
        }
        return toView(afterSale);
    }

    public List<AfterSaleView> myRequests(Long buyerId) {
        return afterSaleMapper.findByBuyer(buyerId).stream().map(this::toView).toList();
    }

    public List<AfterSaleView> allRequests() {
        return afterSaleMapper.findAllOrdered().stream().map(this::toView).toList();
    }

    @Transactional
    public AfterSaleView review(Long adminId, Long id, AfterSaleReviewRequest request) {
        AfterSale afterSale = required(id);
        if (!"PENDING_REVIEW".equals(afterSale.getStatus())) {
            throw new BusinessException(ErrorCode.AFTER_SALE_INVALID);
        }
        afterSale.setReviewerId(adminId);
        afterSale.setReviewNote(request.reviewNote());
        if (Boolean.FALSE.equals(request.approve())) {
            afterSale.setStatus("REJECTED");
            afterSaleMapper.updateById(afterSale);
            return toView(afterSale);
        }
        if ("REFUND".equals(afterSale.getType())) {
            refund(afterSale);
        } else {
            afterSale.setStatus("WAITING_RETURN");
            afterSaleMapper.updateById(afterSale);
        }
        return toView(afterSale);
    }

    @Transactional
    public AfterSaleView returnGoods(Long buyerId, Long id, ReturnAfterSaleRequest request) {
        AfterSale afterSale = required(id);
        if (!afterSale.getBuyerId().equals(buyerId)) throw new BusinessException(ErrorCode.FORBIDDEN);
        if (!"WAITING_RETURN".equals(afterSale.getStatus())) {
            throw new BusinessException(ErrorCode.AFTER_SALE_INVALID);
        }
        afterSale.setReturnCarrier(request.carrier().trim());
        afterSale.setReturnTrackingNo(request.trackingNo().trim());
        afterSale.setStatus("RETURNED");
        afterSaleMapper.updateById(afterSale);
        return toView(afterSale);
    }

    @Transactional
    public AfterSaleView refundReturned(Long adminId, Long id) {
        AfterSale afterSale = required(id);
        if (!"RETURNED".equals(afterSale.getStatus())) {
            throw new BusinessException(ErrorCode.AFTER_SALE_INVALID);
        }
        afterSale.setReviewerId(adminId);
        refund(afterSale);
        return toView(afterSale);
    }

    @Transactional
    public AfterSaleView cancel(Long buyerId, Long id) {
        AfterSale afterSale = required(id);
        if (!afterSale.getBuyerId().equals(buyerId)) throw new BusinessException(ErrorCode.FORBIDDEN);
        if (!"PENDING_REVIEW".equals(afterSale.getStatus()) && !"WAITING_RETURN".equals(afterSale.getStatus())) {
            throw new BusinessException(ErrorCode.AFTER_SALE_INVALID);
        }
        afterSale.setStatus("CANCELLED");
        afterSaleMapper.updateById(afterSale);
        return toView(afterSale);
    }

    private void refund(AfterSale afterSale) {
        Order order = orderMapper.selectById(afterSale.getOrderId());
        if (order == null) throw new BusinessException(ErrorCode.ORDER_NOT_FOUND);
        String previousStatus = order.getStatus();
        boolean refundOnly = "REFUND".equals(afterSale.getType());
        if ((refundOnly && !"PENDING_SHIPMENT".equals(previousStatus))
                || (!refundOnly && !"SHIPPED".equals(previousStatus) && !"COMPLETED".equals(previousStatus))) {
            throw new BusinessException(ErrorCode.AFTER_SALE_INVALID);
        }
        List<OrderItem> items = orderItemMapper.selectList(Wrappers.<OrderItem>lambdaQuery()
                .eq(OrderItem::getOrderId, order.getId()));
        for (OrderItem item : items) {
            if (!"PLATFORM".equals(order.getSellerType())) {
                productMapper.selectByIdForUpdate(item.getProductId());
            } else {
                platformInventoryMapper.lockByProductId(item.getProductId());
            }
        }
        if (orderMapper.markRefunded(order.getId(), previousStatus) != 1) {
            throw new BusinessException(ErrorCode.AFTER_SALE_INVALID);
        }
        for (OrderItem item : items) {
            if (!"PLATFORM".equals(order.getSellerType())) {
                if (productMapper.restoreStock(item.getProductId(), item.getQuantity()) != 1) {
                    throw new BusinessException(ErrorCode.AFTER_SALE_INVALID);
                }
                continue;
            }
            int updated;
            if ("PENDING_SHIPMENT".equals(previousStatus)) {
                updated = platformInventoryMapper.restoreToAvailable(item.getProductId(), item.getQuantity());
            } else {
                updated = platformInventoryMapper.receive(item.getProductId(), item.getQuantity());
            }
            if (updated != 1) throw new BusinessException(ErrorCode.AFTER_SALE_INVALID);
            platformInventoryMapper.recordLedger(item.getProductId(), "ORDER_REFUND", item.getQuantity(),
                    "ORDER", order.getId(), afterSale.getReviewerId());
        }
        paymentMapper.markRefundedByOrderId(order.getId());
        afterSale.setStatus("REFUNDED");
        afterSale.setRefundedAt(LocalDateTime.now());
        afterSaleMapper.updateById(afterSale);
    }

    private AfterSale required(Long id) {
        AfterSale afterSale = afterSaleMapper.selectByIdForUpdate(id);
        if (afterSale == null) throw new BusinessException(ErrorCode.AFTER_SALE_NOT_FOUND);
        return afterSale;
    }

    private AfterSaleView toView(AfterSale afterSale) {
        Order order = orderMapper.selectById(afterSale.getOrderId());
        return new AfterSaleView(afterSale.getId(), afterSale.getAfterSaleNo(), afterSale.getOrderId(),
                order == null ? null : order.getOrderNo(), afterSale.getType(), afterSale.getReason(),
                afterSale.getEvidenceUrl(), afterSale.getStatus(), afterSale.getReviewNote(),
                afterSale.getReturnCarrier(), afterSale.getReturnTrackingNo(), afterSale.getRefundedAt(),
                afterSale.getCreatedAt(), afterSale.getUpdatedAt());
    }
}
