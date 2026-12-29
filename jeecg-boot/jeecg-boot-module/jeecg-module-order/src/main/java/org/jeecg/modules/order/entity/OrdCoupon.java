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

/** 实训优惠券模板 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("ord_coupon")
public class OrdCoupon extends JeecgEntity {

    @Schema(description = "券编码")
    private String couponCode;

    @Schema(description = "券名称")
    private String name;

    @Schema(description = "FIXED/PERCENT")
    private String type;

    @Schema(description = "固定优惠金额")
    private BigDecimal discountAmount;

    @Schema(description = "折扣率")
    private BigDecimal discountRate;

    @Schema(description = "使用门槛")
    private BigDecimal minAmount;

    @Schema(description = "封顶金额")
    private BigDecimal maxDiscount;

    @Schema(description = "发放总量")
    private Integer totalCount;

    @Schema(description = "已使用数")
    private Integer usedCount;

    @Schema(description = "生效时间")
    private Date startTime;

    @Schema(description = "失效时间")
    private Date endTime;

    @Schema(description = "启用状态")
    private Integer status;

    @TableLogic(value = "0", delval = "1")
    @Schema(description = "逻辑删除标记")
    private String delFlag;

}
