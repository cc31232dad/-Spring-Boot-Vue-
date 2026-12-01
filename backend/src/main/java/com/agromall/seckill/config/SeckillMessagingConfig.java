package com.agromall.seckill.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.rabbit.config.RetryInterceptorBuilder;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.retry.ImmediateRequeueMessageRecoverer;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.autoconfigure.amqp.SimpleRabbitListenerContainerFactoryConfigurer;
import com.fasterxml.jackson.databind.ObjectMapper;

@Configuration
public class SeckillMessagingConfig {
    public static final String EXCHANGE = "agromall.seckill.exchange";
    public static final String ORDER_QUEUE = "agromall.seckill.order.queue";
    public static final String ORDER_ROUTING_KEY = "seckill.order.create";
    public static final String DEAD_LETTER_EXCHANGE = "agromall.seckill.dlx";
    public static final String DEAD_LETTER_QUEUE = "agromall.seckill.order.dlq";
    public static final String DEAD_LETTER_ROUTING_KEY = "seckill.order.failed";

    @Bean
    DirectExchange seckillExchange() {
        return new DirectExchange(EXCHANGE, true, false);
    }

    @Bean
    Queue seckillOrderQueue() {
        return QueueBuilder.durable(ORDER_QUEUE)
                .deadLetterExchange(DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(DEAD_LETTER_ROUTING_KEY)
                .build();
    }

    @Bean
    Binding seckillOrderBinding() {
        return BindingBuilder.bind(seckillOrderQueue()).to(seckillExchange()).with(ORDER_ROUTING_KEY);
    }

    @Bean
    DirectExchange seckillDeadLetterExchange() {
        return new DirectExchange(DEAD_LETTER_EXCHANGE, true, false);
    }

    @Bean
    Queue seckillDeadLetterQueue() {
        return QueueBuilder.durable(DEAD_LETTER_QUEUE).build();
    }

    @Bean
    Binding seckillDeadLetterBinding() {
        return BindingBuilder.bind(seckillDeadLetterQueue()).to(seckillDeadLetterExchange()).with(DEAD_LETTER_ROUTING_KEY);
    }

    @Bean
    SimpleRabbitListenerContainerFactory seckillCompensationListenerFactory(
            SimpleRabbitListenerContainerFactoryConfigurer configurer, ConnectionFactory connectionFactory) {
        var factory = new SimpleRabbitListenerContainerFactory();
        configurer.configure(factory, connectionFactory);
        // Keep failed compensation on the durable queue until infrastructure recovers.
        factory.setAdviceChain(RetryInterceptorBuilder.stateless().maxAttempts(5)
                .backOffOptions(200, 2, 2000)
                .recoverer(new ImmediateRequeueMessageRecoverer()).build());
        return factory;
    }

    @Bean
    MessageConverter seckillMessageConverter(ObjectMapper objectMapper) {
        var converter = new Jackson2JsonMessageConverter(objectMapper);
        return converter;
    }
}
