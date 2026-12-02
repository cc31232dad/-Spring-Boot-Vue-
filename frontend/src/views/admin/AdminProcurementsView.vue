<script setup lang="ts">
import ProcurementHistory from '../../components/ProcurementHistory.vue'
import { computed, onMounted, reactive, ref } from 'vue'
import * as api from '../../api/platform'
import { listAdminProducts, type ProductDetail } from '../../api/products'
import { errorMessage } from '../../api/auth'
import { dateTime, money, procurementActions, procurementLabels, validateProcurement, validateReceiptReason } from '../platformFlows'
import '../platformFlows.css'
import ConfirmationDialog from '../../components/ConfirmationDialog.vue'
import { useConfirmation } from '../../components/confirmation'
const confirmation = useConfirmation()
const rows = ref<api.Procurement[]>([]), products = ref<ProductDetail[]>([])
const loading = ref(false), saving = ref(false), busyId = ref<number | null>(null), message = ref(''), error = ref('')
const returnReasons = reactive<Record<number, string>>({})
const form = reactive<api.CreateProcurementPayload>({ farmerId: 0, sourceProductId: 0, quantity: 1, unitPrice: 0, deliveryDeadline: '', note: '' })
const farmers = computed(() => [...new Map(products.value.map(p => [p.farmerId, { id: p.farmerId, name: p.farmerName || `农户 #${p.farmerId}` }])).values()])
const selectableProducts = computed(() => products.value.filter(p => p.farmerId === form.farmerId))
async function load() {
  loading.value = true; error.value = ''
  try { const [procurements, approved] = await Promise.all([api.listProcurements(), listAdminProducts('ON_SALE')]); rows.value = procurements; products.value = approved.filter(p => p.status === 'ON_SALE' && p.ownerType !== 'PLATFORM' && p.farmerId != null) }
  catch (cause) { error.value = errorMessage(cause) }
  finally { loading.value = false }
}
async function create() {
  if (saving.value) return
  error.value = validateProcurement(form, products.value); message.value = ''
  if (error.value) return
  saving.value = true
  try { await api.createProcurement({ ...form, note: form.note.trim() }); message.value = '采购单已创建，待农户确认'; await load() }
  catch (cause) { error.value = errorMessage(cause) }
  finally { saving.value = false }
}
async function act(row: api.Procurement, action: 'cancel' | 'receive' | 'return') {
  if (busyId.value !== null) return
  const allowed = procurementActions(row.status)
  if (!(action === 'cancel' ? allowed.cancel : allowed.receive)) return
  if (action === 'return') {
    error.value = validateReceiptReason(returnReasons[row.id] || '')
    if (error.value) return
  }
  if (!await confirmation.request(action === 'cancel' ? '确定取消该采购单吗？' : action === 'receive' ? '确定整单验收入库吗？' : '确定拒收并退回该采购单吗？')) return
  busyId.value = row.id; error.value = ''; message.value = ''
  try {
    if (action === 'cancel') await api.cancelProcurement(row.id)
    else if (action === 'receive') await api.receiveProcurement(row.id)
    else await api.rejectProcurementReceipt(row.id, returnReasons[row.id].trim())
    message.value = action === 'cancel' ? '采购单已取消' : action === 'receive' ? '已验收入库' : '采购单已进入退回中'; await load()
  } catch (cause) { error.value = errorMessage(cause) }
  finally { busyId.value = null }
}
onMounted(load)
</script>
<template>
  <main class="workspace-page platform-flow">
    <ConfirmationDialog :message="confirmation.message.value" @decision="confirmation.settle" />
    <header class="workspace-page-header"><h1>平台采购</h1><button type="button" :disabled="loading || saving || busyId !== null" @click="load">刷新</button></header>
    <p v-if="error" class="form-error" role="alert">{{ error }}</p><p v-if="message" role="status">{{ message }}</p>
    <details class="procurement-create"><summary>创建采购单</summary><form class="flow-form" @submit.prevent="create">
      <label>农户<select v-model.number="form.farmerId" required :disabled="loading || saving" @change="form.sourceProductId = 0"><option :value="0" disabled>选择农户</option><option v-for="farmer in farmers" :key="farmer.id" :value="farmer.id">{{ farmer.name }}</option></select></label>
      <label>已审核在售商品<select v-model.number="form.sourceProductId" required :disabled="loading || saving || !form.farmerId"><option :value="0" disabled>选择商品</option><option v-for="product in selectableProducts" :key="product.id" :value="product.id">{{ product.name }} · 库存 {{ product.stock }}</option></select></label>
      <label>采购数量<input v-model.number="form.quantity" type="number" min="1" step="1" required :disabled="saving" /></label><label>采购单价（元）<input v-model.number="form.unitPrice" type="number" min="0.01" step="0.01" required :disabled="saving" /></label><label>交付期限<input v-model="form.deliveryDeadline" type="datetime-local" required :disabled="saving" /></label><label>说明<input v-model="form.note" maxlength="500" :disabled="saving" /></label><p>报价总额：¥{{ money(form.quantity * form.unitPrice) }}</p><button type="submit" :disabled="saving || loading || !products.length">{{ saving ? '提交中...' : '创建采购单' }}</button>
    </form><p v-if="!loading && !products.length">暂无可采购的已审核农户商品</p></details>
    <section class="flow-section procurement-cards"><h2>采购单</h2><p v-if="loading" role="status">正在加载采购单...</p><p v-else-if="!rows.length">暂无采购单</p><article v-for="row in rows" :key="row.id" class="flow-row"><div><h3>{{ row.productName || `商品 #${row.sourceProductId || row.id}` }}</h3><p>{{ row.procurementNo || `采购单 #${row.id}` }} · {{ row.farmerName || `农户 #${row.farmerId || '未知'}` }}</p><p>{{ procurementLabels[row.status] }} · {{ row.quantity }} 件 · 单价 ¥{{ money(row.unitPrice) }} · 总额 ¥{{ money(row.totalAmount) }}</p><p>交付期限：{{ dateTime(row.deliveryDeadline) }}</p><p v-if="row.note">说明：{{ row.note }}</p><p v-if="row.returnReason">拒收原因：{{ row.returnReason }}</p></div><div class="flow-actions"><button v-if="procurementActions(row.status).cancel" type="button" :disabled="busyId !== null || loading" @click="act(row, 'cancel')">取消采购</button><template v-if="procurementActions(row.status).receive"><button type="button" :disabled="busyId !== null || loading" @click="act(row, 'receive')">验收入库</button><label>拒收原因<input v-model="returnReasons[row.id]" maxlength="255" :disabled="busyId !== null" /></label><button type="button" :disabled="busyId !== null || loading" @click="act(row, 'return')">拒收退回</button></template></div><ProcurementHistory :id="row.id" :status="row.status" :key="row.status" admin /></article></section>
  </main>
</template>
