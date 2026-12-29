package org.jeecg.modules.order.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.jeecg.modules.order.entity.OrdOrderItem;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

@Mapper
public interface OrdOrderItemMapper extends BaseMapper<OrdOrderItem> {

    @Select("SELECT * FROM ord_order_item WHERE order_no = #{orderNo} ORDER BY create_time")
    List<OrdOrderItem> selectByOrderNo(@Param("orderNo") String orderNo);

    @Select("SELECT COALESCE(SUM(i.price * i.quantity), 0) FROM ord_order_item i "
            + "JOIN ord_order o ON o.order_no = i.order_no "
            + "WHERE o.create_time >= #{start} AND o.create_time < #{end} "
            + "AND o.status NOT IN ('CANCELLED','TIMEOUT')")
    BigDecimal sumDailyAmount(@Param("start") Date start, @Param("end") Date end);
}