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

/** 实训收货地址 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("ord_address")
public class OrdAddress extends JeecgEntity {

    @Schema(description = "用户ID")
    private String userId;

    @Schema(description = "收货人")
    private String receiver;

    @Schema(description = "手机号")
    private String phone;

    @Schema(description = "省")
    private String province;

    @Schema(description = "市")
    private String city;

    @Schema(description = "区")
    private String district;

    @Schema(description = "详细地址")
    private String detail;

    @Schema(description = "是否默认")
    private Integer isDefault;

    @TableLogic(value = "0", delval = "1")
    @Schema(description = "逻辑删除标记")
    private String delFlag;

}
