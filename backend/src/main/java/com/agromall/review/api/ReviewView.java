package com.agromall.review.api;

import java.time.LocalDateTime;

public record ReviewView(Long id, Long orderId, Long orderItemId, Long productId, Integer rating,
                         String content, String buyerName, LocalDateTime createdAt) {
}
