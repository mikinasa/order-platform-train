package org.jeecg.modules.order.entity;

import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;
import org.jeecg.common.system.base.entity.JeecgEntity;

import java.math.BigDecimal;
import java.util.Date;

/** 实训业务审计日志 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("ord_audit_log")
public class OrdAuditLog extends JeecgEntity {

    @Schema(description = "业务动作")
    private String bizType;

    @Schema(description = "业务单号")
    private String bizNo;

    @Schema(description = "操作人")
    private String operator;

    @Schema(description = "脱敏详情")
    private String detail;

    @Schema(description = "链路编号")
    private String traceId;

}
