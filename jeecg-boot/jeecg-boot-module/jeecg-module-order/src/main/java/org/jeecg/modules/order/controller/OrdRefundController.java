package org.jeecg.modules.order.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.jeecg.common.api.vo.Result;
import org.jeecg.common.aspect.annotation.AutoLog;
import org.jeecg.modules.order.entity.OrdRefund;
import org.jeecg.modules.order.flowable.RefundWorkflowService;
import org.jeecg.modules.order.mapper.OrdRefundMapper;
import org.jeecg.modules.order.service.IOrdOrderService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@Tag(name = "实训售后退款")
@RestController
@RequestMapping("/order/refund")
public class OrdRefundController {
    @Autowired private OrdRefundMapper refundMapper;
    @Autowired private IOrdOrderService ordOrderService;
    @Autowired private RefundWorkflowService workflowService;

    @Operation(summary = "退款单列表")
    @GetMapping("/list")
    @RequiresPermissions("order:refund:list")
    public Result<Page<OrdRefund>> list(@RequestParam(defaultValue = "1") Integer pageNo,
                                        @RequestParam(defaultValue = "10") Integer pageSize,
                                        @RequestParam(required = false) String status,
                                        @RequestParam(required = false) String orderNo) {
        return Result.OK(refundMapper.selectPage(new Page<>(pageNo, pageSize),
                new LambdaQueryWrapper<OrdRefund>()
                        .eq(status != null && !status.isBlank(), OrdRefund::getStatus, status)
                        .like(orderNo != null && !orderNo.isBlank(), OrdRefund::getOrderNo, orderNo)
                        .orderByDesc(OrdRefund::getCreateTime)));
    }

    @Operation(summary = "申请退款（自动启动 Flowable 审批流）")
    @PostMapping("/apply")
    @RequiresPermissions("order:refund:apply")
    @AutoLog(value = "退款-申请", operateType = 2)
    public Result<String> apply(@RequestBody ApplyRequest req) {
        String refundNo = ordOrderService.applyRefund(req.orderNo(), req.productId(), req.quantity(), req.reason());
        workflowService.start(refundNo, currentUser());
        return Result.OK(refundNo);
    }

    @Operation(summary = "管理员直审退款（终止审批流并直接裁决）")
    @PostMapping("/audit")
    @RequiresPermissions("order:refund:audit")
    @AutoLog(value = "退款-审核", operateType = 3)
    public Result<String> audit(@RequestBody AuditRequest req) {
        workflowService.terminate(req.refundNo(), currentUser(), "ADMIN_OVERRIDE");
        ordOrderService.auditRefund(req.refundNo(), req.approve(), req.reason());
        return Result.OK(req.approve() ? "APPROVED" : "REJECTED");
    }

    public record ApplyRequest(String orderNo, String productId, Integer quantity, String reason) {}
    public record AuditRequest(String refundNo, boolean approve, String reason) {}

    private String currentUser() {
        try {
            Object principal = org.apache.shiro.SecurityUtils.getSubject().getPrincipal();
            if (principal instanceof org.jeecg.common.system.vo.LoginUser u) return u.getUsername();
        } catch (Exception ignored) {}
        return "anonymous";
    }
}