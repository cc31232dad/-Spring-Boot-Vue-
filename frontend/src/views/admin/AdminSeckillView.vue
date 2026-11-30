<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import * as api from '../../api/seckill'
import { listPlatformInventory, type PlatformInventory } from '../../api/platform'
import { errorMessage } from '../../api/auth'
import { dateTime, money } from '../platformFlows'
import '../platformFlows.css'
import ConfirmationDialog from '../../components/ConfirmationDialog.vue'
import { useConfirmation } from '../../components/confirmation'
const confirmation = useConfirmation()
const rows = ref<api.SeckillActivity[]>([]), inventory = ref<PlatformInventory[]>([]), loading = ref(false), saving = ref(false), busyId = ref<number | null>(null), message = ref(''), error = ref('')
const statusLabels = { DRAFT: '草稿', PUBLISHED: '已发布', ENDED: '已结束', CANCELLED: '已取消' }
const form = reactive({ productId: 0, seckillPrice: 0, totalStock: 1, limitPerUser: 1, startAt: '', endAt: '' })
async function load() { loading.value = true; error.value = ''; try { [rows.value, inventory.value] = await Promise.all([api.listAdminActivities(), listPlatformInventory()]) } catch (cause) { error.value = errorMessage(cause) } finally { loading.value = false } }
async function create() {
  if (saving.value) return
  error.value = ''; message.value = ''
  const stock = inventory.value.find(p => p.platformProductId === form.productId)
  if (!stock || stock.availableStock <= 0) { error.value = '请选择有可用库存的平台商品'; return }
  if (!Number.isFinite(form.seckillPrice) || form.seckillPrice <= 0 || Math.abs(form.seckillPrice * 100 - Math.round(form.seckillPrice * 100)) > 1e-6 || !Number.isInteger(form.totalStock) || form.totalStock < 1) { error.value = '请填写有效价格和整数活动库存'; return }
  if (!form.startAt || !form.endAt || new Date(form.endAt) <= new Date(form.startAt) || new Date(form.endAt) <= new Date()) { error.value = '请填写有效开始和结束时间'; return }
  saving.value = true
  try { await api.createActivity({ ...form, limitPerUser: 1 }); message.value = '活动草稿已创建'; await load() } catch (cause) { error.value = errorMessage(cause) } finally { saving.value = false }
}
async function act(id: number, action: 'publish' | 'end' | 'cancel') {
  if (busyId.value !== null) return
  if (!await confirmation.request({ publish: '确定发布该秒杀活动吗？', end: '确定结束该秒杀活动吗？', cancel: '确定取消该秒杀活动吗？' }[action])) return
  busyId.value = id; error.value = ''; message.value = ''
  try { await { publish: api.publishActivity, end: api.endActivity, cancel: api.cancelActivity }[action](id); message.value = { publish: '活动已发布', end: '活动已结束', cancel: '活动已取消' }[action]; await load() } catch (cause) { error.value = errorMessage(cause) } finally { busyId.value = null }
}
onMounted(load)
</script>
<template><ConfirmationDialog :message="confirmation.message.value" @decision="confirmation.settle" /><main class="workspace-page platform-flow"><header class="workspace-page-header"><h1>秒杀活动</h1><button type="button" @click="load" :disabled="loading || saving || busyId !== null">刷新</button></header><p v-if="error" class="form-error" role="alert">{{ error }}</p><p v-if="message" role="status">{{ message }}</p><form class="flow-form" @submit.prevent="create"><label>平台商品<select v-model.number="form.productId" required :disabled="saving || loading"><option :value="0" disabled>选择平台库存商品</option><option v-for="item in inventory.filter(i => i.availableStock > 0)" :key="item.platformProductId" :value="item.platformProductId">{{ item.productName || `平台商品 #${item.platformProductId}` }} · 可用 {{ item.availableStock }}</option></select></label><label>秒杀价<input v-model.number="form.seckillPrice" type="number" min="0.01" step="0.01" required :disabled="saving" /></label><label>活动库存<input v-model.number="form.totalStock" type="number" min="1" step="1" required :disabled="saving" /></label><p>每人限购：1 件</p><label>开始时间<input v-model="form.startAt" type="datetime-local" required :disabled="saving" /></label><label>结束时间<input v-model="form.endAt" type="datetime-local" required :disabled="saving" /></label><button type="submit" :disabled="saving || loading">{{ saving ? '提交中...' : '创建活动' }}</button></form><section class="flow-section"><h2>活动列表</h2><p v-if="loading">加载中...</p><p v-else-if="!rows.length">暂无秒杀活动</p><article v-for="row in rows" :key="row.id" class="flow-row"><div><h3>活动 #{{ row.id }} · {{ row.productName || `平台商品 #${row.productId}` }}</h3><p>{{ statusLabels[row.status] }} · ¥{{ money(row.seckillPrice) }} · 分配 {{ row.totalStock }} 件 · 剩余 {{ row.remainingStock ?? row.totalStock }} 件 · 每人限购 1 件</p><p>{{ dateTime(row.startAt) }} 至 {{ dateTime(row.endAt) }}</p></div><div class="flow-actions"><button v-if="row.status === 'DRAFT'" type="button" :disabled="loading || busyId !== null" @click="act(row.id, 'publish')">发布</button><button v-if="row.status === 'PUBLISHED'" type="button" :disabled="loading || busyId !== null" @click="act(row.id, 'end')">结束</button><button v-if="row.status === 'DRAFT' || row.status === 'PUBLISHED'" type="button" :disabled="loading || busyId !== null" @click="act(row.id, 'cancel')">取消活动</button></div></article></section></main></template>
