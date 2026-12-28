package org.jeecg.modules.order.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;
import org.jeecg.common.system.base.entity.JeecgEntity;

@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("ord_message_log")
@Schema(description = "???????????????")
public class OrdMessageLog extends JeecgEntity {

    private String messageId;
    private String topic;
    private String status;
    private String payload;
    private Integer retryCount;
}
