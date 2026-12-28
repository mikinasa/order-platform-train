package org.jeecg.modules.order.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;
import org.jeecg.common.system.base.entity.JeecgEntity;

import java.util.Date;

@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("ord_order_status_log")
@Schema(description = "订单状态流转轨迹")
public class OrdOrderStatusLog extends JeecgEntity {
    private String orderNo;
    private String fromStatus;
    private String toStatus;
    private String operator;
    private String reason;
    private String traceId;
    private Date createTime;
}