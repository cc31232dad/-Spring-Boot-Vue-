<script setup lang="ts">
import ProcurementHistory from '../../components/ProcurementHistory.vue'
import { onMounted, ref } from 'vue'
import * as api from '../../api/platform'
import { errorMessage } from '../../api/auth'
import { dateTime, money, procurementActions, procurementLabels } from '../platformFlows'
import '../platformFlows.css'
import ConfirmationDialog from '../../components/ConfirmationDialog.vue'
import { useConfirmation } from '../../components/confirmation'
const confirmation = useConfirmation()
const rows = ref<api.Procurement[]>([]), loading = ref(false), busyId = ref<number | null>(null), error = ref(''), message = ref('')
async function load() {
  loading.value = true; error.value = ''
  try { rows.value = await api.listFarmerProcurements() }
  catch (cause) { error.value = errorMessage(cause) }
  finally { loading.value = false }
}
async function act(row: api.Procurement, action: 'accept' | 'reject' | 'ship' | 'confirmReturn') {
  if (busyId.value !== null || !procurementActions(row.status)[action]) return
  const prompts = { accept: '确定接受采购单吗？接受后将扣减商品库存。', reject: '确定拒绝该采购单吗？', ship: '确定该采购单已全部发货吗？', confirmReturn: '确定已收到全部退回商品吗？' }
  if (!await confirmation.request(prompts[action])) return
  busyId.value = row.id; error.value = ''; message.value = ''
  try {
    const operations = { accept: api.acceptProcurement, reject: api.rejectProcurement, ship: api.shipProcurement, confirmReturn: api.confirmProcurementReturn }
    await operations[action](row.id)
    message.value = { accept: '已接受采购单', reject: '已拒绝采购单', ship: '已确认发货', confirmReturn: '退回已确认，库存已恢复' }[action]
    await load()
  } catch (cause) { error.value = errorMessage(cause) }
  finally { busyId.value = null }
}
onMounted(load)
</script>
<template>
  <ConfirmationDialog :message="confirmation.message.value" @decision="confirmation.settle" />
  <main class="workspace-page platform-flow"><header class="workspace-page-header"><h1>平台采购</h1><button type="button" :disabled="loading || busyId !== null" @click="load">刷新</button></header><p v-if="error" class="form-error" role="alert">{{ error }}</p><p v-if="message" role="status">{{ message }}</p><p v-if="loading" role="status">正在加载采购单...</p><p v-else-if="!rows.length">暂无平台采购单</p>
    <article v-for="row in rows" :key="row.id" class="flow-row"><div><h2>{{ row.productName || `商品 #${row.sourceProductId || row.id}` }}</h2><p>{{ row.procurementNo || `采购单 #${row.id}` }} · {{ procurementLabels[row.status] }}</p><p>{{ row.quantity }} 件 · 单价 ¥{{ money(row.unitPrice) }} · 总额 ¥{{ money(row.totalAmount) }}</p><p>交付期限：{{ dateTime(row.deliveryDeadline) }}</p><p v-if="row.note">说明：{{ row.note }}</p><p v-if="row.returnReason">拒收原因：{{ row.returnReason }}</p></div><div class="flow-actions"><template v-if="procurementActions(row.status).accept"><button type="button" :disabled="loading || busyId !== null" @click="act(row, 'accept')">接受采购</button><button type="button" :disabled="loading || busyId !== null" @click="act(row, 'reject')">拒绝采购</button></template><button v-if="procurementActions(row.status).ship" type="button" :disabled="loading || busyId !== null" @click="act(row, 'ship')">确认发货</button><button v-if="procurementActions(row.status).confirmReturn" type="button" :disabled="loading || busyId !== null" @click="act(row, 'confirmReturn')">确认退回</button></div><ProcurementHistory :id="row.id" :status="row.status" :key="row.status" /></article>
  </main>
</template>
