package org.jeecg.modules.order.job;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xxl.job.core.context.XxlJobHelper;
import com.xxl.job.core.handler.annotation.XxlJob;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jeecg.modules.order.constant.OrderStatus;
import org.jeecg.modules.order.entity.OrdOrder;
import org.jeecg.modules.order.entity.OrdProduct;
import org.jeecg.modules.order.entity.OrdReconcileRecord;
import org.jeecg.modules.order.mapper.OrdOrderItemMapper;
import org.jeecg.modules.order.mapper.OrdProductMapper;
import org.jeecg.modules.order.mapper.OrdReconcileRecordMapper;
import org.jeecg.modules.order.mapper.OrdStockLogMapper;
import org.jeecg.modules.order.mq.OrderEventPublisher;
import org.jeecg.modules.order.service.IOrdOrderService;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class OrderJobHandler {

    private static final String ALERT_PREFIX = "ord:stock:alert:";

    private final IOrdOrderService ordOrderService;
    private final OrdReconcileRecordMapper reconcileRecordMapper;
    private final OrdOrderItemMapper orderItemMapper;
    private final OrdStockLogMapper stockLogMapper;
    private final OrdProductMapper productMapper;
    private final OrderEventPublisher orderEventPublisher;
    private final StringRedisTemplate stringRedisTemplate;
    private final JdbcTemplate jdbcTemplate;

    @XxlJob("closeTimeoutOrderJob")
    public void closeTimeoutOrderJob(String param) {
        int timeoutMinutes = 30;
        if (param != null && !param.isBlank()) {
            try { timeoutMinutes = Integer.parseInt(param.trim()); }
            catch (NumberFormatException ignored) { XxlJobHelper.log("invalid param, using default 30 minutes"); }
        }
        Date cutoff = Date.from(LocalDateTime.now().minusMinutes(timeoutMinutes)
                .atZone(ZoneId.systemDefault()).toInstant());
        List<OrdOrder> expired = ordOrderService.list(new LambdaQueryWrapper<OrdOrder>()
                .eq(OrdOrder::getStatus, OrderStatus.CREATED)
                .lt(OrdOrder::getCreateTime, cutoff));
        int closed = 0;
        for (OrdOrder order : expired) {
            try {
                ordOrderService.cancel(order.getOrderNo(), "ORDER_TIMEOUT");
                closed++;
            } catch (Exception e) {
                log.error("[XXL-JOB] close failed: orderNo={}", order.getOrderNo(), e);
                XxlJobHelper.log("close failed: " + order.getOrderNo() + " " + e.getMessage());
            }
        }
        XxlJobHelper.log("timeout orders scanned={}, closed={}, timeoutMinutes={}",
                expired.size(), closed, timeoutMinutes);
        log.info("[XXL-JOB] closeTimeoutOrderJob scanned={}, closed={}", expired.size(), closed);
    }

    @XxlJob("dailyReconcileJob")
    public void dailyReconcileJob(String param) {
        LocalDate bizDate = (param == null || param.isBlank())
                ? LocalDate.now() : LocalDate.parse(param.trim());
        Date start = Date.from(bizDate.atStartOfDay(ZoneId.systemDefault()).toInstant());
        Date end = Date.from(bizDate.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant());
        List<OrdOrder> orders = ordOrderService.list(new LambdaQueryWrapper<OrdOrder>()
                .ge(OrdOrder::getCreateTime, start)
                .lt(OrdOrder::getCreateTime, end));
        BigDecimal total = orders.stream()
                .map(o -> o.getTotalAmount() == null ? BigDecimal.ZERO : o.getTotalAmount())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal orderAmount = orderItemMapper.sumDailyAmount(start, end);
        BigDecimal stockAmount = stockLogMapper.sumDailyDeductAmount(start, end);
        BigDecimal diffAmount = orderAmount.subtract(stockAmount);

        OrdReconcileRecord record = new OrdReconcileRecord();
        record.setId("reconcile_" + bizDate);
        record.setBizDate(start);
        record.setOrderCount(orders.size());
        record.setTotalAmount(total);
        record.setOrderAmount(orderAmount);
        record.setStockAmount(stockAmount);
        record.setDiffAmount(diffAmount);
        record.setStatus(diffAmount.compareTo(BigDecimal.ZERO) == 0 ? "SUCCESS" : "DIFF");
        reconcileRecordMapper.upsert(record);
        XxlJobHelper.log("reconcile bizDate={}, orderCount={}, orderAmount={}, stockAmount={}, diff={}, status={}",
                bizDate, orders.size(), orderAmount, stockAmount, diffAmount, record.getStatus());
        log.info("[XXL-JOB] dailyReconcileJob bizDate={}, count={}, diff={}, status={}",
                bizDate, orders.size(), diffAmount, record.getStatus());
    }

    @XxlJob("retryPendingMessageJob")
    public void retryPendingMessageJob(String param) {
        int limit = 20;
        if (param != null && !param.isBlank()) {
            try { limit = Integer.parseInt(param.trim()); }
            catch (NumberFormatException ignored) { XxlJobHelper.log("invalid param, using default 20"); }
        }
        int retried = orderEventPublisher.retryPending(limit);
        XxlJobHelper.log("pending outbox retried={}", retried);
        log.info("[XXL-JOB] retryPendingMessageJob retried={}", retried);
    }

    @XxlJob("stockAlertJob")
    public void stockAlertJob(String param) {
        LambdaQueryWrapper<OrdProduct> qw = new LambdaQueryWrapper<OrdProduct>().eq(OrdProduct::getStatus, 1);
        if (param != null && !param.isBlank()) {
            try { qw.lt(OrdProduct::getStock, Integer.parseInt(param.trim())); }
            catch (NumberFormatException ignored) { qw.apply("stock < warning_stock"); }
        } else {
            qw.apply("stock < warning_stock");
        }
        List<OrdProduct> lowStock = productMapper.selectList(qw);
        String operatorUserId = resolveUserId("zhangsan");
        int alerted = 0;
        for (OrdProduct product : lowStock) {
            String key = ALERT_PREFIX + product.getId();
            if (!Boolean.TRUE.equals(stringRedisTemplate.opsForValue()
                    .setIfAbsent(key, "1", Duration.ofHours(1)))) continue;
            String annId = UUID.randomUUID().toString().replace("-", "");
            String title = "低库存预警：" + product.getName();
            String content = "SKU=" + product.getSkuCode() + ", 当前库存=" + product.getStock();
            jdbcTemplate.update("INSERT INTO sys_announcement(id, titile, msg_content, sender, msg_category, "
                            + "msg_type, send_status, send_time, user_ids, create_by, create_time, del_flag, notice_type) "
                            + "VALUES(?,?,?,'system','2','1','1',NOW(),?,'system',NOW(),'0','system')",
                    annId, title, content, operatorUserId);
            jdbcTemplate.update("INSERT INTO sys_announcement_send(id, annt_id, user_id, read_flag, create_time) "
                            + "VALUES(?,?,?,0,NOW())",
                    UUID.randomUUID().toString().replace("-", ""), annId, operatorUserId);
            alerted++;
        }
        XxlJobHelper.log("low stock scanned={}, alerted={}", lowStock.size(), alerted);
        log.info("[XXL-JOB] stockAlertJob scanned={}, alerted={}", lowStock.size(), alerted);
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