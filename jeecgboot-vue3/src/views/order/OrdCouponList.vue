<template>
  <div class="p-4">
    <a-alert type="info" show-icon class="mb-3" :message="`我的优惠券：${myCoupons.length} 张（可用 ${myCoupons.filter((c) => c.status === 'UNUSED').length} 张）`" />
    <BasicTable @register="registerTable">
      <template #type="{ text }">
        <a-tag :color="text === 'FIXED' ? 'blue' : 'purple'">{{ text === 'FIXED' ? '满减' : '折扣' }}</a-tag>
      </template>
      <template #action="{ record }">
        <TableAction :actions="getActions(record)" />
      </template>
    </BasicTable>
  </div>
</template>
<script lang="ts" name="order-OrdCouponList" setup>
  import { computed, onMounted, ref } from 'vue';
  import { BasicTable, TableAction, type BasicColumn } from '/@/components/Table';
  import { useListPage } from '/@/hooks/system/useListPage';
  import { useMessage } from '/@/hooks/web/useMessage';
  import { claimCoupon, getCouponList, getMyCoupons } from './order.api';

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
    { title: '有效期至', dataIndex: 'endTime', width: 170 },
  ];
  const { tableContext } = useListPage({ tableProps: { title: '优惠券中心（下单时选择本人持有的券自动核销）', api: getCouponList, columns } });
  const [registerTable, { reload }] = tableContext;
  async function loadMy() { myCoupons.value = (await getMyCoupons()) || []; }
  onMounted(loadMy);
  const claimedCouponIds = computed(() => new Set((myCoupons.value || []).map((c) => c.coupon_id)));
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
    ];
  }
</script>
