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
    const order = await api.rush(id, payload)
    try { await loadActivities() } catch { /* The order is already created; the refresh error remains visible. */ }
    return order
  }

  return { activities, loading, error, loadActivities, rush }
})
