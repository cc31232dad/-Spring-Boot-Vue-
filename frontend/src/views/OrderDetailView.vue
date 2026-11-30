<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import type { Order, OrderStatus } from '../api/orders'
import { cancelOrder, completeOrder, getOrder } from '../api/orders'
import { errorMessage } from '../api/auth'
import { createPayment, simulatePayment } from '../api/payment'
import type { Payment } from '../api/payment'
import { useCartStore } from '../stores/cart'
import { getOrderExperience, getOrderExperienceNotice } from './orderExperience'
import ConfirmationDialog from '../components/ConfirmationDialog.vue'
import { useConfirmation } from '../components/confirmation'
const confirmation = useConfirmation()

const route = useRoute()
const router = useRouter()
const cart = useCartStore()
const order = ref<Order | null>(null)
const loading = ref(true)
const error = ref('')
const actionError = ref('')
const actionNotice = ref('')
const payment = ref<Payment | null>(null)
const paying = ref(false)
const repurchasing = ref(false)
const updating = ref(false)
const experience = computed(() => order.value ? getOrderExperience(order.value.status, order.value.orderType) : null)
const labels: Record<OrderStatus, string> = {
  PENDING_PAYMENT: '待支付',
  PENDING_SHIPMENT: '待发货',
  SHIPPED: '配送中',
  COMPLETED: '已完成',
  CANCELLED: '已取消',
}

onMounted(async () => {
  try {
    order.value = await getOrder(Number(route.params.id))
    actionNotice.value = getOrderExperienceNotice(order.value.status, route.query.action, order.value.orderType)
  } catch {
    error.value = '订单详情加载失败，请稍后重试'
  } finally {
    loading.value = false
  }
})

function showActionNotice(action: 'payment' | 'review') {
  if (!order.value) return
  actionNotice.value = getOrderExperienceNotice(order.value.status, action, order.value.orderType)
}

async function openPayment() {
  if (!order.value || !experience.value?.payment || paying.value) return
  paying.value = true
  actionError.value = ''
  try { payment.value = await createPayment(order.value.id); actionNotice.value = '沙箱支付已创建，不会产生真实扣款' }
  catch { actionError.value = '支付单创建失败，请稍后重试' }
  finally { paying.value = false }
}

async function simulate(result: 'SUCCESS' | 'FAILURE') {
  if (!payment.value) return
  paying.value = true
  actionError.value = ''
  try {
    payment.value = await simulatePayment(payment.value.paymentNo, result)
    if (result === 'SUCCESS') {
      order.value = await getOrder(order.value!.id)
      actionNotice.value = '沙箱支付成功，订单已进入待发货'
    } else actionNotice.value = '沙箱支付失败，订单仍保持待支付'
  } catch { actionError.value = '沙箱支付处理失败，请重试' }
  finally { paying.value = false }
}

async function repurchase() {
  if (!order.value || order.value.sellerType === 'PLATFORM' || repurchasing.value) return
  repurchasing.value = true
  actionError.value = ''
  try {
    for (const item of order.value.items) {
      await cart.addItem({ productId: item.productId, quantity: item.quantity })
    }
    await router.push({ name: 'cart' })
  } catch {
    actionError.value = '部分商品可能已下架或库存不足，请到购物车确认'
  } finally {
    repurchasing.value = false
  }
}
async function update(action: 'cancel' | 'complete') {
  if (!order.value || updating.value) return
  if (action === 'cancel' ? !['PENDING_PAYMENT', 'PENDING_SHIPMENT'].includes(order.value.status) : order.value.status !== 'SHIPPED') return
  if (!await confirmation.request(action === 'cancel' ? '确定取消此订单吗？' : '确认已经收到商品吗？')) return
  updating.value = true; actionError.value = ''; actionNotice.value = ''
  try { order.value = await (action === 'cancel' ? cancelOrder(order.value.id) : completeOrder(order.value.id)); actionNotice.value = action === 'cancel' ? '订单已取消' : '已确认收货' }
  catch (cause) { actionError.value = errorMessage(cause) }
  finally { updating.value = false }
}
</script>

<template>
  <main class="orders-page">
    <ConfirmationDialog :message="confirmation.message.value" @decision="confirmation.settle" />
    <header class="orders-header">
      <RouterLink class="back-link" :to="{ name: 'orders' }">返回订单列表</RouterLink>
      <p class="eyebrow">订单详情</p>
      <h1>{{ order ? `订单 ${order.orderNo}` : '订单详情' }}</h1>
      <p>{{ order?.sellerType === 'PLATFORM' ? '平台自营订单' : '农户直供订单' }} · 查看收货信息、商品明细和配送进度。</p>
    </header>

    <section v-if="loading" class="orders-empty">正在加载订单...</section>
    <p v-else-if="error" class="form-error" role="alert">{{ error }}</p>
    <article v-else-if="order" class="order-card">
      <div class="order-card-topline">
        <div>
            <p class="eyebrow">{{ order.sellerType === 'PLATFORM' ? '平台自营' : '农户直供' }} · 订单状态</p>
          <span class="order-status" :class="`status-${order.status.toLowerCase()}`">{{ labels[order.status] }}</span>
        </div>
        <strong class="order-total">¥{{ order.totalAmount }}</strong>
      </div>

      <div class="order-card-details">
        <div class="order-receiver">
          <strong>收货信息</strong>
          <span>{{ order.receiverName }} · {{ order.receiverPhone }}</span>
          <span>{{ order.receiverAddress }}</span>
        </div>
      </div>

      <section class="logistics-placeholder">
        <p class="eyebrow">物流信息</p>
        <h2>{{ labels[order.status] }}</h2><p v-if="order.status === 'SHIPPED'">物流单号和轨迹将在接入承运商后展示。</p>
      </section>

      <ul class="order-item-list">
        <li v-for="item in order.items" :key="item.id" class="order-item">
          <img :src="item.productImageUrl" :alt="item.productName">
          <div>
            <strong>{{ item.productName }}</strong>
            <span>{{ item.originPlace }} · {{ item.quantity }} 件</span>
          </div>
          <strong>¥{{ item.subtotal }}</strong>
        </li>
      </ul>

      <footer class="order-card-footer">
        <div class="order-action-feedback">
          <p v-if="actionError" class="form-error" role="alert">{{ actionError }}</p>
          <p v-if="actionNotice" class="order-boundary-notice" role="status">{{ actionNotice }}</p>
        </div>
        <div class="order-action-group">
          <button v-if="order.status === 'PENDING_PAYMENT' || order.status === 'PENDING_SHIPMENT'" type="button" :disabled="updating" @click="update('cancel')">{{ updating ? '提交中...' : '取消订单' }}</button><button v-if="order.status === 'SHIPPED'" type="button" :disabled="updating" @click="update('complete')">{{ updating ? '提交中...' : '确认收货' }}</button>
          <button v-if="experience?.payment && !payment" type="button" class="primary-action" :disabled="paying" @click="openPayment">{{ paying ? '创建支付中...' : '去支付' }}</button>
          <button v-if="experience?.review" type="button" class="primary-action" @click="showActionNotice('review')">评价商品</button>
          <button v-if="order.sellerType !== 'PLATFORM'" type="button" :disabled="repurchasing || order.status === 'CANCELLED'" @click="repurchase">
            {{ repurchasing ? '正在加入购物车...' : '再次购买' }}
          </button>
        </div>
        <section v-if="payment" class="order-boundary-notice" aria-label="沙箱支付">
          <strong>沙箱支付</strong><span>支付单：{{ payment.paymentNo }} · ¥{{ payment.amount.toFixed(2) }}</span>
          <span>状态：{{ payment.status }}，过期时间：{{ payment.expiresAt }}</span>
          <div v-if="payment.status === 'PENDING'" class="order-action-group">
            <button type="button" :disabled="paying" @click="simulate('SUCCESS')">模拟支付成功</button>
            <button type="button" :disabled="paying" @click="simulate('FAILURE')">模拟支付失败</button>
          </div>
        </section>
      </footer>
    </article>
  </main>
</template>
