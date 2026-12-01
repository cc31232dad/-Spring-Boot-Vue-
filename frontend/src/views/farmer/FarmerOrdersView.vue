<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import type { OrderStatus } from '../../api/orders'
import { useOrderStore } from '../../stores/orders'
const orderStore = useOrderStore()
const isLoading = ref(true)
const loadError = ref('')
const actionError = ref('')
const shippingOrderIds = ref(new Set<number>())
const actionErrorOrderId = ref<number | null>(null)
const shippingForms = reactive<Record<number, { carrier: string; trackingNo: string }>>({})
const statusLabels: Record<OrderStatus, string> = {
  PENDING_PAYMENT: '待支付', PENDING_SHIPMENT: '待发货', SHIPPED: '已发货',
  COMPLETED: '已完成', CANCELLED: '已取消', REFUNDED: '已退款'
}
onMounted(loadOrders)
async function loadOrders() {
  isLoading.value = true
  loadError.value = ''
  try {
    await orderStore.loadFarmerOrders()
    for (const order of orderStore.orders) {
      if (!shippingForms[order.id]) shippingForms[order.id] = { carrier: '顺丰速运', trackingNo: '' }
    }
  } catch {
    loadError.value = '农户订单加载失败，请稍后重试。'
  } finally {
    isLoading.value = false
  }
}
async function shipOrder(id: number) {
  const form = shippingForms[id]
  if (!form?.carrier.trim() || !form.trackingNo.trim()) {
    actionError.value = '请填写承运商和运单号。'
    actionErrorOrderId.value = id
    return
  }
  if (shippingOrderIds.value.has(id)) return
  actionError.value = ''
  actionErrorOrderId.value = null
  shippingOrderIds.value = new Set(shippingOrderIds.value).add(id)
  try {
    await orderStore.ship(id, { carrier: form.carrier.trim(), trackingNo: form.trackingNo.trim() })
  } catch {
    actionError.value = '发货信息提交失败，请检查后重试。'
    actionErrorOrderId.value = id
  } finally {
    const nextIds = new Set(shippingOrderIds.value)
    nextIds.delete(id)
    shippingOrderIds.value = nextIds
  }
}
</script>
<template>
  <main class="orders-page">
    <header class="orders-header"><p class="eyebrow">订单处理</p><h1>待发货订单</h1><p>核对商品与收货信息，填写真实物流后完成发货。</p></header>
    <p v-if="loadError" class="form-error" role="alert">{{ loadError }}</p>
    <section v-else-if="isLoading" class="orders-empty">正在加载农户订单...</section>
    <section v-else-if="!orderStore.orders.length" class="orders-empty"><h2>暂时没有订单</h2><p>买家支付后，相关订单会显示在这里。</p></section>
    <section v-else class="order-list" aria-label="农户订单">
      <article v-for="order in orderStore.orders" :key="order.id" class="order-card">
        <div class="order-card-topline"><div><p class="eyebrow">Order {{ order.orderNo }}</p><p class="order-role">Buyer #{{ order.buyerId }}</p></div><span class="order-status">{{ statusLabels[order.status] }}</span></div>
        <div class="order-card-details"><div class="order-receiver"><strong>收货信息</strong><span>{{ order.receiverName }} · {{ order.receiverPhone }}</span><span>{{ order.receiverAddress }}</span></div><strong class="order-total">¥{{ order.totalAmount }}</strong></div>
        <ul class="order-item-list"><li v-for="item in order.items" :key="item.id" class="order-item"><img :src="item.productImageUrl" :alt="item.productName" /><div><strong>{{ item.productName }}</strong><span>{{ item.originPlace }} · {{ item.quantity }} 件</span></div><strong>¥{{ item.subtotal }}</strong></li></ul>
        <p v-if="order.carrier">物流：{{ order.carrier }} · {{ order.trackingNo }}</p>
        <footer v-if="order.status === 'PENDING_SHIPMENT'" class="order-card-footer">
          <label>承运商<input v-model="shippingForms[order.id].carrier" placeholder="例如：顺丰速运" /></label>
          <label>运单号<input v-model.trim="shippingForms[order.id].trackingNo" placeholder="请输入运单号" /></label>
          <button type="button" :disabled="shippingOrderIds.has(order.id)" @click="shipOrder(order.id)">{{ shippingOrderIds.has(order.id) ? '正在更新...' : '确认发货' }}</button>
        </footer>
        <p v-if="actionError && actionErrorOrderId === order.id" class="form-error" role="alert">{{ actionError }}</p>
      </article>
    </section>
  </main>
</template>
