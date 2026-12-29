package org.jeecg.modules.order.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;
import org.jeecg.modules.order.entity.OrdCart;

public interface OrdCartMapper extends BaseMapper<OrdCart> {

    /** 购物车是临时数据，物理删除避免 uk_user_product 与逻辑删除冲突 */
    @Delete("DELETE FROM ord_cart WHERE user_id = #{userId} AND product_id = #{productId}")
    int deletePhysicalByUserAndProduct(@Param("userId") String userId, @Param("productId") String productId);

    @Delete("DELETE FROM ord_cart WHERE id = #{id} AND user_id = #{userId}")
    int deletePhysicalById(@Param("id") String id, @Param("userId") String userId);

    @Delete("DELETE FROM ord_cart WHERE user_id = #{userId}")
    int deletePhysicalByUser(@Param("userId") String userId);
}
