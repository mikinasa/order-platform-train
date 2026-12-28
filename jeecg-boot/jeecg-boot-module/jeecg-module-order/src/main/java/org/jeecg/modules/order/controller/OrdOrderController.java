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
import org.jeecg.modules.order.mq.OrderDlqRetryService;
import org.jeecg.modules.order.service.IOrdOrderService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@Tag(name = "实训订单管理")
@RestController
@RequestMapping("/order/order")
public class OrdOrderController extends JeecgController<OrdOrder, IOrdOrderService> {

    @Autowired
    private IOrdOrderService ordOrderService;
    @Autowired
    private OrderDlqRetryService orderDlqRetryService;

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

    @Operation(summary = "订单明细")
    @GetMapping("/items/{orderNo}")
    @RequiresPermissions("order:order:detail")
    public Result<?> items(@PathVariable String orderNo) {
        return Result.OK(ordOrderService.getOrderItem(orderNo));
    }

    @Operation(summary = "创建订单（幂等）")
    @PostMapping("/create")
    @RequiresPermissions("order:order:create")
    @AutoLog(value = "订单-创建", operateType = 2)
    public Result<String> create(@RequestBody CreateOrderRequest request) {
        return Result.OK(ordOrderService.createOrder(currentUser(), request.productId(),
                request.quantity(), request.requestId()));
    }

    @Operation(summary = "抢购下单（Redis+Lua 预扣库存）")
    @PostMapping("/flash")
    @RequiresPermissions("order:order:flash")
    @AutoLog(value = "订单-抢购", operateType = 2)
    public Result<String> flash(@RequestBody CreateOrderRequest request) {
        return Result.OK(ordOrderService.flashOrder(currentUser(), request.productId(),
                request.quantity(), request.requestId()));
    }

    @Operation(summary = "模拟支付")
    @PostMapping("/pay/{orderNo}")
    @RequiresPermissions("order:order:pay")
    public Result<String> pay(@PathVariable String orderNo) {
        ordOrderService.pay(orderNo);
        return Result.OK("PAID");
    }

    @Operation(summary = "取消订单并回滚库存")
    @PostMapping("/cancel/{orderNo}")
    @RequiresPermissions("order:order:cancel")
    public Result<String> cancel(@PathVariable String orderNo) {
        ordOrderService.cancel(orderNo, "ORDER_ROLLBACK");
        return Result.OK("CANCELLED");
    }

    @Operation(summary = "死信队列重投")
    @PostMapping("/dlq/retry")
    @RequiresPermissions("order:order:dlqRetry")
    public Result<Integer> retryDlq(@RequestParam(name = "max", defaultValue = "10") Integer max) {
        return Result.OK(orderDlqRetryService.retry(max));
    }

    private String currentUser() {
        LoginUser loginUser = (LoginUser) SecurityUtils.getSubject().getPrincipal();
        return loginUser != null ? loginUser.getUsername() : "anonymous";
    }

    public record CreateOrderRequest(String productId, Integer quantity, String requestId) {}
}
