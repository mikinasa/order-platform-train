package org.jeecg.modules.order.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;
import org.jeecg.common.system.base.entity.JeecgEntity;

@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("ord_stock_log")
@Schema(description = "库存流水")
public class OrdStockLog extends JeecgEntity {

    private String productId;
    private Integer changeAmount;
    private Integer beforeStock;
    private Integer afterStock;
    private String bizType;
    private String bizNo;
}
