package org.jeecg.modules.order.mq;

import com.rabbitmq.client.Channel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Slf4j
@Component
@RequiredArgsConstructor
public class OrderEventConsumer {

    private final OrderEventConsumeService consumeService;

    @RabbitListener(queues = OrderRabbitConfig.ORDER_CREATED_QUEUE)
    public void onOrderCreated(OrderCreatedEvent event, Channel channel,
                               @Header(AmqpHeaders.DELIVERY_TAG) long tag) throws IOException {
        try {
            consumeService.consume(event);
            channel.basicAck(tag, false);
        } catch (Exception e) {
            log.error("[MQ] consume failed, moving to DLQ: messageId={}", event.messageId(), e);
            channel.basicNack(tag, false, false);
        }
    }
}
