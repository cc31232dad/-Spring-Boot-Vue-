<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { Package } from '@lucide/vue'
import * as api from '../../api/userCenter'
import type { Order, OrderStatus } from '../../api/orders'
import { getOrderExperience } from '../orderExperience'
import ConfirmationDialog from '../../components/ConfirmationDialog.vue'
import { useConfirmation } from '../../components/confirmation'

const confirmation = useConfirmation()
const route = useRoute()
const orders = ref<Order[]>([])
const loading = ref(false)
const loadError = ref('')
const actionError = ref('')
const busyIds = ref(new Set<number>())
const activeFilter = computed(() => String(route.query.status || ''))
let loadSequence = 0

const filters = [
  { value: '', label: '全部' },
  { value: 'wait', label: '待付款' },
  { value: 'ship', label: '待收货' },
  { value: 'done', label: '已完成' },
]

const statusLabels: Record<OrderStatus, string> = {
  PENDING_PAYMENT: '待付款',
  PENDING_SHIPMENT: '待发货',
  SHIPPED: '待收货',
  COMPLETED: '已完成',
  CANCELLED: '已取消',
  REFUNDED: '已退款',
}

async function load() {
  const sequence = ++loadSequence
  loading.value = true
  loadError.value = ''
  try {
    const result = await api.listOrders(activeFilter.value)
    if (sequence === loadSequence) orders.value = result
  } catch {
    if (sequence === loadSequence) loadError.value = '订单加载失败，请稍后重试。'
  } finally {
    if (sequence === loadSequence) loading.value = false
  }
}

async function update(id: number, operation: () => Promise<unknown>, prompt: string, label: string) {
  if (busyIds.value.has(id) || !await confirmation.request(prompt)) return
  busyIds.value.add(id)
  actionError.value = ''
  try {
    await operation()
    await load()
  } catch {
    actionError.value = label + '失败，请稍后重试。'
  } finally {
    busyIds.value.delete(id)
  }
}

function cancel(id: number) {
  return update(id, () => api.cancelOrder(id), '确定取消此订单吗？', '取消订单')
}

function confirmReceive(id: number) {
  return update(id, () => api.confirmOrder(id), '确认已经收到商品吗？', '确认收货')
}

watch(activeFilter, () => {
  actionError.value = ''
  void load()
}, { immediate: true })
</script>

<template>
  <ConfirmationDialog :message="confirmation.message.value" @decision="confirmation.settle" />
  <header class="user-heading">
    <h1>我的订单</h1>
  </header>
  <nav class="order-filters" aria-label="按订单状态筛选">
    <RouterLink
      v-for="filter in filters"
      :key="filter.value"
      :to="{ name: 'user-orders', query: filter.value ? { status: filter.value } : undefined }"
      custom
      v-slot="{ href, navigate }"
    >
      <a :href="href" :aria-current="activeFilter === filter.value ? 'page' : undefined" @click="navigate">
        {{ filter.label }}
      </a>
    </RouterLink>
  </nav>

  <p v-if="actionError" class="form-error order-action-error" role="alert">{{ actionError }}</p>
  <div v-if="loading" class="shop-state order-state" role="status">正在加载订单…</div>
  <div v-else-if="loadError" class="shop-state order-state">
    <p class="form-error" role="alert">{{ loadError }}</p>
    <button class="shop-primary-button" type="button" @click="load">重新加载</button>
  </div>
  <div v-else-if="!orders.length" class="shop-state order-state">
    <Package :size="30" aria-hidden="true" />
    <h2>{{ activeFilter ? '暂无相关订单' : '还没有订单' }}</h2>
    <RouterLink v-if="activeFilter" class="shop-primary-button" :to="{ name: 'user-orders' }">查看全部订单</RouterLink>
    <RouterLink v-else class="shop-primary-button" :to="{ name: 'home' }">浏览商品</RouterLink>
  </div>
  <section v-else class="user-order-list" aria-label="订单列表">
    <article v-for="order in orders" :key="order.id" class="user-order">
      <header class="user-order-header">
        <div class="user-order-meta">
          <strong>{{ order.sellerType === 'PLATFORM' ? '平台自营' : '农户直供' }}</strong>
          <span>订单号 {{ order.orderNo }}</span>
        </div>
        <span class="order-status" :class="`status-${order.status.toLowerCase()}`">{{ statusLabels[order.status] || order.status }}</span>
      </header>
      <div class="user-order-product">
        <div class="user-order-cover">
          <img v-if="order.items[0]?.productImageUrl" :src="order.items[0].productImageUrl" alt="" width="72" height="72" />
          <Package v-else :size="26" aria-hidden="true" />
        </div>
        <div>
          <h2>{{ order.items[0]?.productName || '农产品订单' }}</h2>
          <p v-if="order.items.length > 1">共 {{ order.items.length }} 种商品</p>
          <p v-else-if="order.items[0]">数量 × {{ order.items[0].quantity }}</p>
          <p v-if="order.receiverAddress" class="user-order-address">收货地址 · {{ order.receiverAddress }}</p>
        </div>
      </div>
      <footer class="user-order-footer">
        <div class="user-order-total">
          <span>订单合计</span>
          <strong>¥{{ order.totalAmount.toFixed(2) }}</strong>
        </div>
        <div class="user-order-actions">
          <RouterLink class="order-secondary-button" :to="{ name: 'order-detail', params: { id: order.id } }">查看详情</RouterLink>
          <button
            v-if="order.status === 'PENDING_PAYMENT' || (order.status === 'PENDING_SHIPMENT' && order.sellerType === 'PLATFORM')"
            class="order-secondary-button"
            type="button"
            :disabled="busyIds.has(order.id)"
            @click="cancel(order.id)"
          >{{ busyIds.has(order.id) ? '取消中…' : '取消订单' }}</button>
          <button
            v-if="order.status === 'SHIPPED'"
            class="shop-primary-button"
            type="button"
            :disabled="busyIds.has(order.id)"
            @click="confirmReceive(order.id)"
          >{{ busyIds.has(order.id) ? '确认中…' : '确认收货' }}</button>
          <RouterLink
            v-if="getOrderExperience(order.status, order.orderType).payment"
            class="shop-primary-button"
            :to="{ name: 'order-detail', params: { id: order.id }, query: { action: 'payment' } }"
          >去支付</RouterLink>
          <RouterLink
            v-if="getOrderExperience(order.status, order.orderType).review"
            class="shop-primary-button"
            :to="{ name: 'order-detail', params: { id: order.id }, query: { action: 'review' } }"
          >评价商品</RouterLink>
        </div>
      </footer>
    </article>
  </section>
</template>

<style scoped>
.user-heading { margin-bottom: 16px; }

.order-filters {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin: 0 0 20px;
}

.order-filters a {
  display: inline-flex;
  align-items: center;
  min-height: 38px;
  padding: 6px 15px;
  border: 1px solid var(--shop-border);
  border-radius: 24px;
  background: var(--shop-card);
  color: var(--shop-ink);
  font-size: .84rem;
  text-decoration: none;
}

.order-filters a:hover { border-color: var(--shop-green); }
.order-filters a[aria-current] { background: var(--shop-green); border-color: var(--shop-green); color: #fff; }
.order-action-error { margin-bottom: 12px; }

.order-state { display: grid; justify-items: center; gap: 14px; text-align: center; }
.order-state svg { color: var(--shop-green); }
.order-state h2 { font-size: 1.15rem; color: var(--shop-ink); }

.user-order-list { display: grid; gap: 14px; }

.user-order {
  padding: 16px 20px;
  border: 1px solid var(--shop-border);
  border-radius: 12px;
  background: var(--shop-card);
}

.user-order-header, .user-order-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.user-order-header { padding-bottom: 12px; border-bottom: 1px solid var(--shop-border); }

.user-order-meta {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  column-gap: 14px;
  row-gap: 4px;
  min-width: 0;
}

.user-order-meta strong { font-size: .9rem; }
.user-order-meta span { color: var(--shop-muted); font-size: .78rem; overflow-wrap: anywhere; font-variant-numeric: tabular-nums; }
.status-refunded { color: var(--shop-muted); background: #efede6; }

.user-order-product {
  display: grid;
  grid-template-columns: 72px minmax(0, 1fr);
  align-items: center;
  gap: 14px;
  padding: 14px 0;
}

.user-order-cover {
  display: grid;
  place-items: center;
  aspect-ratio: 1;
  overflow: hidden;
  border-radius: 8px;
  background: #efeade;
  color: var(--shop-green);
}

.user-order-cover img { width: 100%; height: 100%; object-fit: cover; }
.user-order-product h2 { font-size: 1.02rem; line-height: 1.4; letter-spacing: 0; overflow-wrap: anywhere; }
.user-order-product p { margin: 4px 0 0; color: var(--shop-muted); font-size: .8rem; }
.user-order-address { overflow-wrap: anywhere; }

.user-order-footer { flex-wrap: wrap; padding-top: 12px; border-top: 1px solid var(--shop-border); }
.user-order-total { display: flex; align-items: baseline; gap: 8px; color: var(--shop-muted); font-size: .8rem; }
.user-order-total strong { color: var(--shop-accent); font-size: 1.2rem; font-variant-numeric: tabular-nums; }
.user-order-actions { display: flex; flex-wrap: wrap; gap: 8px; }

.user-order-actions .shop-primary-button, .order-secondary-button {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 40px;
  padding: 8px 12px;
  border-radius: 8px;
  font-size: .83rem;
  font-weight: 650;
  text-decoration: none;
}

.order-secondary-button { border: 1px solid var(--shop-border); background: var(--shop-card); color: var(--shop-green); }
.order-secondary-button:hover:not(:disabled) { background: #eaf0e5; color: var(--shop-green); }

@media (max-width: 760px) {
  .order-filters { gap: 6px; margin-bottom: 14px; }
  .order-filters a { padding-inline: 12px; }
  .user-order { padding: 12px; }
  .user-order-product { grid-template-columns: 60px minmax(0, 1fr); gap: 10px; }
  .user-order-actions { margin-left: auto; }
}
</style>
