package org.jeecg.modules.order.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;
import org.jeecg.common.system.base.entity.JeecgEntity;

import java.math.BigDecimal;

@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("ord_order_item")
@Schema(description = "订单明细")
public class OrdOrderItem extends JeecgEntity {

    private String orderNo;
    private String productId;
    private String productName;
    private BigDecimal price;
    private Integer quantity;
}
