package org.jeecg.modules.order.mq;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

/** Manually requeues dead-letter messages back to the main order queue. */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderDlqRetryService {

    private final RabbitTemplate rabbitTemplate;
    private final OrderEventPublisher orderEventPublisher;

    public int retry(int maxMessages) {
        int count = 0;
        int limit = Math.min(Math.max(maxMessages, 1), 100);
        for (int i = 0; i < limit; i++) {
            Message message = rabbitTemplate.receive(OrderRabbitConfig.ORDER_DLX_QUEUE);
            if (message == null) break;
            rabbitTemplate.send(OrderRabbitConfig.ORDER_EXCHANGE,
                    OrderRabbitConfig.ORDER_CREATED_KEY, message);
            count++;
        }
        int outboxRetried = orderEventPublisher.retryPending(limit);
        log.info("[MQ] DLQ requeued: {} message(s), outbox retried: {}", count, outboxRetried);
        return count + outboxRetried;
    }
}
