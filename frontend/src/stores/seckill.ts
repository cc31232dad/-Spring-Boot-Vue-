import { defineStore } from 'pinia'
import { ref } from 'vue'
import * as api from '../api/seckill'
import { errorMessage } from '../api/auth'

export const useSeckillStore = defineStore('seckill', () => {
  const activities = ref<api.SeckillActivity[]>([])
  const loading = ref(false)
  const error = ref('')

  async function loadActivities() {
    loading.value = true
    error.value = ''
    try {
      activities.value = await api.listActivities()
    } catch (cause) {
      error.value = errorMessage(cause)
      throw cause
    } finally {
      loading.value = false
    }
  }

  async function rush(id: number, payload: api.SeckillRushPayload) {
    const result = await api.rush(id, payload)
    try { await loadActivities() } catch { /* The accepted request remains valid when the refresh fails. */ }
    return result
  }

  async function waitForResult(requestId: string, maxAttempts = 40, intervalMs = 500) {
    let result: api.SeckillRushResult | null = null
    for (let attempt = 0; attempt < maxAttempts; attempt += 1) {
      result = await api.getRushResult(requestId)
      if (result.status === 'SUCCESS' || result.status === 'FAILED') return result
      if (attempt < maxAttempts - 1 && intervalMs > 0) await new Promise((resolve) => setTimeout(resolve, intervalMs))
    }
    if (!result) throw new Error('未获取到抢购结果')
    return result
  }

  return { activities, loading, error, loadActivities, rush, waitForResult }
})
