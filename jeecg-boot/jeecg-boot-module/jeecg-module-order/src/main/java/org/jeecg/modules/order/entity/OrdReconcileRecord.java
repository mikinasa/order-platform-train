package org.jeecg.modules.order.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;
import org.jeecg.common.system.base.entity.JeecgEntity;

import java.math.BigDecimal;
import java.util.Date;

@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("ord_reconcile_record")
@Schema(description = "日终对账记录")
public class OrdReconcileRecord extends JeecgEntity {

    private Date bizDate;
    private Integer orderCount;
    private BigDecimal totalAmount;
    private BigDecimal orderAmount;
    private BigDecimal stockAmount;
    private BigDecimal diffAmount;
    private String status;
}
