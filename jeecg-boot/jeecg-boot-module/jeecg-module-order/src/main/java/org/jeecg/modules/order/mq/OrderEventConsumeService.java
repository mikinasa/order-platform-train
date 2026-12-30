package org.jeecg.modules.order.mq;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jeecg.common.util.UUIDGenerator;
import org.jeecg.modules.order.entity.OrdMessageLog;
import org.jeecg.modules.order.mapper.OrdMessageLogMapper;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderEventConsumeService {

    private final OrdMessageLogMapper messageLogMapper;
    private final JdbcTemplate jdbcTemplate;

    @Transactional(rollbackFor = Exception.class)
    public void consume(OrderCreatedEvent event) {
        if (messageLogMapper.markConsumed(event.messageId()) > 0) {
            sendStationMessage(event);
            log.info("[MQ] order event consumed: orderNo={}, userId={}, productId={}, quantity={}",
                    event.orderNo(), event.userId(), event.productId(), event.quantity());
            return;
        }
        OrdMessageLog logRecord = new OrdMessageLog();
        logRecord.setId(UUIDGenerator.generate());
        logRecord.setMessageId(event.messageId());
        logRecord.setTopic(OrderRabbitConfig.ORDER_CREATED_QUEUE);
        logRecord.setStatus("CONSUMED");
        if (messageLogMapper.insertIfAbsent(logRecord) == 0) {
            log.info("[MQ] duplicate message skipped: messageId={}", event.messageId());
            return;
        }
        sendStationMessage(event);
        log.info("[MQ] order event consumed: orderNo={}, userId={}, productId={}, quantity={}",
                event.orderNo(), event.userId(), event.productId(), event.quantity());
    }

    private void sendStationMessage(OrderCreatedEvent event) {
        String annId = UUID.randomUUID().toString().replace("-", "");
        String userId = resolveUserId(event.userId());
        String title = "\u8ba2\u5355\u521b\u5efa\u901a\u77e5\uff1a" + event.orderNo();
        String content = "\u8ba2\u5355\u53f7=" + event.orderNo() + ", \u5546\u54c1=" + event.productId()
                + ", \u6570\u91cf=" + event.quantity();
        jdbcTemplate.update("INSERT INTO sys_announcement(id, titile, msg_content, sender, msg_category, "
                        + "msg_type, send_status, send_time, user_ids, create_by, create_time, del_flag, notice_type) "
                        + "VALUES(?,?,?,'system','2','1','1',NOW(),?,'system',NOW(),'0','system')",
                annId, title, content, userId);
        jdbcTemplate.update("INSERT INTO sys_announcement_send(id, annt_id, user_id, read_flag, create_time) "
                        + "VALUES(?,?,?,0,NOW())",
                UUID.randomUUID().toString().replace("-", ""), annId, userId);
    }

    private String resolveUserId(String username) {
        try {
            String id = jdbcTemplate.queryForObject(
                    "SELECT id FROM sys_user WHERE username = ? LIMIT 1", String.class, username);
            return id != null ? id : username;
        } catch (EmptyResultDataAccessException e) {
            return username;
        }
    }
}
