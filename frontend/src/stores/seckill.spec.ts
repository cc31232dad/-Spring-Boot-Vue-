import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import * as api from '../api/seckill'
import type { SeckillActivity } from '../api/seckill'
import { useSeckillStore } from './seckill'

vi.mock('../api/seckill', () => ({ listActivities: vi.fn(), rush: vi.fn(), cancel: vi.fn() }))

describe('seckill store', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.clearAllMocks()
    vi.mocked(api.listActivities).mockResolvedValue([])
  })

  it('loads published activities', async () => {
    const activities: SeckillActivity[] = [{ id: 1, productId: 2, farmerId: 3, status: 'PUBLISHED', seckillPrice: 5, totalStock: 10, limitPerUser: 1, startAt: '2026-08-18T10:00:00', endAt: '2026-08-18T12:00:00' }]
    vi.mocked(api.listActivities).mockResolvedValue(activities)
    const store = useSeckillStore()

    await store.loadActivities()

    expect(store.activities).toEqual(activities)
    expect(store.error).toBe('')
  })

  it('delegates rush with receiver information', async () => {
    vi.mocked(api.rush).mockResolvedValue({ id: 9 })
    const store = useSeckillStore()
    const payload = { receiverName: 'Li Lei', receiverPhone: '13800000000', receiverAddress: 'Xi an' }

    await store.rush(1, payload)

    expect(api.rush).toHaveBeenCalledWith(1, payload)
  })

  it('preserves a successful order when refreshing activities fails', async () => {
    vi.mocked(api.rush).mockResolvedValue({ id: 9, status: 'PENDING_SHIPMENT' })
    vi.mocked(api.listActivities).mockRejectedValue(new Error('活动刷新失败'))
    const store = useSeckillStore()
    const order = await store.rush(1, { receiverName: '李雷', receiverPhone: '13800000000', receiverAddress: '西安' })
    expect(order).toEqual({ id: 9, status: 'PENDING_SHIPMENT' })
    expect(store.error).toBe('活动刷新失败')
    expect(store.loading).toBe(false)
  })
})
