<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { getOrder, cancelOrder, completeOrder, type Order, type OrderStatus } from '../api/orders'
import { createPayment, isPaidPayment, simulatePayment, type Payment } from '../api/payment'
import { createReview, listOrderReviews, type ProductReview } from '../api/reviews'
import { applyAfterSale, listMyAfterSales, type AfterSale } from '../api/afterSales'
import { errorMessage } from '../api/auth'
import ConfirmationDialog from '../components/ConfirmationDialog.vue'
import { useConfirmation } from '../components/confirmation'
const confirmation = useConfirmation()
const route = useRoute()
const order = ref<Order | null>(null)
const payment = ref<Payment | null>(null)
const reviews = ref<ProductReview[]>([])
const afterSales = ref<AfterSale[]>([])
const loadError = ref('')
const actionError = ref('')
const actionMessage = ref('')
const isLoading = ref(true)
const isBusy = ref(false)
const reviewForms = reactive<Record<number, { rating: number; content: string }>>({})
const afterSaleForm = reactive({ reason: '', evidenceUrl: '' })
const statusLabels: Record<OrderStatus, string> = {
  PENDING_PAYMENT: '待支付', PENDING_SHIPMENT: '待发货', SHIPPED: '已发货',
  COMPLETED: '已完成', CANCELLED: '已取消', REFUNDED: '已退款'
}
const afterSaleLabels: Record<string, string> = {
  PENDING_REVIEW: '等待审核', WAITING_RETURN: '等待退货', RETURNED: '退货已登记',
  REJECTED: '审核拒绝', REFUNDED: '退款完成', CANCELLED: '已取消'
}
onMounted(loadOrder)
async function loadOrder() {
  isLoading.value = true
  loadError.value = ''
  try {
    const id = Number(route.params.id)
    order.value = await getOrder(id)
    const [reviewResult, afterSaleResult] = await Promise.all([listOrderReviews(id), listMyAfterSales()])
    reviews.value = reviewResult
    afterSales.value = afterSaleResult.filter(item => item.orderId === id)
    for (const item of order.value.items) {
      if (!reviewForms[item.id]) reviewForms[item.id] = { rating: 5, content: '' }
    }
  } catch (cause) { loadError.value = errorMessage(cause) }
  finally { isLoading.value = false }
}
async function payOrder() {
  if (!order.value || isBusy.value) return
  actionError.value = ''
  actionMessage.value = ''
  isBusy.value = true
  try { payment.value = await createPayment(order.value.id) }
  catch (cause) { actionError.value = errorMessage(cause) }
  finally { isBusy.value = false }
}
async function finishSandboxPayment(result: 'SUCCESS' | 'FAILURE') {
  if (!payment.value || isBusy.value) return
  actionError.value = ''
  actionMessage.value = ''
  isBusy.value = true
  try {
    payment.value = await simulatePayment(payment.value.paymentNo, result)
    if (isPaidPayment(payment.value)) {
      actionMessage.value = '沙箱支付成功，订单已进入待发货状态。'
      payment.value = null
      order.value = await getOrder(order.value!.id)
    } else if (payment.value.status === 'FAILED') {
      actionMessage.value = '沙箱支付失败，订单仍为待支付，可重新创建支付单。'
      payment.value = null
    } else {
      actionError.value = '支付单已关闭或过期，请重新创建支付单。'
      payment.value = null
    }
  } catch (cause) { actionError.value = errorMessage(cause) }
  finally { isBusy.value = false }
}
async function changeOrder(action: 'cancel' | 'complete') {
  if (!order.value || isBusy.value) return
  const confirmed = await confirmation.request(action === 'cancel' ? '确定取消该订单吗？' : '确认已收到全部商品吗？')
  if (!confirmed) return
  actionError.value = ''
  actionMessage.value = ''
  isBusy.value = true
  try {
    order.value = action === 'cancel' ? await cancelOrder(order.value.id) : await completeOrder(order.value.id)
    actionMessage.value = action === 'cancel' ? '订单已取消，库存已释放。' : '订单已确认收货，可以评价商品。'
  } catch (cause) { actionError.value = errorMessage(cause) }
  finally { isBusy.value = false }
}
function reviewed(itemId: number) { return reviews.value.some(review => review.orderItemId === itemId) }
async function submitReview(itemId: number) {
  const form = reviewForms[itemId]
  if (!order.value || !form.content.trim()) { actionError.value = '请填写评价内容。'; return }
  actionError.value = ''
  isBusy.value = true
  try {
    const saved = await createReview(order.value.id, { orderItemId: itemId, rating: form.rating, content: form.content.trim() })
    reviews.value.push(saved)
    form.content = ''
    actionMessage.value = '评价已提交，并会展示在商品详情页。'
  } catch (cause) { actionError.value = errorMessage(cause) }
  finally { isBusy.value = false }
}
async function submitAfterSale() {
  if (!order.value || !afterSaleForm.reason.trim()) { actionError.value = '请填写售后原因。'; return }
  actionError.value = ''
  isBusy.value = true
  try {
    const saved = await applyAfterSale({
      orderId: order.value.id,
      type: order.value.status === 'PENDING_SHIPMENT' ? 'REFUND' : 'RETURN_REFUND',
      reason: afterSaleForm.reason.trim(),
      evidenceUrl: afterSaleForm.evidenceUrl.trim() || undefined
    })
    afterSales.value = [saved]
    afterSaleForm.reason = ''
    afterSaleForm.evidenceUrl = ''
    actionMessage.value = '售后申请已提交，请等待管理员审核。'
  } catch (cause) { actionError.value = errorMessage(cause) }
  finally { isBusy.value = false }
}
</script>
<template>
  <ConfirmationDialog :message="confirmation.message.value" @decision="confirmation.settle" />
  <main class="detail-page">
    <RouterLink class="back-link" :to="{ name: 'user-orders' }">← 返回我的订单</RouterLink>
    <p v-if="loadError" class="form-error" role="alert">{{ loadError }}</p>
    <p v-else-if="isLoading" class="detail-loading">正在加载订单…</p>
    <article v-else-if="order" class="order-detail">
      <header class="order-detail-header">
        <div><p class="eyebrow">{{ order.sellerType === 'PLATFORM' ? '平台秒杀订单' : '农户商品订单' }}</p><h1>{{ order.orderNo }}</h1></div>
        <span class="order-status">{{ statusLabels[order.status] }}</span>
      </header>
      <ol v-if="!['CANCELLED', 'REFUNDED'].includes(order.status)" class="order-progress" aria-label="订单进度">
        <li v-if="order.sellerType !== 'PLATFORM'" :class="{ reached: order.status !== 'PENDING_PAYMENT' }">支付</li>
        <li :class="{ reached: ['SHIPPED', 'COMPLETED'].includes(order.status) }">发货</li>
        <li :class="{ reached: order.status === 'COMPLETED' }">收货</li>
      </ol>
      <section class="order-receiver"><strong>收货信息</strong><p>{{ order.receiverName }} · {{ order.receiverPhone }}</p><p>{{ order.receiverAddress }}</p></section>
      <section v-if="order.carrier" class="order-receiver"><strong>物流信息</strong><p>{{ order.carrier }} · {{ order.trackingNo }}</p><p v-if="order.shippedAt">发货时间 {{ new Date(order.shippedAt).toLocaleString() }}</p></section>
      <ul class="order-item-list"><li v-for="item in order.items" :key="item.id" class="order-item"><img :src="item.productImageUrl" :alt="item.productName" /><div><strong>{{ item.productName }}</strong><span>{{ item.originPlace }} · {{ item.quantity }} 件 · ¥{{ item.unitPrice }}</span></div><strong>¥{{ item.subtotal }}</strong></li></ul>
      <p class="order-total">订单合计：<strong>¥{{ order.totalAmount }}</strong></p>
      <p v-if="actionError" class="form-error" role="alert">{{ actionError }}</p><p v-if="actionMessage" role="status">{{ actionMessage }}</p>
      <section v-if="order.status === 'PENDING_PAYMENT'" class="experience-panel">
        <h2>订单支付</h2><p>当前为沙箱支付，只更新测试订单和支付记录，不会产生真实扣款。</p>
        <div v-if="!payment" class="order-actions"><button type="button" :disabled="isBusy" @click="payOrder">创建沙箱支付</button><button type="button" :disabled="isBusy" @click="changeOrder('cancel')">取消订单</button></div>
        <div v-else class="experience-actions"><p>支付单：{{ payment.paymentNo }} · ¥{{ payment.amount }}</p><button type="button" :disabled="isBusy" @click="finishSandboxPayment('SUCCESS')">模拟支付成功</button><button type="button" :disabled="isBusy" @click="finishSandboxPayment('FAILURE')">模拟支付失败</button></div>
      </section>
      <section v-if="order.status === 'SHIPPED'" class="order-actions"><button type="button" :disabled="isBusy" @click="changeOrder('complete')">确认收货</button></section>
      <section v-if="order.sellerType === 'PLATFORM' && order.status === 'PENDING_SHIPMENT'" class="order-actions"><button type="button" :disabled="isBusy" @click="changeOrder('cancel')">取消秒杀订单</button></section>
      <section v-if="order.status === 'COMPLETED'" class="experience-panel"><h2>商品评价</h2><div v-for="item in order.items" :key="item.id" class="review-form"><strong>{{ item.productName }}</strong><span v-if="reviewed(item.id)">已评价</span><template v-else><label>评分<select v-model.number="reviewForms[item.id].rating"><option :value="5">5 分</option><option :value="4">4 分</option><option :value="3">3 分</option><option :value="2">2 分</option><option :value="1">1 分</option></select></label><textarea v-model="reviewForms[item.id].content" maxlength="1000" placeholder="分享商品品质、包装和物流体验"></textarea><button type="button" :disabled="isBusy" @click="submitReview(item.id)">提交评价</button></template></div></section>
      <section v-if="afterSales.length" class="experience-panel"><h2>售后进度</h2><div v-for="item in afterSales" :key="item.id"><p>{{ item.afterSaleNo }} · {{ afterSaleLabels[item.status] }}</p><p>{{ item.reason }}</p><p v-if="item.reviewNote">审核说明：{{ item.reviewNote }}</p><p v-if="item.returnCarrier">退货物流：{{ item.returnCarrier }} · {{ item.returnTrackingNo }}</p></div></section>
      <section v-else-if="['PENDING_SHIPMENT', 'SHIPPED', 'COMPLETED'].includes(order.status) && order.sellerType !== 'PLATFORM'" class="experience-panel"><h2>申请售后</h2><p>{{ order.status === 'PENDING_SHIPMENT' ? '待发货订单可申请仅退款。' : '已发货或已完成订单可申请退货退款。' }}</p><label>售后原因<textarea v-model="afterSaleForm.reason" maxlength="500"></textarea></label><label>凭证图片 URL（选填）<input v-model.trim="afterSaleForm.evidenceUrl" placeholder="/uploads/... 或 https://..." /></label><button type="button" :disabled="isBusy" @click="submitAfterSale">提交售后申请</button></section>
    </article>
  </main>
</template>
<style scoped>
.detail-page { width: min(100%, 960px); min-height: 100vh; margin: auto; padding: clamp(24px, 5vw, 64px); }
.back-link { display: inline-flex; margin-bottom: 24px; }
.order-detail { padding: clamp(18px, 4vw, 36px); border-radius: 24px; background: var(--card-white); box-shadow: var(--panel-shadow); }
.order-detail-header { display: flex; align-items: flex-start; justify-content: space-between; gap: 18px; }
.order-detail-header h1 { margin-top: 8px; font-size: clamp(1.4rem, 4vw, 2rem); word-break: break-all; }
.order-status { flex-shrink: 0; padding: 8px 12px; border-radius: 999px; background: var(--field-mist); color: var(--leaf-green); font-weight: 800; }
.order-progress { display: flex; padding: 0; gap: 8px; list-style: none; }
.order-progress li { flex: 1; padding: 9px 10px; border-bottom: 2px solid #dfdbcf; color: var(--muted-ink); font-size: .86rem; }
.order-progress li.reached { border-bottom-color: var(--shop-green); color: var(--shop-green); font-weight: 700; }
.order-receiver { margin-top: 24px; padding: 18px; border-radius: 14px; background: var(--field-mist); }
.order-receiver p { margin: 6px 0 0; color: var(--muted-ink); }
.order-item-list { display: grid; gap: 12px; padding: 0; margin: 24px 0; list-style: none; }
.order-item { display: grid; grid-template-columns: 64px 1fr auto; align-items: center; gap: 14px; }
.order-item img { width: 64px; height: 64px; object-fit: cover; border-radius: 10px; }
.order-item div { display: grid; gap: 6px; }
.order-item span { color: var(--muted-ink); }
.order-total { text-align: right; font-size: 1.2rem; }
.order-actions, .experience-actions { display: flex; flex-wrap: wrap; gap: 12px; margin-top: 20px; }
.order-actions button, .experience-actions button, .experience-panel button { min-height: 42px; padding: 8px 18px; }
.experience-panel { margin-top: 24px; padding-top: 20px; border-top: 1px solid var(--input-border); }
.experience-panel label, .review-form { display: grid; gap: 8px; margin-top: 14px; }
.experience-panel input, .experience-panel textarea, .experience-panel select { width: 100%; padding: 10px; border: 1px solid var(--input-border); border-radius: 8px; background: white; }
.experience-panel textarea { min-height: 90px; resize: vertical; }
.review-form { padding: 14px; border-radius: 12px; background: var(--field-mist); }
</style>
