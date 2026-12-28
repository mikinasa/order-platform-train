package org.jeecg.modules.order.mq;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class OrderEventPublisher {

    private final RabbitTemplate rabbitTemplate;

    public void publishOrderCreated(OrderCreatedEvent event) {
        rabbitTemplate.convertAndSend(OrderRabbitConfig.ORDER_EXCHANGE,
                OrderRabbitConfig.ORDER_CREATED_KEY, event, new CorrelationData(event.messageId()));
        log.info("[MQ] published: orderNo={}, messageId={}", event.orderNo(), event.messageId());
        // TODO Day5: ConfirmCallback / ReturnCallback + 本地消息表状态流转，发布失败保留 PENDING 供补偿
    }
}
