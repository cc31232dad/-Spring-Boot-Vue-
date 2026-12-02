<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ArrowRight, Clock3, Zap } from '@lucide/vue'
import { errorMessage } from '../api/auth'
import type { SeckillActivity, SeckillRushResult } from '../api/seckill'
import { formatAddress, listAddresses, selectCheckoutAddress, type Address } from '../api/userCenter'
import { useAuthStore } from '../stores/auth'
import { useSeckillStore } from '../stores/seckill'
import ShopHeader from '../components/ShopHeader.vue'
import { activityState } from './seckillState'
import { dateTime, money, seckillCountdown, seckillProductName, seckillStateLabel } from './platformFlows'

const store = useSeckillStore()
const auth = useAuthStore()
const router = useRouter()
const busyId = ref<number | null>(null)
const selected = ref<SeckillActivity | null>(null)
const dialog = ref<HTMLDialogElement>()
const message = ref('')
const error = ref('')
const resultByActivity = ref<Record<number, SeckillRushResult>>({})
const receiverName = ref('')
const receiverPhone = ref('')
const receiverAddress = ref('')
const addresses = ref<Address[]>([])
const addressId = ref('')
const now = ref(Date.now())
let clock: ReturnType<typeof setInterval> | undefined
let restoreFocus: HTMLElement | null = null

const activeActivities = computed(() => store.activities.filter(activity =>
  ['UPCOMING', 'RUNNING', 'SOLD_OUT'].includes(activityState(activity, new Date(now.value)))))

function loadActivities() {
  void store.loadActivities().catch(() => {})
}

function chooseAddress() {
  const address = addresses.value.find(item => String(item.id) === addressId.value)
  receiverName.value = address?.name ?? ''
  receiverPhone.value = address?.phone ?? ''
  receiverAddress.value = address ? formatAddress(address) : ''
}

async function chooseActivity(activity: SeckillActivity, event: MouseEvent) {
  if (busyId.value !== null || activityState(activity, new Date()) !== 'RUNNING') return
  if (!auth.isLoggedIn) {
    await router.push({ name: 'login', query: { redirect: '/seckill' } })
    return
  }
  if (!auth.roles.includes('USER')) {
    message.value = '请使用买家账号参与抢购。'
    return
  }
  restoreFocus = event.currentTarget as HTMLElement
  selected.value = activity
  message.value = ''
  error.value = ''
  await nextTick()
  dialog.value?.showModal()
  if (!addresses.value.length && !receiverName.value) {
    try {
      addresses.value = await listAddresses()
      if (!receiverName.value && !receiverPhone.value && !receiverAddress.value) {
        addressId.value = String(selectCheckoutAddress(addresses.value)?.id ?? '')
        chooseAddress()
      }
    } catch { /* Manual entry remains available. */ }
  }
}

function closeDialog() {
  selected.value = null
  restoreFocus?.focus()
}

function showResult(id: number, result: SeckillRushResult) {
  resultByActivity.value[id] = result
  if (result.status === 'SUCCESS') message.value = '抢购成功，订单已进入待发货。'
  else if (result.status === 'FAILED') message.value = result.failureReason || '订单创建失败，请重试。'
  else message.value = '请求已受理，正在创建订单。'
}

async function queryResult(id: number, requestId: string) {
  busyId.value = id
  try {
    const result = await store.waitForResult(requestId)
    showResult(id, result)
  } catch {
    message.value = '抢购请求已提交，暂时无法查询结果。请再查询一次。'
  } finally {
    busyId.value = null
  }
}

async function submitRush() {
  const activity = selected.value
  if (!activity || busyId.value !== null) return
  const current = store.activities.find(item => item.id === activity.id) ?? activity
  if (activityState(current, new Date()) !== 'RUNNING') {
    error.value = '本场活动已结束或售罄。'
    return
  }
  const payload = {
    receiverName: receiverName.value.trim(),
    receiverPhone: receiverPhone.value.trim(),
    receiverAddress: receiverAddress.value.trim()
  }
  if (!payload.receiverName || !/^1\d{10}$/.test(payload.receiverPhone) || !payload.receiverAddress) {
    error.value = '请填写姓名、有效手机号和收货地址。'
    return
  }
  busyId.value = activity.id
  error.value = ''
  try {
    const result = await store.rush(activity.id, payload)
    showResult(activity.id, result)
    dialog.value?.close()
    if (result.requestId && (result.status === 'PENDING' || result.status === 'QUEUED')) {
      await queryResult(activity.id, result.requestId)
    }
  } catch (cause) {
    error.value = errorMessage(cause)
  } finally {
    busyId.value = null
  }
}

onMounted(() => {
  loadActivities()
  if (auth.isLoggedIn && !auth.roles.length) void auth.loadCurrentUser().catch(() => {})
  clock = setInterval(() => { now.value = Date.now() }, 1000)
})
onUnmounted(() => { if (clock !== undefined) clearInterval(clock) })
</script>

<template>
  <div class="storefront-page">
    <ShopHeader />
    <main class="storefront-content seckill-shop">
      <header class="seckill-head">
        <span class="seckill-mark"><Zap :size="23" /></span>
        <h1>限时秒杀</h1>
        <p>平台自营农产品，每个活动每人限购 1 件。</p>
      </header>
      <p v-if="message" class="seckill-message" role="status">{{ message }}</p>
      <div v-if="store.error" class="shop-state" role="alert">
        <p>{{ store.error }}</p><button type="button" @click="loadActivities">重新加载</button>
      </div>
      <p v-else-if="store.loading && !activeActivities.length" class="shop-state" role="status">正在加载活动…</p>
      <section v-else-if="activeActivities.length" class="seckill-cards" aria-label="秒杀活动列表">
        <article v-for="activity in activeActivities" :key="activity.id" class="seckill-feature-card">
          <img v-if="activity.imageUrl" :src="activity.imageUrl" :alt="seckillProductName(activity)" />
          <div class="seckill-card-content">
            <p class="seckill-clock"><Clock3 :size="16" />{{ seckillCountdown(activity, new Date(now)) }}</p>
            <h2>{{ seckillProductName(activity) }}</h2>
            <p class="seckill-price">¥{{ money(activity.seckillPrice) }}
              <del v-if="activity.originalPrice != null">¥{{ money(activity.originalPrice) }}</del>
            </p>
            <p>剩余 {{ activity.remainingStock ?? activity.totalStock }} 件</p>
            <p class="seckill-dates">{{ dateTime(activity.startAt) }} 至 {{ dateTime(activity.endAt) }}</p>
            <RouterLink v-if="resultByActivity[activity.id]?.status === 'SUCCESS' && resultByActivity[activity.id]?.orderId"
                        class="shop-primary-button" :to="{ name: 'order-detail', params: { id: resultByActivity[activity.id].orderId } }">查看订单</RouterLink>
            <button v-else-if="['PENDING','QUEUED'].includes(resultByActivity[activity.id]?.status) && resultByActivity[activity.id]?.requestId"
                    type="button" :disabled="busyId !== null" @click="queryResult(activity.id, resultByActivity[activity.id].requestId!)">
              {{ busyId === activity.id ? '正在查询' : '查询抢购结果' }}
            </button>
            <button v-else type="button" :disabled="busyId !== null || activityState(activity, new Date(now)) !== 'RUNNING'"
                    @click="chooseActivity(activity, $event)">
              {{ busyId === activity.id ? '正在提交' : seckillStateLabel(activityState(activity, new Date(now))) }}
            </button>
          </div>
        </article>
      </section>
      <section v-else class="shop-state seckill-empty">
        <h2>当前暂无秒杀活动</h2>
        <RouterLink class="shop-inline-link" :to="{ name: 'home' }">浏览商城商品 <ArrowRight :size="16" /></RouterLink>
      </section>
      <dialog ref="dialog" class="seckill-dialog" aria-labelledby="rush-confirm-title" @close="closeDialog" @cancel.prevent="busyId === null && dialog?.close()">
        <form @submit.prevent="submitRush">
          <h2 id="rush-confirm-title">确认收货信息</h2>
          <p v-if="selected">{{ seckillProductName(selected) }} · ¥{{ money(selected.seckillPrice) }}</p>
          <label v-if="addresses.length">常用地址
            <select v-model="addressId" @change="chooseAddress">
              <option value="">手动填写</option>
              <option v-for="address in addresses" :key="address.id" :value="String(address.id)">{{ address.name }} · {{ formatAddress(address) }}</option>
            </select>
          </label>
          <label>姓名<input v-model="receiverName" autocomplete="name" required /></label>
          <label>手机号<input v-model="receiverPhone" type="tel" autocomplete="tel" required /></label>
          <label>详细地址<textarea v-model="receiverAddress" rows="2" autocomplete="street-address" required /></label>
          <p v-if="error" class="form-error" role="alert">{{ error }}</p>
          <div class="seckill-dialog-buttons">
            <button type="button" class="secondary-button" :disabled="busyId !== null" @click="dialog?.close()">取消</button>
            <button type="submit" :disabled="busyId !== null">{{ busyId === null ? '确认抢购' : '正在提交' }}</button>
          </div>
        </form>
      </dialog>
    </main>
  </div>
</template>
<style scoped>
.seckill-shop { padding-top: clamp(24px, 5vw, 54px); }
.seckill-head { margin-bottom: 26px; }
.seckill-mark { display: grid; place-items: center; width: 43px; height: 43px; margin-bottom: 12px; color: var(--shop-accent); background: #f5e4d5; border-radius: 12px; }
.seckill-head p { color: var(--shop-muted); margin: 12px 0 0; }
.seckill-message { margin: 0 0 18px; padding: 12px 16px; background: #e8eedf; border-radius: 9px; color: var(--shop-green); }
.seckill-cards { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 18px; }
.seckill-feature-card { display: grid; grid-template-columns: minmax(0, .82fr) minmax(0, 1fr); overflow: hidden; border: 1px solid var(--shop-border); border-radius: 13px; background: var(--shop-card); }
.seckill-feature-card img { width: 100%; height: 100%; min-height: 223px; object-fit: cover; background: #f1ebdf; }
.seckill-card-content { padding: 18px; }
.seckill-card-content h2 { font-size: 1.17rem; line-height: 1.36; margin-top: 9px; }
.seckill-card-content p { margin: 6px 0; color: var(--shop-muted); font-size: .87rem; }
.seckill-card-content p.seckill-clock { display: flex; align-items: center; gap: 6px; color: var(--shop-accent); font-variant-numeric: tabular-nums; }
.seckill-card-content p.seckill-price { color: var(--shop-accent); font-size: 1.4rem; font-weight: 800; }
.seckill-price del { font-size: .8rem; font-weight: 400; color: var(--shop-muted); }
.seckill-card-content button, .seckill-card-content a { margin-top: 9px; }
.seckill-card-content button, .seckill-dialog button[type="submit"] { background: var(--shop-accent); }
.seckill-empty h2 { font-size: 1.3rem; margin-bottom: 12px; }
.seckill-dialog { width: min(460px, calc(100% - 32px)); max-height: calc(100% - 32px); border: 1px solid var(--shop-border); border-radius: 16px; padding: 24px; background: var(--shop-card); color: var(--shop-ink); }
.seckill-dialog::backdrop { background: #29282280; }
.seckill-dialog form { display: grid; gap: 13px; }
.seckill-dialog label { display: grid; gap: 5px; }
.seckill-dialog-buttons { display: flex; justify-content: flex-end; gap: 10px; }
@media(max-width: 900px) { .seckill-cards { grid-template-columns: 1fr; } }
@media(max-width: 480px) {
  .seckill-feature-card { grid-template-columns: minmax(0, .62fr) minmax(0, 1fr); }
  .seckill-card-content { padding: 12px; }
}
</style>
