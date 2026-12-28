<template>
  <div class="p-4">
    <BasicTable @register="registerTable">
      <template #status="{ text }">
        <a-tag :color="text === 'DIFF' ? 'red' : 'green'">{{ text === 'DIFF' ? '存在差异' : '一致' }}</a-tag>
      </template>
      <template #diffAmount="{ text }">
        <span :class="Number(text || 0) === 0 ? '' : 'text-red-500 font-bold'">¥{{ Number(text || 0).toFixed(2) }}</span>
      </template>
    </BasicTable>
  </div>
</template>

<script lang="ts" name="order-OrdReconcileList" setup>
  import { BasicTable, type BasicColumn, type FormSchema } from '/@/components/Table';
  import { useListPage } from '/@/hooks/system/useListPage';
  import { getReconcileList } from './order.api';

  const columns: BasicColumn[] = [
    { title: '对账日期', dataIndex: 'bizDate', width: 150 },
    { title: '订单数', dataIndex: 'orderCount', width: 100 },
    { title: '订单金额合计', dataIndex: 'orderAmount', width: 140 },
    { title: '库存流水金额合计', dataIndex: 'stockAmount', width: 160 },
    { title: '差额', dataIndex: 'diffAmount', width: 130, slots: { customRender: 'diffAmount' } },
    { title: '对账状态', dataIndex: 'status', width: 120, slots: { customRender: 'status' } },
    { title: '更新时间', dataIndex: 'updateTime', width: 170 },
  ];

  const searchFormSchema: FormSchema[] = [
    { field: 'status', label: '对账状态', component: 'Select', componentProps: { options: [{ label: '一致', value: 'SUCCESS' }, { label: '存在差异', value: 'DIFF' }] }, colProps: { span: 6 } },
  ];

  const { tableContext } = useListPage({
    tableProps: {
      title: '日终对账记录（xxl-job dailyReconcileJob 幂等 upsert）',
      api: getReconcileList,
      columns,
      formConfig: { schemas: searchFormSchema },
    },
  });
  const [registerTable] = tableContext;
</script>