<script setup lang="ts">
import { ref } from 'vue'
import { getFarmerProcurementHistory, getProcurementTrace, type ProcurementEvent, type ProcurementStatus, type ProcurementTrace } from '../api/platform'
import { dateTime, money, procurementLabels } from '../views/platformFlows'

const props = defineProps<{ id: number; status: ProcurementStatus; admin?: boolean }>()
const events = ref<ProcurementEvent[]>()
const trace = ref<ProcurementTrace>()
const loading = ref(false)
const error = ref(false)

const labels: Record<ProcurementEvent['action'], string> = {
  CREATED: '创建采购单', ACCEPTED: '接受采购', REJECTED: '拒绝采购', SHIPPED: '确认发货',
  RECEIVED: '验收入库', CANCELLED: '取消采购', RECEIPT_REJECTED: '拒收退回', RETURN_CONFIRMED: '确认退回'
}
const fundLabels: Record<string, string> = { FREEZE: '采购冻结', RELEASE: '解除冻结', SETTLE: '采购结算' }

async function load() {
  if (loading.value) return
  loading.value = true
  error.value = false
  try {
    if (props.admin) {
      trace.value = await getProcurementTrace(props.id)
      events.value = trace.value.events
    } else events.value = await getFarmerProcurementHistory(props.id)
  } catch {
    error.value = true
  } finally {
    loading.value = false
  }
}

function onToggle(event: Event) {
  if ((event.target as HTMLDetailsElement).open && !events.value) void load()
}
</script>

<template>
  <details class="proc-history" @toggle="onToggle">
    <summary>{{ admin ? '操作历史与关联流水' : '查看操作历史' }}</summary>
    <p v-if="loading" role="status">正在加载采购历史…</p>
    <div v-else-if="error" role="alert">采购历史加载失败。<button type="button" @click="load">重试</button></div>
    <ol v-else-if="events?.length" class="proc-timeline">
      <li v-for="event in events" :key="event.id">
        <strong>{{ labels[event.action] }}</strong>
        <time :datetime="event.createdAt">{{ dateTime(event.createdAt) }}</time>
        <span>{{ event.operatorName || `账号 #${event.operatorId}` }} · {{ event.fromStatus ? procurementLabels[event.fromStatus] + ' → ' : '' }}{{ procurementLabels[event.toStatus] }}</span>
        <p v-if="event.note">{{ event.note }}</p>
      </li>
    </ol>
    <p v-else-if="events">暂无可查看的操作记录。</p>
    <p v-if="events?.length && events[events.length - 1].toStatus !== status">此采购单含历史状态变更，部分早期操作未记录。</p>
    <div v-if="trace && !loading && !error" class="proc-ledgers">
      <section>
        <h4>关联资金流水</h4>
        <p v-if="!trace.funds.length">暂无资金变动。</p>
        <ul v-else>
          <li v-for="row in trace.funds" :key="row.id">
            <strong>{{ fundLabels[row.type] || row.type }} · ¥{{ money(row.amount) }}</strong>
            <span>{{ dateTime(row.createdAt) }} · 流水 #{{ row.id }}</span>
          </li>
        </ul>
      </section>
      <section>
        <h4>关联库存流水</h4>
        <p v-if="!trace.inventory.length">暂无平台库存变动。</p>
        <ul v-else>
          <li v-for="row in trace.inventory" :key="row.id">
            <strong>{{ row.type === 'PROCUREMENT_RECEIVE' ? '采购入库' : row.type }} · {{ row.quantity }} 件</strong>
            <span>{{ dateTime(row.createdAt) }} · 流水 #{{ row.id }}</span>
          </li>
        </ul>
      </section>
    </div>
  </details>
</template>

<style scoped>
.proc-history { grid-column: 1 / -1; width: 100%; margin-top: 8px; padding-top: 10px; border-top: 1px solid #e4e7dd; }
.proc-history summary { width: fit-content; cursor: pointer; color: #425740; font-weight: 700; }
.proc-history p, .proc-history li span, .proc-history li time { color: #5a6459; font-size: .85rem; }
.proc-timeline { margin: 14px 0 18px; padding-left: 20px; border-left: 2px solid #d4dfce; list-style: none; }
.proc-timeline li { display: grid; grid-template-columns: minmax(0, 1fr) auto; gap: 4px 12px; padding: 7px 0; }
.proc-timeline li span, .proc-timeline li p { grid-column: 1 / -1; }
.proc-timeline li p { margin: 2px 0; }
.proc-ledgers { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px; }
.proc-ledgers section { padding: 12px; border-radius: 8px; background: #f4f6f1; }
.proc-ledgers h4, .proc-ledgers p { margin: 0; }
.proc-ledgers p { margin-top: 5px; }
.proc-ledgers ul { margin: 8px 0 0; padding: 0; list-style: none; }
.proc-ledgers li { display: grid; gap: 3px; padding: 6px 0; }
@media(max-width: 530px) { .proc-ledgers { grid-template-columns: 1fr; } }
</style>
