package org.jeecg.modules.order.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.jeecg.modules.order.entity.OrdReconcileRecord;

@Mapper
public interface OrdReconcileRecordMapper extends BaseMapper<OrdReconcileRecord> {

    @Insert("INSERT INTO ord_reconcile_record(id, biz_date, order_count, total_amount, order_amount, "
            + "stock_amount, diff_amount, status, create_time) "
            + "VALUES(#{id}, #{bizDate}, #{orderCount}, #{totalAmount}, #{orderAmount}, "
            + "#{stockAmount}, #{diffAmount}, #{status}, NOW()) "
            + "ON DUPLICATE KEY UPDATE order_count=VALUES(order_count), total_amount=VALUES(total_amount), "
            + "order_amount=VALUES(order_amount), stock_amount=VALUES(stock_amount), "
            + "diff_amount=VALUES(diff_amount), status=VALUES(status), update_time=NOW()")
    int upsert(OrdReconcileRecord record);
}