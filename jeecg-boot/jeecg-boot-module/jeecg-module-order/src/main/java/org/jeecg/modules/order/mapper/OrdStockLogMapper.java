package org.jeecg.modules.order.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.jeecg.modules.order.entity.OrdStockLog;

import java.math.BigDecimal;
import java.util.Date;

@Mapper
public interface OrdStockLogMapper extends BaseMapper<OrdStockLog> {

    @Select("SELECT COALESCE(SUM(ABS(l.change_amount) * i.price), 0) FROM ord_stock_log l "
            + "JOIN ord_order_item i ON i.order_no = l.biz_no AND i.product_id = l.product_id "
            + "JOIN ord_order o ON o.order_no = l.biz_no "
            + "WHERE l.biz_type = 'ORDER_DEDUCT' AND l.create_time >= #{start} AND l.create_time < #{end} "
            + "AND o.create_time >= #{start} AND o.create_time < #{end} "
            + "AND o.status NOT IN ('CANCELLED','TIMEOUT')")
    BigDecimal sumDailyDeductAmount(@Param("start") Date start, @Param("end") Date end);
}