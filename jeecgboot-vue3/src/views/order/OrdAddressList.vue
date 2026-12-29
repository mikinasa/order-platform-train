<template>
  <div class="p-4">
    <BasicTable @register="registerTable">
      <template #tableTitle>
        <a-button type="primary" preIcon="ant-design:plus-outlined" v-auth="'order:address:add'" @click="handleAdd">新增地址</a-button>
      </template>
      <template #isDefault="{ text }">
        <a-tag :color="text === 1 ? 'green' : 'default'">{{ text === 1 ? '默认' : '备用' }}</a-tag>
      </template>
      <template #action="{ record }">
        <TableAction :actions="getActions(record)" />
      </template>
    </BasicTable>
    <a-modal v-model:open="visible" :title="editing ? '编辑地址' : '新增地址'" destroyOnClose @ok="handleSubmit" :confirmLoading="submitting">
      <a-form :model="form" layout="vertical">
        <a-form-item label="收货人"><a-input v-model:value="form.receiver" /></a-form-item>
        <a-form-item label="手机号"><a-input v-model:value="form.phone" /></a-form-item>
        <a-form-item label="省/市/区">
          <a-space>
            <a-input v-model:value="form.province" placeholder="省" />
            <a-input v-model:value="form.city" placeholder="市" />
            <a-input v-model:value="form.district" placeholder="区" />
          </a-space>
        </a-form-item>
        <a-form-item label="详细地址"><a-input v-model:value="form.detail" /></a-form-item>
        <a-form-item label="默认地址"><a-switch v-model:checked="form.isDefault" /></a-form-item>
      </a-form>
    </a-modal>
  </div>
</template>
<script lang="ts" name="order-OrdAddressList" setup>
  import { reactive, ref } from 'vue';
  import { BasicTable, TableAction, type BasicColumn } from '/@/components/Table';
  import { useListPage } from '/@/hooks/system/useListPage';
  import { useMessage } from '/@/hooks/web/useMessage';
  import { addAddress, deleteAddress, editAddress, getAddressList } from './order.api';

  const { createMessage, createConfirm } = useMessage();
  const columns: BasicColumn[] = [
    { title: '收货人', dataIndex: 'receiver', width: 120 },
    { title: '手机号', dataIndex: 'phone', width: 140 },
    { title: '省', dataIndex: 'province', width: 100 },
    { title: '市', dataIndex: 'city', width: 100 },
    { title: '区', dataIndex: 'district', width: 100 },
    { title: '详细地址', dataIndex: 'detail', align: 'left' },
    { title: '默认', dataIndex: 'isDefault', width: 90, slots: { customRender: 'isDefault' } },
    { title: '创建时间', dataIndex: 'createTime', width: 170 },
  ];
  const { tableContext } = useListPage({ tableProps: { title: '收货地址（下单时固化为订单快照）', api: getAddressList, columns } });
  const [registerTable, { reload }] = tableContext;
  const visible = ref(false);
  const submitting = ref(false);
  const editing = ref(false);
  const form = reactive<any>({ id: undefined, receiver: '', phone: '', province: '', city: '', district: '', detail: '', isDefault: false });

  function handleAdd() { editing.value = false; Object.assign(form, { id: undefined, receiver: '', phone: '', province: '', city: '', district: '', detail: '', isDefault: false }); visible.value = true; }
  function handleEdit(record: any) { editing.value = true; Object.assign(form, record, { isDefault: record.isDefault === 1 }); visible.value = true; }
  async function handleSubmit() {
    submitting.value = true;
    try {
      const payload = { ...form, isDefault: form.isDefault ? 1 : 0 };
      editing.value ? await editAddress(payload) : await addAddress(payload);
      createMessage.success('保存成功'); visible.value = false; reload();
    } finally { submitting.value = false; }
  }
  function getActions(record: any) {
    return [
      { label: '编辑', auth: 'order:address:edit', onClick: () => handleEdit(record) },
      { label: '删除', color: 'error', auth: 'order:address:delete', onClick: () => createConfirm({ content: '确认删除该地址？', onOk: async () => { await deleteAddress(record.id); reload(); } }) },
    ];
  }
</script>
