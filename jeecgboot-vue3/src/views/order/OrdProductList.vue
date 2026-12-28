<template>
  <div class="p-4">
    <a-alert v-if="cacheStats" type="info" show-icon class="mb-3"
      :message="`Redis 商品详情缓存：命中 ${cacheStats.hitCount} 次 / 未命中 ${cacheStats.missCount} 次 / 命中率 ${cacheStats.hitRate}%`" />
    <BasicTable @register="registerTable">
      <template #tableTitle>
        <a-button type="primary" preIcon="ant-design:plus-outlined" v-auth="'order:product:add'" @click="handleAdd">
          新增商品
        </a-button>
        <a-button class="ml-2" preIcon="ant-design:reload-outlined" v-auth="'order:product:cacheStats'" @click="loadCacheStats">
          刷新缓存统计
        </a-button>
      </template>
      <template #image="{ text }">
        <img v-if="text" :src="text" alt="商品图片" style="width:48px;height:48px;object-fit:cover;border-radius:4px" />
        <span v-else>-</span>
      </template>
      <template #price="{ text }">
        <span>¥{{ Number(text || 0).toFixed(2) }}</span>
      </template>
      <template #status="{ text }">
        <a-tag :color="text === 1 ? 'green' : 'red'">{{ text === 1 ? '上架' : '下架' }}</a-tag>
      </template>
      <template #action="{ record }">
        <TableAction :actions="getActions(record)" />
      </template>
    </BasicTable>

    <a-modal
      v-model:open="modalVisible"
      :title="modalTitle"
      :confirmLoading="submitting"
      destroyOnClose
      @ok="handleSubmit"
      @cancel="modalVisible = false"
    >
      <a-form ref="formRef" :model="formState" :rules="rules" layout="vertical">
        <a-form-item label="SKU编码" name="skuCode">
          <a-input v-model:value="formState.skuCode" placeholder="如 SKU-10005" />
        </a-form-item>
        <a-form-item label="商品名称" name="name">
          <a-input v-model:value="formState.name" placeholder="请输入商品名称" />
        </a-form-item>
        <a-form-item label="类目" name="category">
          <a-input v-model:value="formState.category" placeholder="如 数码 / 日用 / 营销" />
        </a-form-item>
        <a-form-item label="单价" name="price">
          <a-input-number v-model:value="formState.price" :min="0" :precision="2" style="width: 100%" />
        </a-form-item>
        <a-form-item label="可售库存" name="stock">
          <a-input-number v-model:value="formState.stock" :min="0" :precision="0" style="width: 100%" />
        </a-form-item>
        <a-form-item label="低库存预警阈值" name="warningStock">
          <a-input-number v-model:value="formState.warningStock" :min="0" :precision="0" style="width: 100%" />
        </a-form-item>
        <a-form-item label="状态" name="status">
          <a-select v-model:value="formState.status">
            <a-select-option :value="1">上架</a-select-option>
            <a-select-option :value="0">下架</a-select-option>
          </a-select>
        </a-form-item>
      </a-form>
    </a-modal>
    <input ref="fileInput" type="file" accept="image/*" style="display:none" @change="onImageSelected" />
  </div>
</template>

<script lang="ts" name="order-OrdProductList" setup>
  import { onMounted, reactive, ref } from 'vue';
  import { BasicTable, TableAction, type BasicColumn, type FormSchema } from '/@/components/Table';
  import { useListPage } from '/@/hooks/system/useListPage';
  import { useMessage } from '/@/hooks/web/useMessage';
  import {
    addProduct,
    deleteProduct,
    editProduct,
    getProductCacheStats,
    getProductList,
    uploadProductImage,
    type OrdProduct,
  } from './order.api';

  const { createMessage, createConfirm } = useMessage();

  const columns: BasicColumn[] = [
    { title: '图片', dataIndex: 'imageUrl', width: 80, slots: { customRender: 'image' } },
    { title: 'SKU编码', dataIndex: 'skuCode', width: 140 },
    { title: '商品名称', dataIndex: 'name', width: 180, align: 'left' },
    { title: '类目', dataIndex: 'category', width: 100 },
    { title: '单价', dataIndex: 'price', width: 110, slots: { customRender: 'price' } },
    { title: '可售库存', dataIndex: 'stock', width: 100 },
    { title: '预警阈值', dataIndex: 'warningStock', width: 100 },
    { title: '状态', dataIndex: 'status', width: 90, slots: { customRender: 'status' } },
    { title: '创建时间', dataIndex: 'createTime', width: 170 },
  ];

  const searchFormSchema: FormSchema[] = [
    { field: 'name', label: '商品名称', component: 'Input', colProps: { span: 6 } },
    {
      field: 'status',
      label: '状态',
      component: 'Select',
      componentProps: {
        options: [
          { label: '上架', value: 1 },
          { label: '下架', value: 0 },
        ],
      },
      colProps: { span: 6 },
    },
  ];

  const { tableContext } = useListPage({
    tableProps: {
      title: '商品列表',
      api: getProductList,
      columns,
      formConfig: { schemas: searchFormSchema },
      actionColumn: { width: 240, title: '操作' },
    },
  });
  const [registerTable, { reload }] = tableContext;

  const cacheStats = ref<{ hitCount: number; missCount: number; hitRate: number } | null>(null);
  async function loadCacheStats() {
    try { cacheStats.value = await getProductCacheStats(); } catch { cacheStats.value = null; }
  }
  onMounted(loadCacheStats);

  const modalVisible = ref(false);
  const modalTitle = ref('新增商品');
  const submitting = ref(false);
  const formRef = ref();
  const currentId = ref<string | undefined>(undefined);
  const currentVersion = ref<number | undefined>(undefined);

  const formState = reactive<OrdProduct>({
    skuCode: '',
    name: '',
    category: '',
    price: 0,
    stock: 0,
    warningStock: 10,
    status: 1,
  });

  const rules = {
    skuCode: [{ required: true, message: '请输入SKU编码', trigger: 'blur' }],
    name: [{ required: true, message: '请输入商品名称', trigger: 'blur' }],
    price: [{ required: true, message: '请输入单价', trigger: 'blur' }],
    stock: [{ required: true, message: '请输入可售库存', trigger: 'blur' }],
  };

  function resetForm() {
    Object.assign(formState, { skuCode: '', name: '', category: '', price: 0, stock: 0, warningStock: 10, status: 1 });
    currentId.value = undefined;
    currentVersion.value = undefined;
  }

  function handleAdd() {
    resetForm();
    modalTitle.value = '新增商品';
    modalVisible.value = true;
  }

  function handleEdit(record: OrdProduct) {
    Object.assign(formState, {
      skuCode: record.skuCode,
      name: record.name,
      category: record.category,
      price: record.price,
      stock: record.stock,
      warningStock: record.warningStock,
      status: record.status,
    });
    currentId.value = record.id;
    currentVersion.value = record.version;
    modalTitle.value = '编辑商品';
    modalVisible.value = true;
  }

  const fileInput = ref<HTMLInputElement | null>(null);
  const uploadTargetId = ref<string>('');
  const uploading = ref(false);

  function handleUploadImage(record: OrdProduct) {
    uploadTargetId.value = record.id!;
    fileInput.value?.click();
  }

  async function onImageSelected(e: Event) {
    const input = e.target as HTMLInputElement;
    const file = input.files?.[0];
    if (!file || !uploadTargetId.value) return;
    try {
      uploading.value = true;
      const url = await uploadProductImage(uploadTargetId.value, file);
      createMessage.success('图片已上传至 MinIO');
      reload();
      return url;
    } finally {
      uploading.value = false;
      input.value = '';
    }
  }

  function getActions(record: OrdProduct) {
    return [
      {
        label: uploading.value ? '上传中' : '上传图片',
        icon: 'ant-design:picture-outlined',
        auth: 'order:product:uploadImage',
        onClick: () => handleUploadImage(record),
      },
      {
        label: '编辑',
        icon: 'ant-design:edit-outlined',
        auth: 'order:product:edit',
        onClick: () => handleEdit(record),
      },
      {
        label: '删除',
        icon: 'ant-design:delete-outlined',
        color: 'error',
        auth: 'order:product:delete',
        onClick: () => handleDelete(record),
      },
    ];
  }

  function handleDelete(record: OrdProduct) {
    createConfirm({
      iconType: 'warning',
      title: '确认删除',
      content: `确定删除商品「${record.name}」吗？`,
      onOk: async () => {
        await deleteProduct(record.id!);
        createMessage.success('删除成功');
        reload();
      },
    });
  }

  async function handleSubmit() {
    try {
      await formRef.value?.validate();
      submitting.value = true;
      const payload: OrdProduct = { ...formState };
      if (currentId.value) {
        payload.id = currentId.value;
        payload.version = currentVersion.value;
        await editProduct(payload);
        createMessage.success('修改成功');
      } else {
        await addProduct(payload);
        createMessage.success('添加成功');
      }
      modalVisible.value = false;
      reload();
    } finally {
      submitting.value = false;
    }
  }
</script>
