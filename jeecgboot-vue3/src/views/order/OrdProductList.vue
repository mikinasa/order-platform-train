<template>
  <div class="p-4">
    <BasicTable @register="registerTable">
      <template #tableTitle>
        <a-button type="primary" preIcon="ant-design:plus-outlined" v-auth="'order:product:add'" @click="handleAdd">
          新增商品
        </a-button>
      </template>
      <template #image="{ text }">
        <img v-if="text" :src="text" alt="商品图片" style="width:48px;height:48px;object-fit:cover;border-radius:4px" />
        <span v-else>-</span>
      </template>
      <template #category="{ text }">
        <a-tag color="blue">{{ text || '-' }}</a-tag>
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
        <a-form-item label="商品品类" name="category">
          <a-select v-model:value="formState.category" :options="categoryOptions" placeholder="请选择商品品类" allowClear showSearch />
        </a-form-item>
        <a-form-item label="商品图片" name="imageUrl">
          <div class="flex items-center gap-3">
            <img v-if="imagePreview" :src="imagePreview" alt="商品图片预览" style="width:64px;height:64px;object-fit:cover;border-radius:6px;border:1px solid #d9d9d9" />
            <div v-else class="image-placeholder">未上传图片</div>
            <a-button v-auth="'order:product:uploadImage'" :loading="uploading" preIcon="ant-design:upload-outlined" @click="pickImage">
              {{ imagePreview ? '更换图片' : '上传图片' }}
            </a-button>
            <a-button v-if="imagePreview" type="link" danger @click="clearImage">移除</a-button>
          </div>
          <div class="text-gray-400 text-xs mt-1">仅支持图片格式、单张不超过 5MB；保存商品时同步上传至 MinIO</div>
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
  import { computed, onMounted, reactive, ref } from 'vue';
  import { initDictOptions } from '/@/utils/dict';
  import { BasicTable, TableAction, type BasicColumn, type FormSchema } from '/@/components/Table';
  import { useListPage } from '/@/hooks/system/useListPage';
  import { useMessage } from '/@/hooks/web/useMessage';
  import {
    addProduct,
    deleteProduct,
    editProduct,
    getProductList,
    uploadProductImage,
    type OrdProduct,
  } from './order.api';

  const { createMessage, createConfirm } = useMessage();

  const categoryOptions = ref<{ label: string; value: string }[]>([]);
  onMounted(async () => {
    try {
      const items = await initDictOptions('product_category');
      categoryOptions.value = (items || []).map((item: any) => ({
        label: item.text || item.label || item.value,
        value: item.value,
      }));
    } catch (e) {
      console.error('加载商品品类字典失败', e);
    }
  });

  const columns: BasicColumn[] = [
    { title: '图片', dataIndex: 'imageUrl', width: 80, slots: { customRender: 'image' } },
    { title: 'SKU编码', dataIndex: 'skuCode', width: 140 },
    { title: '商品名称', dataIndex: 'name', width: 180, align: 'left' },
    { title: '商品品类', dataIndex: 'category', width: 110, slots: { customRender: 'category' } },
    { title: '单价', dataIndex: 'price', width: 110, slots: { customRender: 'price' } },
    { title: '可售库存', dataIndex: 'stock', width: 100 },
    { title: '预警阈值', dataIndex: 'warningStock', width: 100 },
    { title: '状态', dataIndex: 'status', width: 90, slots: { customRender: 'status' } },
    { title: '创建时间', dataIndex: 'createTime', width: 170 },
  ];

  const searchFormSchema: FormSchema[] = [
    { field: 'name', label: '商品名称', component: 'Input', colProps: { span: 6 } },
    { field: 'category', label: '商品品类', component: 'Select', componentProps: () => ({ options: categoryOptions.value, placeholder: '请选择商品品类' }), colProps: { span: 6 } },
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
      actionColumn: { width: 160, title: '操作' },
    },
  });
  const [registerTable, { reload }] = tableContext;

  const modalVisible = ref(false);
  const modalTitle = ref('新增商品');
  const submitting = ref(false);
  const uploading = ref(false);
  const formRef = ref();
  const fileInput = ref<HTMLInputElement | null>(null);
  const selectedFile = ref<File | null>(null);
  const previewUrl = ref('');
  const currentId = ref<string | undefined>(undefined);
  const currentVersion = ref<number | undefined>(undefined);

  const formState = reactive<OrdProduct>({
    skuCode: '',
    name: '',
    category: undefined,
    imageUrl: '',
    price: 0,
    stock: 0,
    warningStock: 10,
    status: 1,
  });

  const rules = {
    skuCode: [{ required: true, message: '请输入SKU编码', trigger: 'blur' }],
    name: [{ required: true, message: '请输入商品名称', trigger: 'blur' }],
    category: [{ required: true, message: '请选择商品品类', trigger: 'change' }],
    price: [{ required: true, message: '请输入单价', trigger: 'blur' }],
    stock: [{ required: true, message: '请输入可售库存', trigger: 'blur' }],
  };

  const imagePreview = computed(() => previewUrl.value || formState.imageUrl || '');

  function releasePreview() {
    if (previewUrl.value.startsWith('blob:')) URL.revokeObjectURL(previewUrl.value);
    previewUrl.value = '';
  }

  function resetForm() {
    releasePreview();
    selectedFile.value = null;
    Object.assign(formState, { skuCode: '', name: '', category: undefined, imageUrl: '', price: 0, stock: 0, warningStock: 10, status: 1 });
    currentId.value = undefined;
    currentVersion.value = undefined;
  }

  function handleAdd() {
    resetForm();
    modalTitle.value = '新增商品';
    modalVisible.value = true;
  }

  function handleEdit(record: OrdProduct) {
    releasePreview();
    selectedFile.value = null;
    Object.assign(formState, {
      skuCode: record.skuCode,
      name: record.name,
      category: record.category,
      imageUrl: record.imageUrl || '',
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

  function pickImage() {
    fileInput.value?.click();
  }

  function clearImage() {
    releasePreview();
    selectedFile.value = null;
    formState.imageUrl = '';
  }

  function onImageSelected(e: Event) {
    const input = e.target as HTMLInputElement;
    const file = input.files?.[0];
    input.value = '';
    if (!file) return;
    if (!file.type.startsWith('image/') || file.size > 5 * 1024 * 1024) {
      createMessage.error('仅支持图片格式且单张不超过 5MB');
      return;
    }
    releasePreview();
    selectedFile.value = file;
    previewUrl.value = URL.createObjectURL(file);
  }

  function getActions(record: OrdProduct) {
    return [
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
      const payload: OrdProduct = { ...formState, imageUrl: formState.imageUrl || '' };
      let targetId = currentId.value;
      if (targetId) {
        payload.id = targetId;
        payload.version = currentVersion.value;
        await editProduct(payload);
        createMessage.success('修改成功');
      } else {
        const created = await addProduct(payload);
        targetId = created?.id;
        createMessage.success('添加成功');
      }
      if (selectedFile.value && targetId) {
        await uploadProductImage(targetId, selectedFile.value);
        createMessage.success('图片已上传至 MinIO');
      }
      modalVisible.value = false;
      reload();
    } finally {
      submitting.value = false;
    }
  }
</script>

<style scoped>
.image-placeholder {
  width: 64px;
  height: 64px;
  border: 1px dashed #d9d9d9;
  border-radius: 6px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #999;
  font-size: 12px;
  background: #fafafa;
}
</style>
