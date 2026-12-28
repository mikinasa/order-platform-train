package org.jeecg.modules.order.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.jeecg.common.api.vo.Result;

import org.jeecg.modules.order.entity.OrdStockLog;
import org.jeecg.modules.order.mapper.OrdStockLogMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@Tag(name = "实训库存流水")
@RestController
@RequestMapping("/order/stock/log")
public class OrdStockLogController {

    @Autowired
    private OrdStockLogMapper stockLogMapper;

    @Operation(summary = "库存流水分页查询")
    @GetMapping("/list")
    @RequiresPermissions("order:stock:list")
    public Result<Page<OrdStockLog>> list(@RequestParam(defaultValue = "1") Integer pageNo,
                                          @RequestParam(defaultValue = "10") Integer pageSize,
                                          @RequestParam(required = false) String productId,
                                          @RequestParam(required = false) String bizType,
                                          @RequestParam(required = false) String bizNo) {
        return Result.OK(stockLogMapper.selectPage(new Page<>(pageNo, pageSize),
                new LambdaQueryWrapper<OrdStockLog>()
                        .eq(productId != null && !productId.isBlank(), OrdStockLog::getProductId, productId)
                        .eq(bizType != null && !bizType.isBlank(), OrdStockLog::getBizType, bizType)
                        .like(bizNo != null && !bizNo.isBlank(), OrdStockLog::getBizNo, bizNo)
                        .orderByDesc(OrdStockLog::getCreateTime)));
    }
}