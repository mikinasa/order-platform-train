package org.jeecg.modules.order.mq;

/**
 * 订单创建事件（RabbitMQ 消息体）
 */
public record OrderCreatedEvent(
        String messageId,
        String orderNo,
        String userId,
        String productId,
        Integer quantity
) {
}
