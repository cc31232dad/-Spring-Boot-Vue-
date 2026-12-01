<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { cancelAfterSale, listMyAfterSales, returnAfterSale, type AfterSale } from '../../api/afterSales'
import { errorMessage } from '../../api/auth'
const rows = ref<AfterSale[]>([])
const loading = ref(true)
const busyId = ref<number | null>(null)
const error = ref('')
const forms = reactive<Record<number, { carrier: string; trackingNo: string }>>({})
const labels: Record<string, string> = { PENDING_REVIEW: '等待审核', WAITING_RETURN: '等待退货', RETURNED: '退货已登记', REJECTED: '审核拒绝', REFUNDED: '退款完成', CANCELLED: '已取消' }
async function load() {
  loading.value = true
  error.value = ''
  try {
    rows.value = await listMyAfterSales()
    for (const row of rows.value) if (!forms[row.id]) forms[row.id] = { carrier: '圆通速递', trackingNo: '' }
  } catch (cause) { error.value = errorMessage(cause) }
  finally { loading.value = false }
}
async function submitReturn(row: AfterSale) {
  const form = forms[row.id]
  if (!form.carrier.trim() || !form.trackingNo.trim()) { error.value = '请填写退货物流信息。'; return }
  busyId.value = row.id
  error.value = ''
  try { await returnAfterSale(row.id, form); await load() }
  catch (cause) { error.value = errorMessage(cause) }
  finally { busyId.value = null }
}
async function cancel(row: AfterSale) {
  busyId.value = row.id
  error.value = ''
  try { await cancelAfterSale(row.id); await load() }
  catch (cause) { error.value = errorMessage(cause) }
  finally { busyId.value = null }
}
onMounted(load)
</script>
<template><main class="user-content-page"><header><p class="eyebrow">售后服务</p><h1>退款与退货</h1><p>查看审核进度，审核通过后登记退货物流。</p></header><p v-if="error" class="form-error" role="alert">{{ error }}</p><p v-if="loading">正在加载售后记录...</p><p v-else-if="!rows.length">暂无售后记录，可在订单详情页申请。</p><article v-for="row in rows" :key="row.id" class="user-record-card"><h2>{{ row.afterSaleNo }} · {{ labels[row.status] }}</h2><p>订单：{{ row.orderNo }} · {{ row.type === 'REFUND' ? '仅退款' : '退货退款' }}</p><p>原因：{{ row.reason }}</p><p v-if="row.reviewNote">审核说明：{{ row.reviewNote }}</p><p v-if="row.returnCarrier">退货物流：{{ row.returnCarrier }} · {{ row.returnTrackingNo }}</p><div v-if="row.status === 'WAITING_RETURN'"><label>承运商<input v-model="forms[row.id].carrier" /></label><label>退货运单号<input v-model.trim="forms[row.id].trackingNo" /></label><button type="button" :disabled="busyId !== null" @click="submitReturn(row)">提交退货物流</button></div><button v-if="['PENDING_REVIEW', 'WAITING_RETURN'].includes(row.status)" type="button" :disabled="busyId !== null" @click="cancel(row)">取消申请</button><RouterLink :to="{ name: 'order-detail', params: { id: row.orderId } }">查看订单</RouterLink></article></main></template>
<style scoped>.user-content-page { padding: 32px; }.user-record-card { display: grid; gap: 10px; margin-top: 16px; padding: 20px; border-radius: 16px; background: var(--card-white); }.user-record-card label { display: grid; gap: 6px; }.user-record-card input { padding: 10px; border: 1px solid var(--input-border); border-radius: 8px; }.user-record-card button { width: fit-content; padding: 9px 16px; }</style>
