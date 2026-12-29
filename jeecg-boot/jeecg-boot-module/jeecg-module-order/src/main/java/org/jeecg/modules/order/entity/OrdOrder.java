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
 * 生产级参考实现：OrderStatus 状态机 + ord_order_status_log 流转轨迹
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

    @Schema(description = "收货人快照")
    private String receiver;

    @Schema(description = "收货手机号快照")
    private String phone;

    @Schema(description = "收货地址快照")
    private String address;

    @Schema(description = "商品金额合计")
    private BigDecimal goodsAmount;

    @Schema(description = "优惠金额")
    private BigDecimal discountAmount;

    @Schema(description = "优惠券ID")
    private String couponId;

    @Schema(description = "优惠券编码快照")
    private String couponCode;

    @Schema(description = "下单幂等请求号")
    private String requestId;

    @Schema(description = "订单状态")
    private String status;

    @Schema(description = "支付时间")
    private Date payTime;

    @TableLogic(value = "0", delval = "1")
    @Schema(description = "逻辑删除标记")
    private String delFlag;
}
