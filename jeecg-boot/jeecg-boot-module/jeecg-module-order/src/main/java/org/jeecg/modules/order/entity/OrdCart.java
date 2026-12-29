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

/** 实训购物车 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("ord_cart")
public class OrdCart extends JeecgEntity {

    @Schema(description = "用户ID")
    private String userId;

    @Schema(description = "商品ID")
    private String productId;

    @Schema(description = "数量")
    private Integer quantity;

    @Schema(description = "是否勾选")
    private Integer selected;

    @TableLogic(value = "0", delval = "1")
    @Schema(description = "逻辑删除标记")
    private String delFlag;

}
