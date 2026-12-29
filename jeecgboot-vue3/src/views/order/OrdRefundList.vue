<template>
  <div class="p-4">
    <BasicTable @register="registerTable">
      <template #tableTitle>
        <a-button type="primary" preIcon="ant-design:rollback-outlined" v-auth="'order:refund:apply'" @click="visible = true">申请退款</a-button>
        <a-button class="ml-2" preIcon="ant-design:audit-outlined" v-auth="'order:refund:task:list'" @click="openTasks">待办审批</a-button>
      </template>
      <template #status="{ text }">
        <a-tag :color="text === 'APPROVED' ? 'green' : text === 'REJECTED' ? 'red' : 'orange'">{{ statusText(text) }}</a-tag>
      </template>
      <template #action="{ record }">
        <TableAction :actions="getActions(record)" />
      </template>
    </BasicTable>

    <a-modal v-model:open="visible" title="申请退款（自动启动 Flowable 审批流）" destroyOnClose @ok="handleApply" :confirmLoading="submitting">
      <a-form layout="vertical">
        <a-form-item label="订单号"><a-input v-model:value="form.orderNo" placeholder="如 ORD..." /></a-form-item>
        <a-form-item label="退款商品ID（留空表示整单退款）"><a-input v-model:value="form.productId" /></a-form-item>
        <a-form-item label="退款数量（部分退款时填写）"><a-input-number v-model:value="form.quantity" :min="1" :precision="0" /></a-form-item>
        <a-form-item label="退款原因"><a-input v-model:value="form.reason" /></a-form-item>
      </a-form>
    </a-modal>

    <a-modal v-model:open="tasksVisible" title="Flowable 待办审批任务" :footer="null" width="900" destroyOnClose>
      <a-alert type="info" show-icon class="mb-3" message="分级审批：金额 ≤ 200 客服初审通过即结束；200 < 金额 ≤ 1000 加主管审批；金额 > 1000 再加财务审批。" />
      <a-table :columns="taskColumns" :data-source="tasks" :pagination="false" size="small" rowKey="taskId">
        <template #bodyCell="{ column, record }">
          <template v-if="column.dataIndex === 'action'">
            <a-space>
              <a-button size="small" type="primary" v-auth="'order:refund:task:complete'" @click="handleTaskApprove(record, true)">通过</a-button>
              <a-button size="small" danger v-auth="'order:refund:task:complete'" @click="handleTaskApprove(record, false)">驳回</a-button>
            </a-space>
          </template>
        </template>
      </a-table>
    </a-modal>

    <a-modal v-model:open="flowVisible" title="退款审批流程轨迹" :footer="null" width="720" destroyOnClose>
      <a-descriptions :column="2" bordered class="mb-3">
        <a-descriptions-item label="退款单号">{{ flowStatus.refundNo }}</a-descriptions-item>
        <a-descriptions-item label="流程状态">{{ flowStatus.flowStatus }}</a-descriptions-item>
        <a-descriptions-item label="退款单状态">{{ flowStatus.refundStatus }}</a-descriptions-item>
        <a-descriptions-item label="流程实例ID">{{ flowStatus.processInstanceId || '-' }}</a-descriptions-item>
      </a-descriptions>
      <a-table :columns="historyColumns" :data-source="flowStatus.historyTasks || []" :pagination="false" size="small" rowKey="taskName" />
    </a-modal>
  </div>
</template>
<script lang="ts" name="order-OrdRefundList" setup>
  import { reactive, ref } from 'vue';
  import { BasicTable, TableAction, type BasicColumn, type FormSchema } from '/@/components/Table';
  import { useListPage } from '/@/hooks/system/useListPage';
  import { useMessage } from '/@/hooks/web/useMessage';
  import {
    applyRefund, auditRefund, completeRefundTask, getRefundList, getRefundProcessStatus, getRefundTasks,
  } from './order.api';

  const { createMessage } = useMessage();
  const columns: BasicColumn[] = [
    { title: '退款单号', dataIndex: 'refundNo', width: 200 },
    { title: '订单号', dataIndex: 'orderNo', width: 200 },
    { title: '商品ID', dataIndex: 'productId', width: 110 },
    { title: '数量', dataIndex: 'quantity', width: 80 },
    { title: '金额', dataIndex: 'amount', width: 110 },
    { title: '状态', dataIndex: 'status', width: 100, slots: { customRender: 'status' } },
    { title: '原因', dataIndex: 'reason', width: 180 },
    { title: '审核人', dataIndex: 'auditBy', width: 100 },
    { title: '审核时间', dataIndex: 'auditTime', width: 170 },
  ];
  const searchFormSchema: FormSchema[] = [
    { field: 'orderNo', label: '订单号', component: 'Input', colProps: { span: 6 } },
    { field: 'status', label: '状态', component: 'Input', colProps: { span: 6 } },
  ];
  const { tableContext } = useListPage({
    tableProps: { title: '售后退款（Flowable 分级审批，审批通过回滚库存与优惠券）', api: getRefundList, columns, formConfig: { schemas: searchFormSchema } },
  });
  const [registerTable, { reload }] = tableContext;
  const visible = ref(false);
  const submitting = ref(false);
  const form = reactive<any>({ orderNo: '', productId: '', quantity: undefined, reason: '' });
  const statusText = (s: string) => ({ APPLYING: '待审核', APPROVED: '已退款', REJECTED: '已驳回' }[s] || s);
  async function handleApply() {
    submitting.value = true;
    try {
      await applyRefund({ ...form, productId: form.productId || undefined });
      createMessage.success('退款申请已提交，已启动 Flowable 审批流');
      visible.value = false;
      reload();
    } finally { submitting.value = false; }
  }
  function getActions(record: any) {
    return [
      { label: '流程轨迹', auth: 'order:refund:list', onClick: () => openFlow(record) },
      ...(record.status === 'APPLYING'
        ? [
            { label: '审核通过', color: 'success', auth: 'order:refund:audit', onClick: async () => { await auditRefund({ refundNo: record.refundNo, approve: true, reason: '管理员直审通过' }); reload(); } },
            { label: '驳回', color: 'error', auth: 'order:refund:audit', onClick: async () => { await auditRefund({ refundNo: record.refundNo, approve: false, reason: '管理员直审驳回' }); reload(); } },
          ]
        : []),
    ];
  }  const tasksVisible = ref(false);
  const tasks = ref<any[]>([]);
  const taskColumns: BasicColumn[] = [
    { title: '节点', dataIndex: 'taskName', width: 120 },
    { title: '审批人', dataIndex: 'assignee', width: 100 },
    { title: '退款单号', dataIndex: 'refundNo', width: 200 },
    { title: '订单号', dataIndex: 'orderNo', width: 180 },
    { title: '金额', dataIndex: 'amount', width: 100 },
    { title: '原因', dataIndex: 'reason', width: 160 },
    { title: '操作', dataIndex: 'action', width: 160 },
  ];
  async function openTasks() {
    tasks.value = (await getRefundTasks()) || [];
    tasksVisible.value = true;
  }
  async function handleTaskApprove(record: any, approve: boolean) {
    const result = await completeRefundTask({ taskId: record.taskId, approve, comment: approve ? '审批通过' : '审批驳回' });
    createMessage.success(`审批结果：${result}`);
    tasks.value = (await getRefundTasks()) || [];
    reload();
  }
  const flowVisible = ref(false);
  const flowStatus = reactive<any>({});
  const historyColumns = [
    { title: '审批节点', dataIndex: 'taskName', width: 140 },
    { title: '审批人', dataIndex: 'assignee', width: 100 },
    { title: '开始时间', dataIndex: 'startTime', width: 180 },
    { title: '结束时间', dataIndex: 'endTime', width: 180 },
  ];
  async function openFlow(record: any) {
    Object.assign(flowStatus, (await getRefundProcessStatus(record.refundNo)) || {});
    flowVisible.value = true;
  }
</script>