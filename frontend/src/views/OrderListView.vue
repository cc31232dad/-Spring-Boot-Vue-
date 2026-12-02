<script setup lang="ts">
import { onMounted, ref } from 'vue'
import type { OrderStatus } from '../api/orders'
import { useOrderStore } from '../stores/orders'
import { getOrderExperience } from './orderExperience'
import ConfirmationDialog from '../components/ConfirmationDialog.vue'
import ShopHeader from '../components/ShopHeader.vue'
import { useConfirmation } from '../components/confirmation'

const orderStore = useOrderStore()
const isLoading = ref(true)
const loadError = ref('')
const actionError = ref('')
const changingOrderIds = ref(new Set<number>())
const actionErrorOrderId = ref<number | null>(null)
const confirmation = useConfirmation()

const statusLabels: Record<OrderStatus, string> = {
  PENDING_PAYMENT: '待支付',
  PENDING_SHIPMENT: '待发货',
  SHIPPED: '配送中',
  COMPLETED: '已完成',
  CANCELLED: '已取消',
  REFUNDED: '已退款'
}

onMounted(loadOrders)

async function loadOrders() {
  isLoading.value = true
  loadError.value = ''
  try {
    await orderStore.loadMyOrders()
  } catch {
    loadError.value = '订单加载失败，请稍后重试。'
  } finally {
    isLoading.value = false
  }
}

async function updateOrder(id: number, action: 'cancel' | 'complete') {
  if (changingOrderIds.value.has(id)) return
  if (!await confirmation.request(action === 'cancel' ? '确认取消此订单？' : '确认已经收到商品？')) return
  actionError.value = ''
  actionErrorOrderId.value = null
  changingOrderIds.value = new Set(changingOrderIds.value).add(id)
  try {
    await orderStore[action](id)
  } catch {
    actionError.value = '订单更新失败，请稍后重试。'
    actionErrorOrderId.value = id
  } finally {
    const nextIds = new Set(changingOrderIds.value)
    nextIds.delete(id)
    changingOrderIds.value = nextIds
  }
}
</script>

<template>
  <div class="storefront-page">
    <ShopHeader />
    <ConfirmationDialog :message="confirmation.message.value" @decision="confirmation.settle" />
    <main class="orders-page">
    <header class="orders-header">
      <RouterLink class="back-link" :to="{ name: 'home' }">返回商城</RouterLink>
      <p class="eyebrow">我的订单</p><h1>订单列表</h1><p>查看平台自营与农户直供订单的履约进度。</p>
    </header>

    <p v-if="loadError" class="form-error" role="alert">{{ loadError }}</p>
    <section v-else-if="isLoading" class="orders-empty">正在加载订单...</section>
    <section v-else-if="!orderStore.orders.length" class="orders-empty">
      <h2>暂无订单</h2><p>下单后，订单会显示在这里。</p><RouterLink class="secondary-link" :to="{ name: 'home' }">去逛逛</RouterLink>
    </section>
    <section v-else class="order-list" aria-label="我的订单">
      <article v-for="order in orderStore.orders" :key="order.id" class="order-card">
        <div class="order-card-topline">
          <div>
            <p class="eyebrow">订单 {{ order.orderNo }}</p>
            <p class="order-role">{{ order.sellerType === 'PLATFORM' ? '平台自营' : `农户直供 #${order.farmerId ?? '未知'}` }}</p><RouterLink class="order-detail-link" :to="{ name: 'order-detail', params: { id: order.id } }">查看详情</RouterLink>
          </div>
          <span class="order-status" :class="`status-${order.status.toLowerCase()}`">{{ statusLabels[order.status] }}</span>
        </div>
        <div class="order-card-details">
          <div class="order-receiver">
            <strong>收货信息</strong>
            <span>{{ order.receiverName }} · {{ order.receiverPhone }}</span>
            <span>{{ order.receiverAddress }}</span>
          </div>
          <strong class="order-total">¥{{ order.totalAmount }}</strong>
        </div>
        <ul class="order-item-list">
          <li v-for="item in order.items" :key="item.id" class="order-item">
            <img :src="item.productImageUrl" :alt="item.productName" />
            <div><strong>{{ item.productName }}</strong><span>{{ item.originPlace }} · {{ item.quantity }} 件</span></div>
            <strong>¥{{ item.subtotal }}</strong>
          </li>
        </ul>
        <footer class="order-card-footer">
          <p v-if="actionError && actionErrorOrderId === order.id" class="form-error" role="alert">{{ actionError }}</p>
          <button v-if="order.status === 'PENDING_PAYMENT' || (order.status === 'PENDING_SHIPMENT' && order.sellerType === 'PLATFORM')" class="secondary-button" type="button" :disabled="changingOrderIds.has(order.id)" @click="updateOrder(order.id, 'cancel')">{{ changingOrderIds.has(order.id) ? '取消中...' : '取消订单' }}</button>
          <button v-else-if="order.status === 'SHIPPED'" type="button" :disabled="changingOrderIds.has(order.id)" @click="updateOrder(order.id, 'complete')">{{ changingOrderIds.has(order.id) ? '确认中...' : '确认收货' }}</button>
          <RouterLink v-if="getOrderExperience(order.status, order.orderType).payment" class="primary-action order-action-link" :to="{ name: 'order-detail', params: { id: order.id }, query: { action: 'payment' } }">去支付</RouterLink>
          <RouterLink v-if="getOrderExperience(order.status, order.orderType).review" class="primary-action order-action-link" :to="{ name: 'order-detail', params: { id: order.id }, query: { action: 'review' } }">评价商品</RouterLink>
        </footer>
      </article>
    </section>
    </main>
  </div>
</template>
