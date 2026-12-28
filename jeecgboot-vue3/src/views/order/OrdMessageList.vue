<template>
  <div class="p-4">
    <BasicTable @register="registerTable">
      <template #tableTitle>
        <a-alert type="info" show-icon class="mb-2" message="本地消息表：PENDING 待发/待确认，SENT 已 confirm，CONSUMED 已消费；支持按 messageId 单条重投。" />
      </template>
      <template #status="{ text }">
        <a-tag :color="text === 'CONSUMED' ? 'green' : text === 'SENT' ? 'blue' : 'orange'">{{ text }}</a-tag>
      </template>
      <template #action="{ record }">
        <TableAction :actions="getActions(record)" />
      </template>
    </BasicTable>
  </div>
</template>

<script lang="ts" name="order-OrdMessageList" setup>
  import { BasicTable, TableAction, type BasicColumn, type FormSchema } from '/@/components/Table';
  import { useListPage } from '/@/hooks/system/useListPage';
  import { useMessage } from '/@/hooks/web/useMessage';
  import { getMessageList, retryMessage } from './order.api';

  const { createMessage } = useMessage();

  const columns: BasicColumn[] = [
    { title: 'MessageId', dataIndex: 'messageId', width: 240, align: 'left' },
    { title: '队列', dataIndex: 'topic', width: 180 },
    { title: '状态', dataIndex: 'status', width: 120, slots: { customRender: 'status' } },
    { title: '重投次数', dataIndex: 'retryCount', width: 100 },
    { title: '创建时间', dataIndex: 'createTime', width: 170 },
  ];

  const searchFormSchema: FormSchema[] = [
    { field: 'status', label: '状态', component: 'Select', componentProps: { options: ['PENDING', 'SENT', 'CONSUMED'].map((value) => ({ label: value, value })) }, colProps: { span: 6 } },
    { field: 'messageId', label: 'MessageId', component: 'Input', colProps: { span: 6 } },
  ];

  const { tableContext } = useListPage({
    tableProps: {
      title: '消息运维台',
      api: getMessageList,
      columns,
      formConfig: { schemas: searchFormSchema },
      actionColumn: { width: 120, title: '操作' },
    },
  });
  const [registerTable, { reload }] = tableContext;

  function getActions(record) {
    return [
      { label: '重投', icon: 'ant-design:reload-outlined', auth: 'order:message:retry', onClick: async () => {
        await retryMessage(record.messageId);
        createMessage.success('消息已重投');
        reload();
      } },
    ];
  }
</script>