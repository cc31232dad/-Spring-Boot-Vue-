package com.agromall.seckill.application;

import com.agromall.seckill.api.SeckillRushMessage;
import com.agromall.seckill.config.SeckillMessagingConfig;
import com.agromall.seckill.domain.SeckillRushRequest;
import com.agromall.seckill.infrastructure.SeckillRushRequestMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;

@Component
public class SeckillMessagePublisher {
    private static final Logger log = LoggerFactory.getLogger(SeckillMessagePublisher.class);
    private final RabbitTemplate rabbitTemplate;
    private final SeckillRushRequestMapper requests;
    private final boolean enabled;
    private final int batchSize;

    public SeckillMessagePublisher(RabbitTemplate rabbitTemplate, SeckillRushRequestMapper requests,
                                   @Value("${agromall.seckill.publisher-enabled:true}") boolean enabled,
                                   @Value("${agromall.seckill.publish-batch-size:200}") int batchSize) {
        this.rabbitTemplate = rabbitTemplate;
        this.requests = requests;
        this.enabled = enabled;
        this.batchSize = batchSize;
    }

    @Scheduled(fixedDelayString = "${agromall.seckill.publish-scan-ms:50}")
    public void publishPending() {
        if (!enabled) return;
        for (var request : requests.selectPublishable(LocalDateTime.now(), batchSize)) publish(request);
    }

    public boolean publish(String requestId) {
        var request = requests.findByRequestId(requestId);
        if (request == null) return false;
        return publish(request);
    }

    private boolean publish(SeckillRushRequest request) {
        if (!"PENDING".equals(request.getStatus())) return true;
        try {
            var correlation = new CorrelationData(request.getRequestId());
            rabbitTemplate.convertAndSend(SeckillMessagingConfig.EXCHANGE, SeckillMessagingConfig.ORDER_ROUTING_KEY,
                    new SeckillRushMessage(request.getRequestId()), message -> {
                        message.getMessageProperties().setDeliveryMode(MessageDeliveryMode.PERSISTENT);
                        message.getMessageProperties().setMessageId(request.getRequestId());
                        return message;
                    }, correlation);
            var confirm = correlation.getFuture().get(5, TimeUnit.SECONDS);
            if (confirm.isAck() && correlation.getReturned() == null) {
                requests.markQueued(request.getRequestId());
                return true;
            }
            log.warn("Seckill request {} was rejected by RabbitMQ: {}", request.getRequestId(), confirm.getReason());
        } catch (Exception exception) {
            log.warn("Unable to publish seckill request {}: {}", request.getRequestId(), exception.getMessage());
        }
        int attempts = request.getPublishAttempts() == null ? 1 : request.getPublishAttempts() + 1;
        long delaySeconds = Math.min(30, 1L << Math.min(attempts, 5));
        requests.markPublishRetry(request.getRequestId(), LocalDateTime.now().plusSeconds(delaySeconds));
        return false;
    }
}
