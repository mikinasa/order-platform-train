package org.jeecg.modules.order.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.jeecg.common.api.vo.Result;
import org.jeecg.modules.order.entity.OrdAuditLog;
import org.jeecg.modules.order.mapper.OrdAuditLogMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@Tag(name = "实训业务审计")
@RestController
@RequestMapping("/order/audit")
public class OrdAuditController {
    @Autowired private OrdAuditLogMapper auditLogMapper;

    @Operation(summary = "业务审计日志查询（已脱敏）")
    @GetMapping("/list")
    @RequiresPermissions("order:audit:list")
    public Result<Page<OrdAuditLog>> list(@RequestParam(defaultValue = "1") Integer pageNo,
                                          @RequestParam(defaultValue = "10") Integer pageSize,
                                          @RequestParam(required = false) String bizType,
                                          @RequestParam(required = false) String bizNo,
                                          @RequestParam(required = false) String operator) {
        return Result.OK(auditLogMapper.selectPage(new Page<>(pageNo, pageSize),
                new LambdaQueryWrapper<OrdAuditLog>()
                        .eq(bizType != null && !bizType.isBlank(), OrdAuditLog::getBizType, bizType)
                        .like(bizNo != null && !bizNo.isBlank(), OrdAuditLog::getBizNo, bizNo)
                        .eq(operator != null && !operator.isBlank(), OrdAuditLog::getOperator, operator)
                        .orderByDesc(OrdAuditLog::getCreateTime)));
    }
}
