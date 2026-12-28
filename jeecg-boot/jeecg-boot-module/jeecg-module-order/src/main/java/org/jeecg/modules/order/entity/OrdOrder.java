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

/**
 * 订单主表
 * TODO Day3 学生任务：补充状态机校验（CREATED/PAID/SHIPPED/COMPLETED/CANCELLED/TIMEOUT）
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("ord_order")
@Schema(description = "订单主表")
public class OrdOrder extends JeecgEntity {

    @Schema(description = "订单号")
    private String orderNo;

    @Schema(description = "用户ID")
    private String userId;

    @Schema(description = "订单总金额")
    private BigDecimal totalAmount;

    @Schema(description = "订单状态")
    private String status;

    @Schema(description = "支付时间")
    private Date payTime;

    @TableLogic(value = "0", delval = "1")
    @Schema(description = "逻辑删除标记")
    private String delFlag;
}
