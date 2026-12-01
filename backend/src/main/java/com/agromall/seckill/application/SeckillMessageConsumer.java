package com.agromall.seckill.application;

import com.agromall.common.exception.BusinessException;
import com.agromall.seckill.api.SeckillRushMessage;
import com.agromall.seckill.config.SeckillMessagingConfig;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;

@Component
public class SeckillMessageConsumer {
    private final SeckillAsyncService service;

    public SeckillMessageConsumer(SeckillAsyncService service) {
        this.service = service;
    }

    @RabbitListener(queues = SeckillMessagingConfig.ORDER_QUEUE)
    public void createOrder(SeckillRushMessage message) {
        try {
            service.complete(message.requestId());
        } catch (BusinessException | DuplicateKeyException exception) {
            service.fail(message.requestId(), exception.getMessage());
        }
    }

    @RabbitListener(queues = SeckillMessagingConfig.DEAD_LETTER_QUEUE, containerFactory = "seckillCompensationListenerFactory")
    public void compensateDeadLetter(SeckillRushMessage message) {
        service.fail(message.requestId(), "Order message retries exhausted");
    }
}
