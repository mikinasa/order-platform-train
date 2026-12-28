package org.jeecg.modules.order.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.jeecg.common.api.vo.Result;
import org.jeecg.modules.order.entity.OrdReconcileRecord;
import org.jeecg.modules.order.mapper.OrdReconcileRecordMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@Tag(name = "实训对账记录")
@RestController
@RequestMapping("/order/reconcile")
public class OrdReconcileController {

    @Autowired
    private OrdReconcileRecordMapper reconcileRecordMapper;

    @Operation(summary = "对账记录分页查询")
    @GetMapping("/list")
    @RequiresPermissions("order:reconcile:list")
    public Result<Page<OrdReconcileRecord>> list(@RequestParam(defaultValue = "1") Integer pageNo,
                                                 @RequestParam(defaultValue = "10") Integer pageSize,
                                                 @RequestParam(required = false) String status) {
        return Result.OK(reconcileRecordMapper.selectPage(new Page<>(pageNo, pageSize),
                new LambdaQueryWrapper<OrdReconcileRecord>()
                        .eq(status != null && !status.isBlank(), OrdReconcileRecord::getStatus, status)
                        .orderByDesc(OrdReconcileRecord::getBizDate)));
    }
}