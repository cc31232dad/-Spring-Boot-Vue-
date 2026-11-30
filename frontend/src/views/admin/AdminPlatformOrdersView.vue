<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { listPlatformOrders, shipPlatformOrder, type PlatformOrder } from '../../api/platform'
import { errorMessage } from '../../api/auth'
import { money, orderLabels } from '../platformFlows'
import '../platformFlows.css'
import ConfirmationDialog from '../../components/ConfirmationDialog.vue'
import { useConfirmation } from '../../components/confirmation'
const confirmation = useConfirmation()
const rows = ref<PlatformOrder[]>([])
const loading = ref(false), busyId = ref<number | null>(null), error = ref(''), message = ref('')
async function load() {
  loading.value = true; error.value = ''
  try { rows.value = await listPlatformOrders() }
  catch (cause) { error.value = errorMessage(cause) }
  finally { loading.value = false }
}
async function ship(row: PlatformOrder) {
  if (busyId.value !== null || row.status !== 'PENDING_SHIPMENT') return
  if (!await confirmation.request('确定该平台订单已全部发货吗？')) return
  busyId.value = row.id; error.value = ''; message.value = ''
  try { await shipPlatformOrder(row.id); message.value = '平台订单已发货'; await load() }
  catch (cause) { error.value = errorMessage(cause) }
  finally { busyId.value = null }
}
onMounted(load)
</script>
<template><ConfirmationDialog :message="confirmation.message.value" @decision="confirmation.settle" /><main class="workspace-page platform-flow"><header class="workspace-page-header"><h1>平台订单</h1><button type="button" :disabled="loading || busyId !== null" @click="load">刷新</button></header><p v-if="error" class="form-error" role="alert">{{ error }}</p><p v-if="message" role="status">{{ message }}</p><p v-if="loading" role="status">正在加载平台订单...</p><p v-else-if="!rows.length">暂无平台订单</p><article v-for="row in rows" :key="row.id" class="flow-row"><div><h2>{{ row.orderNo || `订单 #${row.id}` }}</h2><p>平台自营 · {{ orderLabels[row.status] || row.status }} · ¥{{ money(row.totalAmount) }}</p><p>{{ row.receiverName }} · {{ row.receiverPhone }}</p><p>{{ row.receiverAddress }}</p><div v-for="item in row.items" :key="item.id" class="flow-order-item"><img v-if="item.productImageUrl" :src="item.productImageUrl" :alt="item.productName" /><span>{{ item.productName }} × {{ item.quantity }}</span></div></div><div class="flow-actions"><button v-if="row.status === 'PENDING_SHIPMENT'" type="button" :disabled="loading || busyId !== null" @click="ship(row)">{{ busyId === row.id ? '提交中...' : '确认发货' }}</button></div></article></main></template>
