package com.agromall.seckill;

import com.agromall.seckill.application.SeckillMessagePublisher;
import com.agromall.seckill.domain.SeckillRushRequest;
import com.agromall.seckill.infrastructure.SeckillRushRequestMapper;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SeckillMessagePublisherTest {
    @Test
    void acknowledgedButReturnedMessageRemainsPendingForRetry() {
        RabbitTemplate rabbit = mock(RabbitTemplate.class);
        SeckillRushRequestMapper requests = mock(SeckillRushRequestMapper.class);
        var request = new SeckillRushRequest();
        request.setRequestId("returned-request");
        request.setStatus("PENDING");
        when(requests.findByRequestId(request.getRequestId())).thenReturn(request);
        doAnswer(invocation -> {
            CorrelationData correlation = invocation.getArgument(4);
            correlation.setReturned(new ReturnedMessage(new Message(new byte[0], new MessageProperties()),
                    312, "NO_ROUTE", "exchange", "route"));
            correlation.getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbit).convertAndSend(anyString(), anyString(), any(Object.class),
                any(MessagePostProcessor.class), any(CorrelationData.class));

        assertThat(new SeckillMessagePublisher(rabbit, requests, true, 200).publish(request.getRequestId())).isFalse();
        verify(requests, never()).markQueued(anyString());
        verify(requests).markPublishRetry(eq(request.getRequestId()), any());
    }
}
