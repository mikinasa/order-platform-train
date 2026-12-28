package org.jeecg.modules.order.mq;

import com.rabbitmq.client.Channel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class OrderEventConsumer {

    private final JdbcTemplate jdbcTemplate;

    @RabbitListener(queues = OrderRabbitConfig.ORDER_CREATED_QUEUE)
    public void onOrderCreated(OrderCreatedEvent event, Channel channel,
                               @Header(AmqpHeaders.DELIVERY_TAG) long tag) throws IOException {
        try {
            String annId = UUID.randomUUID().toString().replace("-", "");
            jdbcTemplate.update("INSERT INTO sys_announcement(id, titile, msg_content, sender, msg_category, "
                            + "msg_type, send_status, send_time, user_ids, create_by, create_time, del_flag) "
                            + "VALUES(?,?,?,'system','2','1','1',NOW(),?,'system',NOW(),'0')",
                    annId, "订单创建通知：" + event.orderNo(),
                    "订单号=" + event.orderNo() + ", 商品=" + event.productId() + ", 数量=" + event.quantity(),
                    event.userId());
            jdbcTemplate.update("INSERT INTO sys_announcement_send(id, annt_id, user_id, read_flag, create_time) "
                            + "VALUES(?,?,?,0,NOW())",
                    UUID.randomUUID().toString().replace("-", ""), annId, event.userId());
            log.info("[MQ] consumed: orderNo={}", event.orderNo());
            channel.basicAck(tag, false);
        } catch (Exception e) {
            log.error("[MQ] consume failed: messageId={}", event.messageId(), e);
            // TODO Day5: 消费端事务化幂等（ord_message_log）+ basicNack 入死信队列 + 人工重投
            channel.basicNack(tag, false, false);
        }
    }
}
