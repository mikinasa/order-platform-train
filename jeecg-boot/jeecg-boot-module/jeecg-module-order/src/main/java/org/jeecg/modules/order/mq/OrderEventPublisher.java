package org.jeecg.modules.order.mq;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jeecg.common.exception.JeecgBootException;
import org.jeecg.modules.order.entity.OrdMessageLog;
import org.jeecg.modules.order.mapper.OrdMessageLogMapper;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Slf4j
@Component
@RequiredArgsConstructor
public class OrderEventPublisher {

    private final RabbitTemplate rabbitTemplate;
    private final OrdMessageLogMapper messageLogMapper;
    private final ObjectMapper objectMapper;
    private final ConcurrentHashMap<String, CompletableFuture<Boolean>> confirms = new ConcurrentHashMap<>();

    @PostConstruct
    public void initCallbacks() {
        rabbitTemplate.setConfirmCallback((data, ack, cause) -> {
            if (data == null) return;
            CompletableFuture<Boolean> future = confirms.remove(data.getId());
            if (future != null) future.complete(ack);
            if (!ack) log.error("[MQ] publish nack: messageId={}, cause={}", data.getId(), cause);
        });
        rabbitTemplate.setReturnsCallback(returned ->
                log.error("[MQ] message returned: replyCode={}, routingKey={}",
                        returned.getReplyCode(), returned.getRoutingKey()));
    }

    public void publishOrderCreated(OrderCreatedEvent event) {
        CompletableFuture<Boolean> future = new CompletableFuture<>();
        confirms.put(event.messageId(), future);
        try {
            rabbitTemplate.convertAndSend(OrderRabbitConfig.ORDER_EXCHANGE,
                    OrderRabbitConfig.ORDER_CREATED_KEY, event, new CorrelationData(event.messageId()));
            if (!Boolean.TRUE.equals(future.get(3, TimeUnit.SECONDS))) {
                throw new JeecgBootException("MQ publish nack", 500);
            }
            messageLogMapper.markSent(event.messageId());
            log.info("[MQ] confirmed: orderNo={}, messageId={}", event.orderNo(), event.messageId());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            confirms.remove(event.messageId());
            messageLogMapper.increaseRetry(event.messageId());
            throw new JeecgBootException("MQ publish interrupted", 500);
        } catch (ExecutionException | TimeoutException | RuntimeException e) {
            confirms.remove(event.messageId());
            messageLogMapper.increaseRetry(event.messageId());
            log.error("[MQ] publish failed, outbox retains PENDING: messageId={}", event.messageId(), e);
            if (e instanceof JeecgBootException je) throw je;
            throw new JeecgBootException("MQ publish failed", 500);
        }
    }

    public int retryOne(String messageId) {
        OrdMessageLog row = messageLogMapper.findByMessageId(messageId);
        if (row == null || row.getPayload() == null || row.getPayload().isBlank()) {
            throw new JeecgBootException("message not found or payload missing", 404);
        }
        try {
            OrderCreatedEvent event = objectMapper.readValue(row.getPayload(), OrderCreatedEvent.class);
            publishOrderCreated(event);
            return 1;
        } catch (Exception e) {
            log.error("[MQ] retry single message failed: messageId={}", messageId, e);
            throw new JeecgBootException("MQ retry failed", 500);
        }
    }

    public int retryPending(int limit) {
        List<OrdMessageLog> pending = messageLogMapper.findPending(limit);
        int retried = 0;
        for (OrdMessageLog row : pending) {
            try {
                OrderCreatedEvent event = objectMapper.readValue(row.getPayload(), OrderCreatedEvent.class);
                publishOrderCreated(event);
                retried++;
            } catch (Exception e) {
                log.error("[MQ] outbox retry failed: messageId={}", row.getMessageId(), e);
            }
        }
        return retried;
    }
}
