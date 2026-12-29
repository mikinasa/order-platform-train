<template>
  <div class="p-4">
    <BasicTable @register="registerTable">
      <template #tableTitle>
        <a-button type="primary" preIcon="ant-design:plus-outlined" v-auth="'order:order:create'" @click="handleCreate(false)">
          创建订单
        </a-button>
        <a-button class="ml-2" danger preIcon="ant-design:thunderbolt-outlined" v-auth="'order:order:flash'" @click="handleCreate(true)">
          抢购下单
        </a-button>
        <a-button class="ml-2" preIcon="ant-design:shopping-cart-outlined" v-auth="'order:order:createBatch'" @click="handleBatch">
          购物车批量结算
        </a-button>
        <a-button class="ml-2" preIcon="ant-design:reload-outlined" v-auth="'order:order:dlqRetry'" @click="handleRetryDlq">
          死信/待发重投
        </a-button>
        <a-button class="ml-2" preIcon="ant-design:download-outlined" v-auth="'order:order:export'" @click="handleExport">
          导出CSV
        </a-button>
      </template>
      <template #totalAmount="{ text }">
        <span>¥{{ Number(text || 0).toFixed(2) }}</span>
      </template>
      <template #status="{ text }">
        <a-tag :color="statusColor(text)">{{ statusText(text) }}</a-tag>
      </template>
      <template #action="{ record }">
        <TableAction :actions="getActions(record)" />
      </template>
    </BasicTable>

    <a-modal v-model:open="createVisible" :title="modalTitle" :confirmLoading="submitting" destroyOnClose @ok="handleCreateSubmit" @cancel="createVisible = false">
      <a-alert v-if="flashMode" type="warning" show-icon class="mb-3" message="抢购模式：先由 Redis + Lua 原子预扣库存，再由 MySQL 条件更新落库并写库存流水。" />
      <a-form ref="createFormRef" :model="createForm" :rules="createRules" layout="vertical">
        <a-form-item label="选择商品" name="productId">
          <a-select v-model:value="createForm.productId" placeholder="请选择上架商品" :options="productOptions" :loading="loadingProducts" showSearch :filterOption="filterProduct" />
        </a-form-item>
        <a-form-item label="购买数量" name="quantity">
          <a-input-number v-model:value="createForm.quantity" :min="1" :precision="0" style="width: 100%" />
        </a-form-item>
        <a-form-item v-if="selectedProduct" label="预计金额">
          <span class="text-lg font-bold text-red-500">¥{{ (Number(selectedProduct.price || 0) * createForm.quantity).toFixed(2) }}</span>
          <span class="ml-3 text-gray-500">剩余库存：{{ selectedProduct.stock }}</span>
        </a-form-item>
      </a-form>
    </a-modal>

    <a-modal v-model:open="batchVisible" title="购物车批量结算（地址快照 + 优惠券 + 多SKU事务）" :confirmLoading="submitting" destroyOnClose @ok="handleBatchSubmit" @cancel="batchVisible = false" width="720">
      <a-alert type="info" show-icon class="mb-3" message="仅结算购物车中已勾选的商品；下单事务内合并同 SKU、逐 SKU 条件扣库存、核销优惠券并写业务审计。" />
      <a-form layout="vertical">
        <a-form-item label="收货地址">
          <a-select v-model:value="batchForm.addressId" :options="addressOptions" placeholder="请先维护收货地址" />
        </a-form-item>
        <a-form-item label="优惠券（可选）">
          <a-select v-model:value="batchForm.couponId" :options="couponOptions" allowClear placeholder="不使用优惠券" />
        </a-form-item>
        <a-form-item label="已勾选商品">
          <a-table :columns="cartColumns" :data-source="checkedCart" :pagination="false" size="small" rowKey="id" />
        </a-form-item>
        <a-form-item v-if="checkedCart.length" label="金额预览">
          <span>商品金额 ¥{{ goodsAmount.toFixed(2) }}</span>
          <span class="ml-4">预计优惠 -¥{{ discountAmount.toFixed(2) }}</span>
          <span class="ml-4 text-lg font-bold text-red-500">应付 ¥{{ totalAmount.toFixed(2) }}</span>
        </a-form-item>
      </a-form>
    </a-modal>

    <a-modal v-model:open="tracesVisible" title="订单状态流转轨迹" :footer="null" width="760" destroyOnClose>
      <a-table :columns="traceColumns" :data-source="traces" :pagination="false" size="small" rowKey="id" />
    </a-modal>

    <a-modal v-model:open="detailVisible" title="订单详情" :footer="null" destroyOnClose>
      <a-descriptions :column="1" bordered>
        <a-descriptions-item label="订单号">{{ detail.orderNo }}</a-descriptions-item>
        <a-descriptions-item label="用户ID">{{ detail.userId }}</a-descriptions-item>
        <a-descriptions-item label="订单总金额">¥{{ Number(detail.totalAmount || 0).toFixed(2) }}</a-descriptions-item>
        <a-descriptions-item label="订单状态"><a-tag :color="statusColor(detail.status)">{{ statusText(detail.status) }}</a-tag></a-descriptions-item>
        <a-descriptions-item label="支付时间">{{ detail.payTime || '-' }}</a-descriptions-item>
        <a-descriptions-item label="创建时间">{{ detail.createTime || '-' }}</a-descriptions-item>
        <a-descriptions-item label="收货人快照">{{ detail.receiver || '-' }} {{ detail.phone || '' }} {{ detail.address || '' }}</a-descriptions-item>
        <a-descriptions-item label="商品金额 / 优惠金额">¥{{ Number(detail.goodsAmount || 0).toFixed(2) }} / -¥{{ Number(detail.discountAmount || 0).toFixed(2) }}</a-descriptions-item>
        <a-descriptions-item label="优惠券编码">{{ detail.couponCode || '-' }}</a-descriptions-item>
        <a-descriptions-item label="链路追踪">X-Trace-Id 见响应头与后端日志</a-descriptions-item>
      </a-descriptions>
      <a-table class="mt-3" :columns="itemColumns" :data-source="orderItems" :pagination="false" size="small" rowKey="productId" />
    </a-modal>
  </div>
</template>

<script lang="ts" name="order-OrdOrderList" setup>
  import { computed, reactive, ref } from 'vue';
  import { BasicTable, TableAction, type BasicColumn, type FormSchema } from '/@/components/Table';
  import { useListPage } from '/@/hooks/system/useListPage';
  import { useMessage } from '/@/hooks/web/useMessage';
  import {
    cancelOrder, completeOrder, createOrder, createOrderBatch, exportOrdersCsv, flashOrder,
    getAddressList, getCartList, getMyCoupons, getOrderList, getProductList, payOrder,
    queryOrderById, queryOrderItems, queryOrderTraces, retryDlq, shipOrder,
    type OrdOrder, type OrdOrderItem, type OrdOrderStatusLog, type OrdProduct,
  } from './order.api';

  const { createMessage } = useMessage();

  const statusMap: Record<string, { text: string; color: string }> = {
    CREATED: { text: '待支付', color: 'orange' },
    PAID: { text: '已支付', color: 'green' },
    SHIPPED: { text: '已发货', color: 'blue' },
    COMPLETED: { text: '已完成', color: 'cyan' },
    CANCELLED: { text: '已取消', color: 'red' },
    TIMEOUT: { text: '已超时关闭', color: 'default' },
    REFUNDING: { text: '退款处理中', color: 'purple' },
    REFUNDED: { text: '已退款', color: 'magenta' },
  };
  const statusText = (status?: string) => statusMap[status || '']?.text || status || '-';
  const statusColor = (status?: string) => statusMap[status || '']?.color || 'default';

  const columns: BasicColumn[] = [
    { title: '订单号', dataIndex: 'orderNo', width: 200, align: 'left' },
    { title: '用户ID', dataIndex: 'userId', width: 130 },
    { title: '订单总金额', dataIndex: 'totalAmount', width: 130, slots: { customRender: 'totalAmount' } },
    { title: '优惠金额', dataIndex: 'discountAmount', width: 110 },
    { title: '收货人', dataIndex: 'receiver', width: 110 },
    { title: '订单状态', dataIndex: 'status', width: 130, slots: { customRender: 'status' } },
    { title: '支付时间', dataIndex: 'payTime', width: 170 },
    { title: '创建时间', dataIndex: 'createTime', width: 170 },
  ];

  const searchFormSchema: FormSchema[] = [
    { field: 'status', label: '订单状态', component: 'Select', componentProps: { options: Object.entries(statusMap).map(([value, v]) => ({ label: v.text, value })) }, colProps: { span: 6 } },
    { field: 'orderNo', label: '订单号', component: 'Input', colProps: { span: 6 } },
    { field: 'createTimeStart', label: '开始日期', component: 'DatePicker', componentProps: { valueFormat: 'YYYY-MM-DD' }, colProps: { span: 6 } },
    { field: 'createTimeEnd', label: '结束日期', component: 'DatePicker', componentProps: { valueFormat: 'YYYY-MM-DD' }, colProps: { span: 6 } },
  ];

  const { tableContext } = useListPage({
    tableProps: {
      title: '订单列表',
      api: getOrderList,
      columns,
      formConfig: { schemas: searchFormSchema },
      actionColumn: { width: 300, title: '操作' },
    },
  });
  const [registerTable, { reload }] = tableContext;

  const createVisible = ref(false);
  const flashMode = ref(false);
  const modalTitle = computed(() => (flashMode.value ? '抢购下单（Redis + Lua 预扣库存）' : '创建订单'));
  const submitting = ref(false);
  const loadingProducts = ref(false);
  const createFormRef = ref();
  const productOptions = ref<Array<{ label: string; value: string }>>([]);
  const products = ref<OrdProduct[]>([]);

  const createForm = reactive({ productId: '', quantity: 1 });
  const createRules = {
    productId: [{ required: true, message: '请选择商品', trigger: 'change' }],
    quantity: [{ required: true, message: '请输入购买数量', trigger: 'blur' }],
  };

  const selectedProduct = computed(() => products.value.find((p) => p.id === createForm.productId));

  function filterProduct(input: string, option: { label: string; value: string }) {
    return option.label.toLowerCase().includes(input.toLowerCase());
  }

  const detailVisible = ref(false);
  const detail = reactive<OrdOrder>({});
  const orderItems = ref<OrdOrderItem[]>([]);
  const itemColumns = [
    { title: '商品ID', dataIndex: 'productId' },
    { title: '商品名称', dataIndex: 'productName' },
    { title: '单价', dataIndex: 'price' },
    { title: '数量', dataIndex: 'quantity' },
  ];

  async function handleCreate(flash: boolean) {
    flashMode.value = flash;
    createForm.productId = '';
    createForm.quantity = 1;
    loadingProducts.value = true;
    try {
      const res = await getProductList({ pageNo: 1, pageSize: 100, status: 1 });
      products.value = res?.records || [];
      productOptions.value = products.value.map((p) => ({
        label: `${p.name} (¥${p.price}, 库存${p.stock})`,
        value: p.id!,
      }));
    } catch {
      productOptions.value = [];
    } finally {
      loadingProducts.value = false;
    }
    createVisible.value = true;
  }

  async function handleCreateSubmit() {
    try {
      await createFormRef.value?.validate();
      submitting.value = true;
      const requestId = `${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
      const params = { productId: createForm.productId, quantity: createForm.quantity, requestId };
      const orderNo = flashMode.value ? await flashOrder(params) : await createOrder(params);
      createMessage.success(`${flashMode.value ? '抢购' : '下单'}成功，订单号：${orderNo}`);
      createVisible.value = false;
      reload();
    } finally {
      submitting.value = false;
    }
  }

  async function handleDetail(record: OrdOrder) {
    const [data, items] = await Promise.all([queryOrderById(record.id!), queryOrderItems(record.orderNo!)]);
    Object.assign(detail, data || record);
    orderItems.value = items || [];
    detailVisible.value = true;
  }

  const batchVisible = ref(false);
  const batchForm = reactive({ addressId: undefined as string | undefined, couponId: undefined as string | undefined });
  const addressOptions = ref<Array<{ label: string; value: string }>>([]);
  const couponOptions = ref<Array<{ label: string; value: string }>>([]);
  const cartRows = ref<any[]>([]);
  const checkedCart = computed(() => cartRows.value.filter((c) => c.selected === 1));
  const cartColumns = [
    { title: '商品ID', dataIndex: 'productId' },
    { title: '商品名称', dataIndex: 'productName' },
    { title: '单价', dataIndex: 'price' },
    { title: '数量', dataIndex: 'quantity' },
    { title: '小计', dataIndex: 'subtotal' },
  ];
  const goodsAmount = computed(() => checkedCart.value.reduce((sum, c) => sum + Number(c.subtotal || 0), 0));
  const matchedCoupon = computed(() =>
    couponOptions.value.find((c) => c.value === batchForm.couponId) as any
  );
  const discountAmount = computed(() => {
    const c = matchedCoupon.value;
    if (!c || goodsAmount.value < Number(c.minAmount || 0)) return 0;
    if (c.type === 'FIXED') return Math.min(Number(c.discountAmount || 0), goodsAmount.value);
    return Math.min(goodsAmount.value * (1 - Number(c.discountRate || 1)), Number(c.maxDiscount || goodsAmount.value));
  });
  const totalAmount = computed(() => Math.max(0, goodsAmount.value - discountAmount.value));

  async function handleBatch() {
    submitting.value = true;
    try {
      const [cart, addresses, myCoupons, products] = await Promise.all([
        getCartList({ pageNo: 1, pageSize: 100 }),
        getAddressList({ pageNo: 1, pageSize: 100 }),
        getMyCoupons('UNUSED'),
        getProductList({ pageNo: 1, pageSize: 100 }),
      ]);
      const priceMap = new Map((products?.records || []).map((p: OrdProduct) => [p.id, p]));
      cartRows.value = (cart?.records || []).map((c: any) => {
        const p = priceMap.get(c.productId);
        return { ...c, productName: p?.name || c.productId, price: Number(p?.price || 0),
          subtotal: Number(p?.price || 0) * Number(c.quantity || 0) };
      });
      addressOptions.value = (addresses?.records || []).map((a: any) => ({
        label: `${a.receiver} ${a.phone} ${a.address}${a.isDefault === 1 ? '（默认）' : ''}`,
        value: a.id,
      }));
      batchForm.addressId = addressOptions.value.find((a) => a.label.includes('默认'))?.value || addressOptions.value[0]?.value;
      couponOptions.value = (myCoupons || []).map((c: any) => ({
        label: `${c.name}（${c.couponCode}，满${c.minAmount}）`,
        value: c.coupon_id,
        type: c.type,
        discountAmount: c.discountAmount,
        discountRate: c.discountRate,
        minAmount: c.minAmount,
        maxDiscount: c.maxDiscount,
      }));
      batchForm.couponId = undefined;
      if (!checkedCart.value.length) {
        createMessage.warning('购物车中没有已勾选的商品，请先在购物车页面添加并勾选');
      }
      batchVisible.value = true;
    } finally {
      submitting.value = false;
    }
  }

  async function handleBatchSubmit() {
    if (!batchForm.addressId) { createMessage.warning('请选择收货地址'); return; }
    if (!checkedCart.value.length) { createMessage.warning('购物车中没有已勾选的商品'); return; }
    submitting.value = true;
    try {
      const requestId = `${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
      const orderNo = await createOrderBatch({
        addressId: batchForm.addressId,
        couponId: batchForm.couponId || undefined,
        requestId,
        items: checkedCart.value.map((c) => ({ productId: c.productId, quantity: c.quantity })),
      });
      createMessage.success(`批量下单成功，订单号：${orderNo}`);
      batchVisible.value = false;
      reload();
    } finally {
      submitting.value = false;
    }
  }

  async function handlePay(record: OrdOrder) {
    await payOrder(record.orderNo!);
    createMessage.success(`订单 ${record.orderNo} 已支付`);
    reload();
  }

  async function handleCancel(record: OrdOrder) {
    await cancelOrder(record.orderNo!);
    createMessage.success(`订单 ${record.orderNo} 已取消，库存已回滚`);
    reload();
  }

  const tracesVisible = ref(false);
  const traces = ref<OrdOrderStatusLog[]>([]);
  const traceColumns = [
    { title: '原状态', dataIndex: 'fromStatus', width: 120 },
    { title: '新状态', dataIndex: 'toStatus', width: 120 },
    { title: '操作人', dataIndex: 'operator', width: 120 },
    { title: 'TraceId', dataIndex: 'traceId', width: 200 },
    { title: '时间', dataIndex: 'createTime', width: 180 },
  ];

  async function handleTraces(record: OrdOrder) {
    traces.value = (await queryOrderTraces(record.orderNo!)) || [];
    tracesVisible.value = true;
  }

  async function handleShip(record: OrdOrder) {
    await shipOrder(record.orderNo!);
    createMessage.success(`订单 ${record.orderNo} 已发货`);
    reload();
  }

  async function handleComplete(record: OrdOrder) {
    await completeOrder(record.orderNo!);
    createMessage.success(`订单 ${record.orderNo} 已完成`);
    reload();
  }

  async function handleExport() {
    const data = await exportOrdersCsv({});
    const blob = data instanceof Blob ? data : new Blob([data], { type: 'text/csv;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = 'ord-orders.csv';
    a.click();
    URL.revokeObjectURL(url);
  }

  async function handleRetryDlq() {
    const count = await retryDlq(10);
    createMessage.success(`已重投 ${count} 条消息（死信队列 + 本地消息表待发）`);
    reload();
  }

  function getActions(record: OrdOrder) {
    return [
      { label: '详情', icon: 'ant-design:eye-outlined', auth: 'order:order:detail', onClick: () => handleDetail(record) },
      ...(record.status === 'CREATED'
        ? [{ label: '模拟支付', icon: 'ant-design:credit-card-outlined', auth: 'order:order:pay', onClick: () => handlePay(record) }]
        : []),
      ...(record.status === 'PAID'
        ? [{ label: '发货', icon: 'ant-design:truck-outlined', auth: 'order:order:ship', onClick: () => handleShip(record) }]
        : []),
      ...(record.status === 'SHIPPED'
        ? [{ label: '完成', icon: 'ant-design:check-outlined', auth: 'order:order:complete', onClick: () => handleComplete(record) }]
        : []),
      ...(record.status === 'CREATED'
        ? [{ label: '取消订单', icon: 'ant-design:stop-outlined', auth: 'order:order:cancel', onClick: () => handleCancel(record) }]
        : []),
    ];
  }
</script>
