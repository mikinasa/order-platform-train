package org.jeecg.modules.order.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.apache.shiro.SecurityUtils;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.jeecg.common.api.vo.Result;
import org.jeecg.common.aspect.annotation.AutoLog;
import org.jeecg.common.system.base.controller.JeecgController;
import org.jeecg.common.system.vo.LoginUser;
import org.jeecg.modules.order.entity.OrdOrder;
import org.jeecg.modules.order.mq.OrderDlqRetryService;
import org.jeecg.modules.order.service.IOrdOrderService;
import org.jeecg.modules.order.support.RateLimit;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.*;

import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.List;

@Tag(name = "实训订单管理")
@RestController
@RequestMapping("/order/order")
public class OrdOrderController extends JeecgController<OrdOrder, IOrdOrderService> {

    @Autowired
    private IOrdOrderService ordOrderService;
    @Autowired
    private OrderDlqRetryService orderDlqRetryService;

    @Operation(summary = "订单分页列表（支持状态/时间/订单号筛选）")
    @GetMapping("/list")
    @RequiresPermissions("order:order:list")
    public Result<Page<OrdOrder>> list(@RequestParam(name = "pageNo", defaultValue = "1") Integer pageNo,
                                       @RequestParam(name = "pageSize", defaultValue = "10") Integer pageSize,
                                       @RequestParam(required = false) String status,
                                       @RequestParam(required = false) String orderNo,
                                       @RequestParam(required = false) String userId,
                                       @RequestParam(required = false) String createTimeStart,
                                       @RequestParam(required = false) String createTimeEnd,
                                       HttpServletRequest req) {
        return Result.OK(ordOrderService.page(new Page<>(pageNo, pageSize),
                buildQuery(status, orderNo, userId, createTimeStart, createTimeEnd)));
    }

    @Operation(summary = "导出订单CSV")
    @GetMapping("/export")
    @RequiresPermissions("order:order:export")
    @AutoLog(value = "订单-导出CSV", operateType = 1)
    public void export(@RequestParam(required = false) String status,
                       @RequestParam(required = false) String orderNo,
                       @RequestParam(required = false) String userId,
                       @RequestParam(required = false) String createTimeStart,
                       @RequestParam(required = false) String createTimeEnd,
                       @RequestParam(defaultValue = "5000") Integer limit,
                       HttpServletResponse response) throws Exception {
        int size = Math.min(Math.max(limit, 1), 5000);
        List<OrdOrder> rows = ordOrderService.list(buildQuery(status, orderNo, userId, createTimeStart, createTimeEnd)
                .last("LIMIT " + size));
        response.setContentType("text/csv;charset=UTF-8");
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"ord-orders.csv\"");
        try (PrintWriter writer = new PrintWriter(new java.io.OutputStreamWriter(
                response.getOutputStream(), StandardCharsets.UTF_8))) {
            writer.print('\uFEFF');
            writer.println("orderNo,userId,totalAmount,status,payTime,createTime");
            for (OrdOrder o : rows) {
                writer.println(String.join(",",
                        csv(o.getOrderNo()), csv(o.getUserId()), csv(String.valueOf(o.getTotalAmount())),
                        csv(o.getStatus()), csv(String.valueOf(o.getPayTime())), csv(String.valueOf(o.getCreateTime()))));
            }
        }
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
        return Result.OK(ordOrderService.listOrderItems(orderNo));
    }

    @Operation(summary = "订单状态流转轨迹")
    @GetMapping("/traces/{orderNo}")
    @RequiresPermissions("order:order:traces")
    public Result<?> traces(@PathVariable String orderNo) {
        return Result.OK(ordOrderService.listStatusLogs(orderNo));
    }
    @Operation(summary = "创建订单（幂等）")
    @PostMapping("/create")
    @RequiresPermissions("order:order:create")
    @AutoLog(value = "订单-创建", operateType = 2)
    @RateLimit(key = "order_create", limit = 60, window = 60)
    public Result<String> create(@Valid @RequestBody CreateOrderRequest request) {
        return Result.OK(ordOrderService.createOrder(currentUser(), request.productId(),
                request.quantity(), request.requestId()));
    }

    @Operation(summary = "抢购下单（Redis+Lua 预扣库存）")
    @PostMapping("/flash")
    @RequiresPermissions("order:order:flash")
    @AutoLog(value = "订单-抢购", operateType = 2)
    @RateLimit(key = "order_flash", limit = 30, window = 60)
    public Result<String> flash(@Valid @RequestBody CreateOrderRequest request) {
        return Result.OK(ordOrderService.flashOrder(currentUser(), request.productId(),
                request.quantity(), request.requestId()));
    }

    @Operation(summary = "多明细批量下单（地址快照 + 优惠券 + 多SKU事务）")
    @PostMapping("/createBatch")
    @RequiresPermissions("order:order:createBatch")
    @RateLimit(key = "order_batch", limit = 30, window = 60)
    @AutoLog(value = "订单-批量创建", operateType = 2)
    public Result<String> createBatch(@Valid @RequestBody CreateBatchRequest request) {
        return Result.OK(ordOrderService.createBatch(currentUser(), request.addressId(), request.couponId(),
                request.requestId(), request.items()));
    }

    @Operation(summary = "模拟支付 CREATED -> PAID")
    @PostMapping("/pay/{orderNo}")
    @RequiresPermissions("order:order:pay")
    public Result<String> pay(@PathVariable String orderNo) {
        ordOrderService.pay(orderNo);
        return Result.OK("PAID");
    }

    @Operation(summary = "订单发货 PAID -> SHIPPED")
    @PostMapping("/ship/{orderNo}")
    @RequiresPermissions("order:order:ship")
    public Result<String> ship(@PathVariable String orderNo) {
        ordOrderService.ship(orderNo);
        return Result.OK("SHIPPED");
    }
    @Operation(summary = "订单完成 SHIPPED -> COMPLETED")
    @PostMapping("/complete/{orderNo}")
    @RequiresPermissions("order:order:complete")
    public Result<String> complete(@PathVariable String orderNo) {
        ordOrderService.complete(orderNo);
        return Result.OK("COMPLETED");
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
    private LambdaQueryWrapper<OrdOrder> buildQuery(String status, String orderNo, String userId,
                                                    String start, String end) {
        return new LambdaQueryWrapper<OrdOrder>()
                .eq(status != null && !status.isBlank(), OrdOrder::getStatus, status)
                .like(orderNo != null && !orderNo.isBlank(), OrdOrder::getOrderNo, orderNo)
                .eq(userId != null && !userId.isBlank(), OrdOrder::getUserId, userId)
                .ge(start != null && !start.isBlank(), OrdOrder::getCreateTime, start == null || start.isBlank() ? null : normalizeTime(start, true))
                .le(end != null && !end.isBlank(), OrdOrder::getCreateTime, end == null || end.isBlank() ? null : normalizeTime(end, false))
                .orderByDesc(OrdOrder::getCreateTime);
    }
    private String normalizeTime(String value, boolean dayStart) {
        String v = value.trim();
        if (v.length() == 10) return dayStart ? v + " 00:00:00" : v + " 23:59:59";
        return v;
    }
    private String csv(String value) {
        String s = value == null ? "" : value;
        char q = (char) 34;
        return q + s.replace(String.valueOf(q), String.valueOf(q) + q) + q;
    }

    private String currentUser() {
        LoginUser loginUser = (LoginUser) SecurityUtils.getSubject().getPrincipal();
        return loginUser != null ? loginUser.getUsername() : "anonymous";
    }
    public record CreateBatchRequest(
            @NotBlank String addressId,
            String couponId,
            @NotBlank String requestId,
            @NotEmpty List<IOrdOrderService.BatchItem> items) {}
    public record CreateOrderRequest(
            @NotBlank String productId,
            @NotNull @Min(1) Integer quantity,
            @NotBlank String requestId) {}
}