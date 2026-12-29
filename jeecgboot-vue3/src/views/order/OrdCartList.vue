<template>
  <div class="p-4">
    <BasicTable @register="registerTable">
      <template #tableTitle>
        <a-button type="primary" preIcon="ant-design:plus-outlined" v-auth="'order:cart:add'" @click="visible = true">加入购物车</a-button>
        <a-button class="ml-2" danger preIcon="ant-design:delete-outlined" v-auth="'order:cart:delete'" @click="handleClear">清空购物车</a-button>
      </template>
      <template #selected="{ text }">
        <a-tag :color="text === 1 ? 'green' : 'default'">{{ text === 1 ? '已勾选' : '未勾选' }}</a-tag>
      </template>
      <template #action="{ record }">
        <TableAction :actions="getActions(record)" />
      </template>
    </BasicTable>
    <a-modal v-model:open="visible" title="加入购物车" destroyOnClose @ok="handleAdd" :confirmLoading="submitting">
      <a-form layout="vertical">
        <a-form-item label="商品">
          <a-select v-model:value="productId" :options="productOptions" placeholder="请选择商品" />
        </a-form-item>
        <a-form-item label="数量"><a-input-number v-model:value="quantity" :min="1" :precision="0" style="width:100%" /></a-form-item>
      </a-form>
    </a-modal>
  </div>
</template>
<script lang="ts" name="order-OrdCartList" setup>
  import { computed, onMounted, ref } from 'vue';
  import { BasicTable, TableAction, type BasicColumn } from '/@/components/Table';
  import { useListPage } from '/@/hooks/system/useListPage';
  import { useMessage } from '/@/hooks/web/useMessage';
  import { addCart, clearCart, deleteCart, editCart, getCartList, getProductList, type OrdProduct } from './order.api';

  const { createMessage, createConfirm } = useMessage();
  const columns: BasicColumn[] = [
    { title: '商品ID', dataIndex: 'productId', width: 140 },
    { title: '数量', dataIndex: 'quantity', width: 100 },
    { title: '勾选结算', dataIndex: 'selected', width: 110, slots: { customRender: 'selected' } },
    { title: '创建时间', dataIndex: 'createTime', width: 170 },
  ];
  const { tableContext } = useListPage({ tableProps: { title: '购物车（同商品自动累加，可在订单页批量结算）', api: getCartList, columns } });
  const [registerTable, { reload }] = tableContext;
  const visible = ref(false);
  const submitting = ref(false);
  const productId = ref<string>();
  const quantity = ref(1);
  const products = ref<OrdProduct[]>([]);
  const productOptions = computed(() => products.value.map((p) => ({ label: `${p.name} (¥${p.price}, 库存${p.stock})`, value: p.id })));
  onMounted(async () => { products.value = (await getProductList({ pageNo: 1, pageSize: 100 })).records || []; });
  async function handleAdd() {
    if (!productId.value) { createMessage.warning('请选择商品'); return; }
    submitting.value = true;
    try { await addCart(productId.value, quantity.value); createMessage.success('已加入购物车'); visible.value = false; reload(); }
    finally { submitting.value = false; }
  }
  function handleClear() { createConfirm({ content: '确认清空购物车？', onOk: async () => { await clearCart(); reload(); } }); }
  function getActions(record: any) {
    return [
      { label: '数量+1', auth: 'order:cart:edit', onClick: async () => { await editCart({ id: record.id, quantity: record.quantity + 1 }); reload(); } },
      { label: record.selected === 1 ? '取消勾选' : '勾选', auth: 'order:cart:edit', onClick: async () => { await editCart({ id: record.id, selected: record.selected === 1 ? 0 : 1 }); reload(); } },
      { label: '移除', color: 'error', auth: 'order:cart:delete', onClick: () => createConfirm({ content: '确认移除？', onOk: async () => { await deleteCart(record.id); reload(); } }) },
    ];
  }
</script>
