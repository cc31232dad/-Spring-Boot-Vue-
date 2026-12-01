<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { listAdminAfterSales, refundAfterSale, reviewAfterSale, type AfterSale } from '../../api/afterSales'
import { errorMessage } from '../../api/auth'
const rows = ref<AfterSale[]>([])
const loading = ref(true)
const busyId = ref<number | null>(null)
const error = ref('')
const message = ref('')
const notes = reactive<Record<number, string>>({})
const labels: Record<string, string> = { PENDING_REVIEW: '等待审核', WAITING_RETURN: '等待退货', RETURNED: '退货已登记', REJECTED: '审核拒绝', REFUNDED: '退款完成', CANCELLED: '已取消' }
async function load() {
  loading.value = true
  error.value = ''
  try {
    rows.value = await listAdminAfterSales()
    for (const row of rows.value) if (notes[row.id] === undefined) notes[row.id] = ''
  } catch (cause) { error.value = errorMessage(cause) }
  finally { loading.value = false }
}
async function review(row: AfterSale, approve: boolean) {
  busyId.value = row.id
  error.value = ''
  try { await reviewAfterSale(row.id, approve, notes[row.id].trim()); message.value = '售后审核已提交'; await load() }
  catch (cause) { error.value = errorMessage(cause) }
  finally { busyId.value = null }
}
async function refund(row: AfterSale) {
  busyId.value = row.id
  error.value = ''
  try { await refundAfterSale(row.id); message.value = '沙箱退款已完成，库存已恢复'; await load() }
  catch (cause) { error.value = errorMessage(cause) }
  finally { busyId.value = null }
}
onMounted(load)
</script>
<template><main class="workspace-page"><header class="workspace-page-header"><h1>售后审核</h1><button type="button" :disabled="loading" @click="load">刷新</button></header><p v-if="error" class="form-error" role="alert">{{ error }}</p><p v-if="message" role="status">{{ message }}</p><p v-if="loading">正在加载售后申请...</p><p v-else-if="!rows.length">暂无售后申请</p><article v-for="row in rows" :key="row.id" class="flow-row"><div><h2>{{ row.afterSaleNo }} · {{ labels[row.status] }}</h2><p>订单 {{ row.orderNo }} · {{ row.type === 'REFUND' ? '仅退款' : '退货退款' }}</p><p>申请原因：{{ row.reason }}</p><p v-if="row.evidenceUrl">凭证：<a :href="row.evidenceUrl" target="_blank" rel="noopener">查看图片</a></p><p v-if="row.returnCarrier">退货物流：{{ row.returnCarrier }} · {{ row.returnTrackingNo }}</p><p v-if="row.reviewNote">审核说明：{{ row.reviewNote }}</p></div><div v-if="row.status === 'PENDING_REVIEW'" class="flow-actions"><label>审核说明<textarea v-model="notes[row.id]"></textarea></label><button type="button" :disabled="busyId !== null" @click="review(row, true)">审核通过</button><button type="button" :disabled="busyId !== null" @click="review(row, false)">拒绝申请</button></div><button v-if="row.status === 'RETURNED'" type="button" :disabled="busyId !== null" @click="refund(row)">确认退款并恢复库存</button></article></main></template>
<style scoped>.flow-row { display: flex; justify-content: space-between; gap: 20px; margin-top: 16px; padding: 20px; border-radius: 16px; background: var(--card-white); }.flow-actions { display: grid; gap: 10px; min-width: 260px; }.flow-actions textarea { min-height: 70px; }.flow-row button { padding: 9px 16px; }</style>
