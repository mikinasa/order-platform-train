package org.jeecg.modules.order.entity;

import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;
import org.jeecg.common.system.base.entity.JeecgEntity;

import java.math.BigDecimal;

/**
 * 商品 SKU
 * 生产级参考实现：Redis 详情缓存 + Lua 原子预扣库存 + 低库存预警阈值
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("ord_product")
@Schema(description = "商品SKU")
public class OrdProduct extends JeecgEntity {

    @Schema(description = "SKU编码")
    private String skuCode;

    @Schema(description = "商品名称")
    private String name;

    @Schema(description = "类目")
    private String category;

    @Schema(description = "单价")
    private BigDecimal price;

    @Schema(description = "可售库存")
    private Integer stock;

    @Schema(description = "商品图片URL（MinIO）")
    private String imageUrl;

    @Schema(description = "低库存预警阈值")
    private Integer warningStock;

    @Schema(description = "1上架 0下架")
    private Integer status;

    @Version
    @Schema(description = "乐观锁版本号")
    private Integer version;

    @TableLogic(value = "0", delval = "1")
    @Schema(description = "逻辑删除标记")
    private String delFlag;
}
