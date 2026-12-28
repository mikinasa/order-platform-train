package org.jeecg.modules.order.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.jeecg.common.api.vo.Result;
import org.jeecg.common.aspect.annotation.AutoLog;
import org.jeecg.modules.order.entity.OrdMessageLog;
import org.jeecg.modules.order.mapper.OrdMessageLogMapper;
import org.jeecg.modules.order.mq.OrderEventPublisher;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@Tag(name = "实训消息运维")
@RestController
@RequestMapping("/order/message")
public class OrdMessageController {

    @Autowired
    private OrdMessageLogMapper messageLogMapper;
    @Autowired
    private OrderEventPublisher publisher;

    @Operation(summary = "本地消息表分页查询")
    @GetMapping("/list")
    @RequiresPermissions("order:message:list")
    public Result<Page<OrdMessageLog>> list(@RequestParam(defaultValue = "1") Integer pageNo,
                                            @RequestParam(defaultValue = "10") Integer pageSize,
                                            @RequestParam(required = false) String status,
                                            @RequestParam(required = false) String messageId) {
        return Result.OK(messageLogMapper.selectPage(new Page<>(pageNo, pageSize),
                new LambdaQueryWrapper<OrdMessageLog>()
                        .eq(status != null && !status.isBlank(), OrdMessageLog::getStatus, status)
                        .like(messageId != null && !messageId.isBlank(), OrdMessageLog::getMessageId, messageId)
                        .orderByDesc(OrdMessageLog::getCreateTime)));
    }

    @Operation(summary = "按 messageId 单条重投")
    @PostMapping("/retry/{messageId}")
    @RequiresPermissions("order:message:retry")
    @AutoLog(value = "消息-单条重投", operateType = 2)
    public Result<Integer> retry(@PathVariable String messageId) {
        return Result.OK(publisher.retryOne(messageId));
    }
}