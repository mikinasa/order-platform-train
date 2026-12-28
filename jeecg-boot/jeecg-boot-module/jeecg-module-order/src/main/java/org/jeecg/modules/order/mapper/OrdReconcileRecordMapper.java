package org.jeecg.modules.order.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.jeecg.modules.order.entity.OrdReconcileRecord;

@Mapper
public interface OrdReconcileRecordMapper extends BaseMapper<OrdReconcileRecord> {
    // TODO Day5: 按 biz_date 唯一键 upsert 对账结果
}
