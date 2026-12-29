<template>
  <div class="p-4">
    <BasicTable @register="registerTable">
      <template #tableTitle>
        <a-button type="primary" preIcon="ant-design:rollback-outlined" v-auth="'order:refund:apply'" @click="visible = true">申请退款</a-button>
      </template>
      <template #status="{ text }">
        <a-tag :color="text === 'APPROVED' ? 'green' : text === 'REJECTED' ? 'red' : 'orange'">{{ statusText(text) }}</a-tag>
      </template>
      <template #action="{ record }">
        <TableAction :actions="getActions(record)" />
      </template>
    </BasicTable>
    <a-modal v-model:open="visible" title="申请退款" destroyOnClose @ok="handleApply" :confirmLoading="submitting">
      <a-form layout="vertical">
        <a-form-item label="订单号"><a-input v-model:value="form.orderNo" placeholder="如 ORD..." /></a-form-item>
        <a-form-item label="退款商品ID（留空表示整单退款）"><a-input v-model:value="form.productId" /></a-form-item>
        <a-form-item label="退款数量（部分退款时填写）"><a-input-number v-model:value="form.quantity" :min="1" :precision="0" /></a-form-item>
        <a-form-item label="退款原因"><a-input v-model:value="form.reason" /></a-form-item>
      </a-form>
    </a-modal>
  </div>
</template>
<script lang="ts" name="order-OrdRefundList" setup>
  import { reactive, ref } from 'vue';
  import { BasicTable, TableAction, type BasicColumn, type FormSchema } from '/@/components/Table';
  import { useListPage } from '/@/hooks/system/useListPage';
  import { useMessage } from '/@/hooks/web/useMessage';
  import { applyRefund, auditRefund, getRefundList } from './order.api';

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
    tableProps: { title: '售后退款（审核通过回滚库存与优惠券，驳回恢复订单原状态）', api: getRefundList, columns, formConfig: { schemas: searchFormSchema } },
  });
  const [registerTable, { reload }] = tableContext;
  const visible = ref(false);
  const submitting = ref(false);
  const form = reactive<any>({ orderNo: '', productId: '', quantity: undefined, reason: '' });
  const statusText = (s: string) => ({ APPLYING: '待审核', APPROVED: '已退款', REJECTED: '已驳回' }[s] || s);
  async function handleApply() {
    submitting.value = true;
    try { await applyRefund({ ...form, productId: form.productId || undefined }); createMessage.success('退款申请已提交'); visible.value = false; reload(); }
    finally { submitting.value = false; }
  }
  function getActions(record: any) {
    if (record.status !== 'APPLYING') return [];
    return [
      { label: '审核通过', color: 'success', auth: 'order:refund:audit', onClick: async () => { await auditRefund({ refundNo: record.refundNo, approve: true, reason: '审核通过' }); reload(); } },
      { label: '驳回', color: 'error', auth: 'order:refund:audit', onClick: async () => { await auditRefund({ refundNo: record.refundNo, approve: false, reason: '不符合退款条件' }); reload(); } },
    ];
  }
</script>
