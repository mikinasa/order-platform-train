package org.jeecg.modules.order.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.jeecg.common.api.vo.Result;
import org.jeecg.common.aspect.annotation.AutoLog;
import org.jeecg.modules.order.flowable.RefundWorkflowService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Flowable 退款审批流：流程定义、待办任务、审批与流程轨迹 */
@Tag(name = "实训退款审批流(Flowable)")
@RestController
@RequestMapping("/order/refund")
public class OrdRefundFlowController {
    @Autowired private RefundWorkflowService workflowService;

    @Operation(summary = "查询退款审批流程定义")
    @GetMapping("/process/definition")
    @RequiresPermissions("order:refund:list")
    public Result<Map<String, Object>> definition() {
        return Result.OK(workflowService.definition());
    }

    @Operation(summary = "启动退款审批流")
    @PostMapping("/process/start")
    @RequiresPermissions("order:refund:apply")
    @AutoLog(value = "退款流-启动", operateType = 2)
    public Result<String> start(@RequestBody StartRequest req) {
        return Result.OK(workflowService.start(req.refundNo(), currentUser()));
    }

    @Operation(summary = "待办审批任务列表")
    @GetMapping("/tasks")
    @RequiresPermissions("order:refund:task:list")
    public Result<List<Map<String, Object>>> tasks(@RequestParam(required = false) String assignee) {
        return Result.OK(workflowService.pendingTasks(assignee));
    }

    @Operation(summary = "审批任务（通过/驳回）")
    @PostMapping("/tasks/complete")
    @RequiresPermissions("order:refund:task:complete")
    @AutoLog(value = "退款流-审批", operateType = 3)
    public Result<String> complete(@RequestBody CompleteRequest req) {
        return Result.OK(workflowService.complete(req.taskId(), req.approve(), req.comment(), currentUser()));
    }

    @Operation(summary = "退款流程状态与历史轨迹")
    @GetMapping("/process/status")
    @RequiresPermissions("order:refund:list")
    public Result<Map<String, Object>> status(@RequestParam String refundNo) {
        return Result.OK(workflowService.status(refundNo));
    }

    public record StartRequest(String refundNo) {}
    public record CompleteRequest(String taskId, boolean approve, String comment) {}

    private String currentUser() {
        try {
            Object principal = org.apache.shiro.SecurityUtils.getSubject().getPrincipal();
            if (principal instanceof org.jeecg.common.system.vo.LoginUser u) return u.getUsername();
        } catch (Exception ignored) {}
        return "anonymous";
    }
}