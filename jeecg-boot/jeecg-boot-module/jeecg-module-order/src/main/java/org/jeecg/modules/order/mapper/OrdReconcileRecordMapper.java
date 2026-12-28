package org.jeecg.modules.order.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.jeecg.modules.order.entity.OrdReconcileRecord;

@Mapper
public interface OrdReconcileRecordMapper extends BaseMapper<OrdReconcileRecord> {

    @Insert("INSERT INTO ord_reconcile_record(id, biz_date, order_count, total_amount, status, create_time) "
            + "VALUES(#{id}, #{bizDate}, #{orderCount}, #{totalAmount}, #{status}, NOW()) "
            + "ON DUPLICATE KEY UPDATE order_count=VALUES(order_count), total_amount=VALUES(total_amount), "
            + "status=VALUES(status), update_time=NOW()")
    int upsert(OrdReconcileRecord record);
}
