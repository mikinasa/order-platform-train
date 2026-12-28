<template>
  <div class="p-4">
    <BasicTable @register="registerTable">
      <template #changeAmount="{ text }">
        <span :class="text >= 0 ? 'text-green-600' : 'text-red-500'">{{ text > 0 ? '+' : '' }}{{ text }}</span>
      </template>
    </BasicTable>
  </div>
</template>

<script lang="ts" name="order-OrdStockLogList" setup>
  import { BasicTable, type BasicColumn, type FormSchema } from '/@/components/Table';
  import { useListPage } from '/@/hooks/system/useListPage';
  import { getStockLogList } from './order.api';

  const columns: BasicColumn[] = [
    { title: '商品ID', dataIndex: 'productId', width: 120 },
    { title: '变动数量', dataIndex: 'changeAmount', width: 110, slots: { customRender: 'changeAmount' } },
    { title: '变动前库存', dataIndex: 'beforeStock', width: 120 },
    { title: '变动后库存', dataIndex: 'afterStock', width: 120 },
    { title: '业务类型', dataIndex: 'bizType', width: 160 },
    { title: '业务单号', dataIndex: 'bizNo', width: 210, align: 'left' },
    { title: '创建时间', dataIndex: 'createTime', width: 170 },
  ];

  const searchFormSchema: FormSchema[] = [
    { field: 'productId', label: '商品ID', component: 'Input', colProps: { span: 6 } },
    { field: 'bizType', label: '业务类型', component: 'Input', colProps: { span: 6 } },
    { field: 'bizNo', label: '业务单号', component: 'Input', colProps: { span: 6 } },
  ];

  const { tableContext } = useListPage({
    tableProps: {
      title: '库存流水（扣减 / 回滚 / 超时关单）',
      api: getStockLogList,
      columns,
      formConfig: { schemas: searchFormSchema },
    },
  });
  const [registerTable] = tableContext;
</script>