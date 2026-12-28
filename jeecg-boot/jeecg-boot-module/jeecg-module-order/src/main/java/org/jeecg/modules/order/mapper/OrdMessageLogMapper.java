package org.jeecg.modules.order.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.jeecg.modules.order.entity.OrdMessageLog;

@Mapper
public interface OrdMessageLogMapper extends BaseMapper<OrdMessageLog> {

    @Insert("INSERT IGNORE INTO ord_message_log(id, message_id, topic, status, create_time) "
            + "VALUES(#{id}, #{messageId}, #{topic}, #{status}, NOW())")
    int insertIfAbsent(OrdMessageLog log);

    // TODO Day5: markSent / markConsumed / increaseRetry / findPending（本地消息表补偿）
}
