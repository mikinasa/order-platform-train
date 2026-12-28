package org.jeecg.modules.order.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.apache.shiro.SecurityUtils;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.jeecg.common.api.vo.Result;
import org.jeecg.common.aspect.annotation.AutoLog;
import org.jeecg.common.system.base.controller.JeecgController;
import org.jeecg.common.system.vo.LoginUser;
import org.jeecg.modules.order.entity.OrdOrder;
import org.jeecg.modules.order.service.IOrdOrderService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@Tag(name = "实训订单管理")
@RestController
@RequestMapping("/order/order")
public class OrdOrderController extends JeecgController<OrdOrder, IOrdOrderService> {

    @Autowired
    private IOrdOrderService ordOrderService;

    @Operation(summary = "订单分页列表")
    @GetMapping("/list")
    @RequiresPermissions("order:order:list")
    public Result<Page<OrdOrder>> list(@RequestParam(name = "pageNo", defaultValue = "1") Integer pageNo,
                                       @RequestParam(name = "pageSize", defaultValue = "10") Integer pageSize,
                                       HttpServletRequest req) {
        return Result.OK(ordOrderService.page(new Page<>(pageNo, pageSize),
                new LambdaQueryWrapper<OrdOrder>().orderByDesc(OrdOrder::getCreateTime)));
    }

    @Operation(summary = "订单详情")
    @GetMapping("/queryById/{id}")
    @RequiresPermissions("order:order:detail")
    public Result<OrdOrder> queryById(@PathVariable String id) {
        return Result.OK(ordOrderService.getById(id));
    }

    @Operation(summary = "创建订单（幂等）")
    @PostMapping("/create")
    @RequiresPermissions("order:order:create")
    @AutoLog(value = "订单-创建", operateType = 2)
    public Result<String> create(@RequestBody CreateOrderRequest request) {
        return Result.OK(ordOrderService.createOrder(currentUser(), request.productId(),
                request.quantity(), request.requestId()));
    }

    // TODO Day3: 增加 GET /items/{orderNo}、POST /pay/{orderNo}、POST /cancel/{orderNo}（状态机 + 库存流水）
    // TODO Day2: 增加 POST /flash（Redis + Lua 原子预扣库存）
    // TODO Day6: 增加 POST /dlq/retry（死信队列与本地消息表补偿）

    private String currentUser() {
        LoginUser loginUser = (LoginUser) SecurityUtils.getSubject().getPrincipal();
        return loginUser != null ? loginUser.getUsername() : "anonymous";
    }

    public record CreateOrderRequest(String productId, Integer quantity, String requestId) {}
}
