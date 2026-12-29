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

/** 实训用户优惠券 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("ord_coupon_user")
public class OrdCouponUser extends JeecgEntity {

    @Schema(description = "优惠券ID")
    private String couponId;

    @Schema(description = "用户ID")
    private String userId;

    @Schema(description = "UNUSED/USED")
    private String status;

    @Schema(description = "核销订单号")
    private String useOrderNo;

    @Schema(description = "核销时间")
    private Date useTime;

    @TableLogic(value = "0", delval = "1")
    @Schema(description = "逻辑删除标记")
    private String delFlag;

}
