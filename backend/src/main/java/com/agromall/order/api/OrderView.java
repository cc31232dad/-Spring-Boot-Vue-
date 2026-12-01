package com.agromall.order.api;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record OrderView(Long id, String orderNo, Long buyerId, Long farmerId, String status,
                        String orderType, BigDecimal totalAmount, String receiverName, String receiverPhone,
                        String receiverAddress, List<OrderItemView> items, String sellerType, Long platformBusinessId,
                        String carrier, String trackingNo, LocalDateTime shippedAt, LocalDateTime paidAt,
                        LocalDateTime completedAt, LocalDateTime refundedAt) {}
