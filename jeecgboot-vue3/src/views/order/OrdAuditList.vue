<template>
  <div class="p-4">
    <BasicTable @register="registerTable">
      <template #traceId="{ text }">
        <span class="text-xs text-gray-500">{{ text || '-' }}</span>
      </template>
    </BasicTable>
  </div>
</template>
<script lang="ts" name="order-OrdAuditList" setup>
  import { BasicTable, type BasicColumn, type FormSchema } from '/@/components/Table';
  import { useListPage } from '/@/hooks/system/useListPage';
  import { getAuditList } from './order.api';

  const columns: BasicColumn[] = [
    { title: '业务动作', dataIndex: 'bizType', width: 180 },
    { title: '业务单号', dataIndex: 'bizNo', width: 210 },
    { title: '操作人', dataIndex: 'operator', width: 100 },
    { title: '脱敏详情', dataIndex: 'detail', align: 'left' },
    { title: 'TraceId', dataIndex: 'traceId', width: 180, slots: { customRender: 'traceId' } },
    { title: '时间', dataIndex: 'createTime', width: 170 },
  ];
  const searchFormSchema: FormSchema[] = [
    { field: 'bizType', label: '业务动作', component: 'Input', colProps: { span: 6 } },
    { field: 'bizNo', label: '业务单号', component: 'Input', colProps: { span: 6 } },
    { field: 'operator', label: '操作人', component: 'Input', colProps: { span: 6 } },
  ];
  const { tableContext } = useListPage({
    tableProps: { title: '业务审计日志（手机号/地址写前脱敏，含限流拒绝记录）', api: getAuditList, columns, formConfig: { schemas: searchFormSchema } },
  });
  const [registerTable] = tableContext;
</script>
