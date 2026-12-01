<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import * as api from '../api/seckill'
import { useAuthStore } from '../stores/auth'
import { useSeckillStore } from '../stores/seckill'
import { activityState } from './seckillState'
import { errorMessage } from '../api/auth'
import { dateTime, money, seckillCountdown, seckillProductName, seckillStateLabel } from './platformFlows'

const store = useSeckillStore()
const auth = useAuthStore()
const router = useRouter()
const busyId = ref<number | null>(null)
const message = ref('')
const receiverName = ref('')
const receiverPhone = ref('')
const receiverAddress = ref('')

const now = ref(Date.now())
let clock: ReturnType<typeof setInterval> | undefined
const activeActivities = computed(() => store.activities.filter((activity) => ['UPCOMING', 'RUNNING', 'SOLD_OUT'].includes(activityState(activity, new Date(now.value)))))

function activityLabel(activity: api.SeckillActivity) {
  return seckillStateLabel(activityState(activity, new Date(now.value)))
}

async function rush(activity: api.SeckillActivity) {
  if (busyId.value !== null || activityState(activity, new Date()) !== 'RUNNING') return
  if (!auth.isLoggedIn) {
    await router.push({ name: 'login', query: { redirect: '/seckill' } })
    return
  }
  if (!receiverName.value.trim() || !/^1\d{10}$/.test(receiverPhone.value.trim()) || !receiverAddress.value.trim()) { message.value = '请填写姓名、有效手机号和收货地址'; return }
  busyId.value = activity.id
  message.value = ''
  try {
    const accepted = await store.rush(activity.id, { receiverName: receiverName.value, receiverPhone: receiverPhone.value, receiverAddress: receiverAddress.value })
    if (accepted.status === 'SUCCESS') {
      message.value = '抢购成功，订单已进入待发货。'
      return
    }
    if (!accepted.requestId) {
      message.value = '抢购请求已受理，请稍后查询订单。'
      return
    }
    message.value = '已抢到，正在创建订单...'
    const result = await store.waitForResult(accepted.requestId)
    if (result.status === 'SUCCESS') message.value = '抢购成功，订单已进入待发货。'
    else if (result.status === 'FAILED') message.value = result.failureReason || '订单创建失败，请重试。'
    else message.value = '已抢到，订单仍在处理中，请稍后在订单列表查看。'
  } catch (cause) {
    message.value = errorMessage(cause)
  } finally {
    busyId.value = null
  }
}

onMounted(() => {
  void store.loadActivities().catch(() => {})
  clock = setInterval(() => { now.value = Date.now() }, 1000)
})
onUnmounted(() => { if (clock) clearInterval(clock) })
</script>

<template>
  <main class="orders-page seckill-page">
    <header class="orders-header">
      <RouterLink class="back-link" :to="{ name: 'home' }">返回商城</RouterLink>
      <p class="eyebrow">限时助农</p>
      <h1>今日秒杀</h1>
      <p>平台自营 · 每人限购 1 件</p>
    </header>

    <section class="receiver-form" aria-labelledby="receiver-title">
      <h2 id="receiver-title">收货信息</h2>
      <label>姓名<input v-model="receiverName" required /></label>
      <label>电话<input v-model="receiverPhone" required /></label>
      <label>地址<textarea v-model="receiverAddress" rows="2" required /></label>
    </section>
    <p v-if="message" class="form-error" role="status">{{ message }}</p>
    <p v-if="store.error" class="form-error" role="alert">{{ store.error }}</p>
    <p v-if="store.loading" role="status">正在加载秒杀活动...</p>
    <section v-if="activeActivities.length" class="seckill-grid" aria-label="秒杀活动列表">
      <article v-for="activity in activeActivities" :key="activity.id" class="seckill-card">
        <p class="eyebrow">活动 #{{ activity.id }}</p>
        <img v-if="activity.imageUrl" class="seckill-product-image" :src="activity.imageUrl" :alt="seckillProductName(activity)" />
        <h2>{{ seckillProductName(activity) }}</h2><p>平台自营</p>
        <p class="price">¥{{ money(activity.seckillPrice) }} <del v-if="activity.originalPrice != null" class="original-price">¥{{ money(activity.originalPrice) }}</del></p>
        <p class="product-meta">剩余 {{ activity.remainingStock ?? activity.totalStock }} 件 · 每人限购 1 件</p>
        <p class="product-meta">{{ dateTime(activity.startAt) }} 至 {{ dateTime(activity.endAt) }}</p>
        <p class="product-meta">{{ seckillCountdown(activity, new Date(now)) }}</p>
        <button type="button" :disabled="busyId !== null || activityLabel(activity) !== '立即抢购'" @click="rush(activity)">{{ busyId === activity.id ? '提交中...' : activityLabel(activity) }}</button>
      </article>
    </section>
    <div v-else-if="!store.loading && !store.error" class="orders-empty"><h2>暂无秒杀活动</h2></div>
  </main>
</template>
<style scoped>
.seckill-product-image { width: 100%; aspect-ratio: 4 / 3; object-fit: cover; border-radius: 6px; }
.original-price { font-size: .9rem; font-weight: 400; color: #748077; }
</style>
