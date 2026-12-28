package org.jeecg.modules.order.job;

import com.xxl.job.core.context.XxlJobHelper;
import com.xxl.job.core.handler.annotation.XxlJob;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** xxl-job 业务任务骨架（基座）：学员按 Day5 任务卡实现业务并配置调度 */
@Slf4j
@Component
public class OrderJobHandler {

    @XxlJob("closeTimeoutOrderJob")
    public void closeTimeoutOrderJob(String param) {
        // TODO Day5: 扫描超时未支付订单，状态机关单 + 回滚库存 + 写 ord_stock_log
        XxlJobHelper.log("TODO: closeTimeoutOrderJob, param={}", param);
    }

    @XxlJob("dailyReconcileJob")
    public void dailyReconcileJob(String param) {
        // TODO Day5: 按 biz_date 聚合订单写入 ord_reconcile_record（唯一键幂等）
        XxlJobHelper.log("TODO: dailyReconcileJob, param={}", param);
    }

    @XxlJob("retryPendingMessageJob")
    public void retryPendingMessageJob(String param) {
        // TODO Day5: 扫描本地消息表 PENDING 记录并补偿重发
        XxlJobHelper.log("TODO: retryPendingMessageJob, param={}", param);
    }
}
