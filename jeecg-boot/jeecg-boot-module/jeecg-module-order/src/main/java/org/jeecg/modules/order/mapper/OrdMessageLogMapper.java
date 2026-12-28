package org.jeecg.modules.order.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import org.jeecg.modules.order.entity.OrdMessageLog;

import java.util.List;

@Mapper
public interface OrdMessageLogMapper extends BaseMapper<OrdMessageLog> {

    @Insert("INSERT IGNORE INTO ord_message_log(id, message_id, topic, status, create_time) "
            + "VALUES(#{id}, #{messageId}, #{topic}, #{status}, NOW())")
    int insertIfAbsent(OrdMessageLog log);

    @Update("UPDATE ord_message_log SET status='SENT', update_time=NOW() "
            + "WHERE message_id=#{messageId} AND status='PENDING'")
    int markSent(@Param("messageId") String messageId);

    @Update("UPDATE ord_message_log SET status='CONSUMED', update_time=NOW() "
            + "WHERE message_id=#{messageId} AND status<>'CONSUMED'")
    int markConsumed(@Param("messageId") String messageId);

    @Update("UPDATE ord_message_log SET retry_count=retry_count+1, update_time=NOW() "
            + "WHERE message_id=#{messageId}")
    int increaseRetry(@Param("messageId") String messageId);

    @Select("SELECT * FROM ord_message_log WHERE status='PENDING' ORDER BY create_time LIMIT #{limit}")
    List<OrdMessageLog> findPending(@Param("limit") int limit);

    @Select("SELECT * FROM ord_message_log WHERE message_id=#{messageId}")
    OrdMessageLog findByMessageId(@Param("messageId") String messageId);
}
