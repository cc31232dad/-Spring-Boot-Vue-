package com.agromall.seckill.api;

public record SeckillRushResult(String requestId, String status, Long orderId, String orderNo,
                                String failureReason) {
}
