package org.jeecg.modules.order.flowable;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.flowable.engine.HistoryService;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.task.api.history.HistoricTaskInstance;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.task.api.Task;
import org.flowable.task.api.TaskQuery;
import org.jeecg.common.exception.JeecgBootException;
import org.jeecg.modules.order.entity.OrdRefund;
import org.jeecg.modules.order.mapper.OrdRefundMapper;
import org.jeecg.modules.order.service.IOrdOrderService;
import org.jeecg.modules.order.support.OrderAuditService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Flowable 8 refund approval: service -> manager -> finance by amount. */
@Service
@RequiredArgsConstructor
public class RefundWorkflowService {
    public static final String PROCESS_KEY = "refundApproval";

    private final RuntimeService runtimeService;
    private final TaskService taskService;
    private final HistoryService historyService;
    private final RepositoryService repositoryService;
    private final OrdRefundMapper refundMapper;
    private final IOrdOrderService ordOrderService;
    private final OrderAuditService auditService;

    @Transactional(rollbackFor = Exception.class)
    public String start(String refundNo, String operator) {
        deployIfMissing();
        OrdRefund refund = requireRefund(refundNo);
        if (!"APPLYING".equals(refund.getStatus())) {
            throw new JeecgBootException("退款单不在待审核状态", 409);
        }
        if (refund.getProcessInstanceId() != null && !refund.getProcessInstanceId().isBlank()
                && runtimeService.createProcessInstanceQuery().processInstanceId(refund.getProcessInstanceId()).count() > 0) {
            return refund.getProcessInstanceId();
        }
        Map<String, Object> vars = new HashMap<>();
        vars.put("refundNo", refund.getRefundNo());
        vars.put("orderNo", refund.getOrderNo());
        vars.put("amount", refund.getAmount());
        vars.put("reason", refund.getReason() == null ? "" : refund.getReason());
        vars.put("applicant", operator == null ? "anonymous" : operator);
        vars.put("approved", false);
        vars.put("serviceAssignee", "admin");
        vars.put("managerAssignee", "zhangsan");
        vars.put("financeAssignee", "admin");
        ProcessInstance pi = runtimeService.startProcessInstanceByKey(PROCESS_KEY, vars);
        refund.setProcessInstanceId(pi.getId());
        refundMapper.updateById(refund);
        auditService.record("REFUND_FLOW_START", refundNo, operator, "processInstanceId=" + pi.getId() + ", amount=" + refund.getAmount());
        return pi.getId();
    }

    public List<Map<String, Object>> pendingTasks(String assignee) {
        TaskQuery query = taskService.createTaskQuery().processDefinitionKey(PROCESS_KEY).active();
        if (assignee != null && !assignee.isBlank()) query.taskAssignee(assignee);
        List<Map<String, Object>> result = new ArrayList<>();
        for (Task task : query.list()) {
            Map<String, Object> vars = runtimeService.getVariables(task.getProcessInstanceId());
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("taskId", task.getId());
            row.put("taskName", task.getName());
            row.put("taskKey", task.getTaskDefinitionKey());
            row.put("assignee", task.getAssignee());
            row.put("processInstanceId", task.getProcessInstanceId());
            row.put("refundNo", vars.get("refundNo"));
            row.put("orderNo", vars.get("orderNo"));
            row.put("amount", vars.get("amount"));
            row.put("reason", vars.get("reason"));
            row.put("createTime", task.getCreateTime());
            result.add(row);
        }
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public String complete(String taskId, boolean approve, String comment, String operator) {
        Task task = taskService.createTaskQuery().taskId(taskId).singleResult();
        if (task == null) throw new JeecgBootException("审批任务不存在或已处理", 404);
        if (!"admin".equals(operator) && !operator.equals(task.getAssignee())) {
            throw new JeecgBootException("无权审批该任务", 403);
        }
        String pid = task.getProcessInstanceId();
        Map<String, Object> vars = runtimeService.getVariables(pid);
        String refundNo = String.valueOf(vars.get("refundNo"));
        Map<String, Object> decision = new HashMap<>();
        decision.put("approved", approve);
        decision.put("comment", comment == null ? "" : comment);
        decision.put("approver", operator);
        taskService.complete(taskId, decision);
        auditService.record("REFUND_FLOW_TASK", refundNo, operator,
                "node=" + task.getName() + ", approve=" + approve + ", comment=" + (comment == null ? "" : comment));

        ProcessInstance pi = runtimeService.createProcessInstanceQuery().processInstanceId(pid).singleResult();
        if (pi != null) {
            List<Task> next = taskService.createTaskQuery().processInstanceId(pid).active().list();
            return "NEXT:" + (next.isEmpty() ? "GATEWAY" : next.get(0).getTaskDefinitionKey());
        }
        long approvedEnd = historyService.createHistoricActivityInstanceQuery()
                .processInstanceId(pid).activityId("approved_end").count();
        boolean finalApproved = approvedEnd > 0;
        ordOrderService.auditRefund(refundNo, finalApproved, comment == null || comment.isBlank() ? "审批流结束" : comment);
        auditService.record("REFUND_FLOW_END", refundNo, operator, "result=" + (finalApproved ? "APPROVED" : "REJECTED"));
        return finalApproved ? "APPROVED" : "REJECTED";
    }

    @Transactional(rollbackFor = Exception.class)
    public void terminate(String refundNo, String operator, String reason) {
        OrdRefund refund = refundMapper.selectOne(new LambdaQueryWrapper<OrdRefund>()
                .eq(OrdRefund::getRefundNo, refundNo).last("LIMIT 1"));
        if (refund == null || refund.getProcessInstanceId() == null) return;
        String pid = refund.getProcessInstanceId();
        if (runtimeService.createProcessInstanceQuery().processInstanceId(pid).count() > 0) {
            runtimeService.deleteProcessInstance(pid, reason == null ? "ADMIN_OVERRIDE" : reason);
            auditService.record("REFUND_FLOW_TERMINATE", refundNo, operator, "reason=" + reason);
        }
    }

    public Map<String, Object> status(String refundNo) {
        OrdRefund refund = requireRefund(refundNo);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("refundNo", refundNo);
        result.put("refundStatus", refund.getStatus());
        result.put("processInstanceId", refund.getProcessInstanceId());
        if (refund.getProcessInstanceId() == null || refund.getProcessInstanceId().isBlank()) {
            result.put("flowStatus", "NONE");
            result.put("activeTasks", List.of());
            result.put("historyTasks", List.of());
            return result;
        }
        String pid = refund.getProcessInstanceId();
        ProcessInstance pi = runtimeService.createProcessInstanceQuery().processInstanceId(pid).singleResult();
        long approvedEnd = historyService.createHistoricActivityInstanceQuery()
                .processInstanceId(pid).activityId("approved_end").count();
        result.put("flowStatus", pi != null ? "RUNNING" : (approvedEnd > 0 ? "APPROVED" : "REJECTED"));
        List<Map<String, Object>> active = new ArrayList<>();
        for (Task t : taskService.createTaskQuery().processInstanceId(pid).active().list()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("taskId", t.getId());
            row.put("taskName", t.getName());
            row.put("assignee", t.getAssignee());
            row.put("createTime", t.getCreateTime());
            active.add(row);
        }
        result.put("activeTasks", active);
        List<Map<String, Object>> history = new ArrayList<>();
        for (HistoricTaskInstance t : historyService.createHistoricTaskInstanceQuery()
                .processInstanceId(pid).orderByHistoricTaskInstanceStartTime().asc().list()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("taskName", t.getName());
            row.put("assignee", t.getAssignee());
            row.put("startTime", t.getStartTime());
            row.put("endTime", t.getEndTime());
            history.add(row);
        }
        result.put("historyTasks", history);
        return result;
    }

    public Map<String, Object> definition() {
        deployIfMissing();
        var def = repositoryService.createProcessDefinitionQuery()
                .processDefinitionKey(PROCESS_KEY).latestVersion().singleResult();
        Map<String, Object> map = new LinkedHashMap<>();
        if (def == null) {
            map.put("deployed", false);
            return map;
        }
        map.put("deployed", true);
        map.put("id", def.getId());
        map.put("key", def.getKey());
        map.put("name", def.getName());
        map.put("version", def.getVersion());
        return map;
    }


    private void deployIfMissing() {
        if (repositoryService.createProcessDefinitionQuery().processDefinitionKey(PROCESS_KEY).count() == 0) {
            repositoryService.createDeployment().addClasspathResource("processes/refund-approval.bpmn20.xml").name("退款审批流").deploy();
        }
    }
    private OrdRefund requireRefund(String refundNo) {
        OrdRefund refund = refundMapper.selectOne(new LambdaQueryWrapper<OrdRefund>()
                .eq(OrdRefund::getRefundNo, refundNo).last("LIMIT 1"));
        if (refund == null) throw new JeecgBootException("退款单不存在", 404);
        return refund;
    }
}