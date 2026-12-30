<template>
  <div class="p-4">
    <a-alert v-auth="'order:coupon:claim'" type="info" show-icon class="mb-3" :message="`我的优惠券：${myCoupons.length} 张（可用 ${myCoupons.filter((c) => c.status === 'UNUSED').length} 张）`" />
    <BasicTable @register="registerTable">
      <template #tableTitle>
        <a-button type="primary" preIcon="ant-design:plus-outlined" v-auth="'order:coupon:add'" @click="handleAdd">发布优惠券</a-button>
      </template>
      <template #type="{ text }">
        <a-tag :color="text === 'FIXED' ? 'blue' : 'purple'">{{ text === 'FIXED' ? '满减' : '折扣' }}</a-tag>
      </template>
      <template #status="{ text }">
        <a-tag :color="text === 1 ? 'green' : 'default'">{{ text === 1 ? '启用' : '停用' }}</a-tag>
      </template>
      <template #action="{ record }">
        <TableAction :actions="getActions(record)" />
      </template>
    </BasicTable>
    <a-modal v-model:open="visible" title="发布优惠券" destroyOnClose @ok="handleSubmit" :confirmLoading="submitting" :width="560">
      <a-form :model="form" layout="vertical">
        <a-form-item label="券编码"><a-input v-model:value="form.couponCode" placeholder="如 C50-10" /></a-form-item>
        <a-form-item label="券名称"><a-input v-model:value="form.name" placeholder="如 满200减50" /></a-form-item>
        <a-form-item label="类型">
          <a-select v-model:value="form.type">
            <a-select-option value="FIXED">满减（固定金额）</a-select-option>
            <a-select-option value="PERCENT">折扣（按比例）</a-select-option>
          </a-select>
        </a-form-item>
        <a-form-item v-if="form.type === 'FIXED'" label="优惠金额"><a-input-number v-model:value="form.discountAmount" :min="0.01" :precision="2" class="w-full" /></a-form-item>
        <a-form-item v-else label="折扣率（0~1）"><a-input-number v-model:value="form.discountRate" :min="0.01" :max="1" :step="0.01" :precision="2" class="w-full" /></a-form-item>
        <a-form-item label="使用门槛"><a-input-number v-model:value="form.minAmount" :min="0" :precision="2" class="w-full" /></a-form-item>
        <a-form-item label="封顶金额（折扣券）"><a-input-number v-model:value="form.maxDiscount" :min="0" :precision="2" class="w-full" /></a-form-item>
        <a-form-item label="发放总量"><a-input-number v-model:value="form.totalCount" :min="1" :precision="0" class="w-full" /></a-form-item>
        <a-form-item label="失效时间"><a-input v-model:value="form.endTime" placeholder="2027-12-31 23:59:59" /></a-form-item>
      </a-form>
    </a-modal>
  </div>
</template>
<script lang="ts" name="order-OrdCouponList" setup>
  import { computed, onMounted, reactive, ref } from 'vue';
  import { BasicTable, TableAction, type BasicColumn } from '/@/components/Table';
  import { useListPage } from '/@/hooks/system/useListPage';
  import { useMessage } from '/@/hooks/web/useMessage';
  import { changeCouponStatus, claimCoupon, getCouponList, getMyCoupons, publishCoupon } from './order.api';

  const { createMessage } = useMessage();
  const myCoupons = ref<any[]>([]);
  const columns: BasicColumn[] = [
    { title: '券编码', dataIndex: 'couponCode', width: 140 },
    { title: '名称', dataIndex: 'name', width: 180 },
    { title: '类型', dataIndex: 'type', width: 90, slots: { customRender: 'type' } },
    { title: '优惠', dataIndex: 'discountAmount', width: 110 },
    { title: '门槛', dataIndex: 'minAmount', width: 110 },
    { title: '封顶', dataIndex: 'maxDiscount', width: 100 },
    { title: '已领/总量', dataIndex: 'usedCount', width: 110 },
    { title: '状态', dataIndex: 'status', width: 90, slots: { customRender: 'status' } },
    { title: '有效期至', dataIndex: 'endTime', width: 170 },
  ];
  const { tableContext } = useListPage({ tableProps: { title: '优惠券中心（运营发布与上下架，客户领取并在下单时核销）', api: getCouponList, columns } });
  const [registerTable, { reload }] = tableContext;
  const visible = ref(false);
  const submitting = ref(false);
  const form = reactive<any>({ couponCode: '', name: '', type: 'FIXED', discountAmount: 10, discountRate: 0.9, minAmount: 100, maxDiscount: null, totalCount: 100, endTime: '' });

  async function loadMy() { myCoupons.value = (await getMyCoupons()) || []; }
  onMounted(loadMy);
  const claimedCouponIds = computed(() => new Set((myCoupons.value || []).map((c) => c.coupon_id)));
  function handleAdd() {
    Object.assign(form, { couponCode: '', name: '', type: 'FIXED', discountAmount: 10, discountRate: 0.9, minAmount: 100, maxDiscount: null, totalCount: 100, endTime: '' });
    visible.value = true;
  }
  async function handleSubmit() {
    submitting.value = true;
    try {
      const payload: any = { ...form };
      if (payload.endTime) payload.endTime = new Date(String(payload.endTime).replace(' ', 'T')).toISOString();
      else delete payload.endTime;
      if (payload.type === 'FIXED') delete payload.discountRate; else delete payload.discountAmount;
      await publishCoupon(payload);
      createMessage.success('优惠券发布成功');
      visible.value = false;
      await reload();
    } finally { submitting.value = false; }
  }
  function getActions(record: any) {
    const claimed = claimedCouponIds.value.has(record.id);
    return [
      {
        label: claimed ? '已领取' : '领取',
        disabled: claimed,
        auth: 'order:coupon:claim',
        onClick: async () => {
          if (claimed) return;
          await claimCoupon(record.id);
          createMessage.success('领取成功');
          await Promise.all([loadMy(), reload()]);
        },
      },
      {
        label: record.status === 1 ? '停用' : '启用',
        color: record.status === 1 ? 'warning' : 'success',
        auth: 'order:coupon:edit',
        onClick: async () => {
          await changeCouponStatus(record.id, record.status === 1 ? 0 : 1);
          createMessage.success('状态已更新');
          await reload();
        },
      },
    ];
  }
</script>