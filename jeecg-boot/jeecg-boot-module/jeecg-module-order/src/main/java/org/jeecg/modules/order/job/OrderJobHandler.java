package org.jeecg.modules.order.job;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xxl.job.core.context.XxlJobHelper;
import com.xxl.job.core.handler.annotation.XxlJob;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jeecg.modules.order.constant.OrderStatus;
import org.jeecg.modules.order.entity.OrdOrder;
import org.jeecg.modules.order.entity.OrdReconcileRecord;
import org.jeecg.modules.order.mapper.OrdReconcileRecordMapper;
import org.jeecg.modules.order.mq.OrderEventPublisher;
import org.jeecg.modules.order.service.IOrdOrderService;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class OrderJobHandler {

    private final IOrdOrderService ordOrderService;
    private final OrdReconcileRecordMapper reconcileRecordMapper;
    private final OrderEventPublisher orderEventPublisher;

    @XxlJob("closeTimeoutOrderJob")
    public void closeTimeoutOrderJob(String param) {
        int timeoutMinutes = 30;
        if (param != null && !param.isBlank()) {
            try {
                timeoutMinutes = Integer.parseInt(param.trim());
            } catch (NumberFormatException ignored) {
                XxlJobHelper.log("invalid param, using default 30 minutes");
            }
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

        OrdReconcileRecord record = new OrdReconcileRecord();
        record.setId("reconcile_" + bizDate);
        record.setBizDate(Date.from(bizDate.atStartOfDay(ZoneId.systemDefault()).toInstant()));
        record.setOrderCount(orders.size());
        record.setTotalAmount(total);
        record.setStatus("SUCCESS");
        reconcileRecordMapper.upsert(record);
        XxlJobHelper.log("reconcile bizDate={}, orderCount={}, totalAmount={}", bizDate, orders.size(), total);
        log.info("[XXL-JOB] dailyReconcileJob bizDate={}, count={}, amount={}", bizDate, orders.size(), total);
    }

    @XxlJob("retryPendingMessageJob")
    public void retryPendingMessageJob(String param) {
        int limit = 20;
        if (param != null && !param.isBlank()) {
            try {
                limit = Integer.parseInt(param.trim());
            } catch (NumberFormatException ignored) {
                XxlJobHelper.log("invalid param, using default 20");
            }
        }
        int retried = orderEventPublisher.retryPending(limit);
        XxlJobHelper.log("pending outbox retried={}", retried);
        log.info("[XXL-JOB] retryPendingMessageJob retried={}", retried);
    }
}
