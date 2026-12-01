import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import * as api from '../api/seckill'
import type { SeckillActivity } from '../api/seckill'
import { useSeckillStore } from './seckill'

vi.mock('../api/seckill', () => ({ listActivities: vi.fn(), rush: vi.fn(), getRushResult: vi.fn(), cancel: vi.fn() }))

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
    vi.mocked(api.rush).mockResolvedValue({ requestId: 'request-1', status: 'PENDING', orderId: null, orderNo: null, failureReason: null })
    const store = useSeckillStore()
    const payload = { receiverName: 'Li Lei', receiverPhone: '13800000000', receiverAddress: 'Xi an' }

    await store.rush(1, payload)

    expect(api.rush).toHaveBeenCalledWith(1, payload)
  })

  it('preserves an accepted request when refreshing activities fails', async () => {
    const accepted = { requestId: 'request-2', status: 'SUCCESS' as const, orderId: 9, orderNo: 'SK9', failureReason: null }
    vi.mocked(api.rush).mockResolvedValue(accepted)
    vi.mocked(api.listActivities).mockRejectedValue(new Error('活动刷新失败'))
    const store = useSeckillStore()
    const result = await store.rush(1, { receiverName: '李雷', receiverPhone: '13800000000', receiverAddress: '西安' })
    expect(result).toEqual(accepted)
    expect(store.error).toBe('活动刷新失败')
    expect(store.loading).toBe(false)
  })

  it('polls an asynchronous request until the order succeeds', async () => {
    vi.mocked(api.getRushResult)
      .mockResolvedValueOnce({ requestId: 'request-3', status: 'QUEUED', orderId: null, orderNo: null, failureReason: null })
      .mockResolvedValueOnce({ requestId: 'request-3', status: 'SUCCESS', orderId: 10, orderNo: 'SK10', failureReason: null })
    const store = useSeckillStore()

    const result = await store.waitForResult('request-3', 2, 0)

    expect(result.status).toBe('SUCCESS')
    expect(result.orderId).toBe(10)
    expect(api.getRushResult).toHaveBeenCalledTimes(2)
  })
})
