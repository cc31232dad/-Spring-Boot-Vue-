import http from './http'

export interface SeckillActivity {
  id: number
  productId: number
  farmerId: number | null
  platformBusinessId?: number | null
  productName?: string
  imageUrl?: string
  originalPrice?: number
  remainingStock?: number
  sellerType?: 'PLATFORM' | 'FARMER'
  status: 'DRAFT' | 'PUBLISHED' | 'ENDED' | 'CANCELLED'
  seckillPrice: number
  totalStock: number
  limitPerUser: number
  startAt: string
  endAt: string
}

export interface SeckillRushPayload {
  receiverName: string
  receiverPhone: string
  receiverAddress: string
}

export async function listActivities(): Promise<SeckillActivity[]> {
  const { data } = await http.get('/seckill')
  return data.data as SeckillActivity[]
}

export async function listAdminActivities(): Promise<SeckillActivity[]> {
  const { data } = await http.get('/admin/seckill')
  return data.data as SeckillActivity[]
}

export type SeckillRushStatus = 'PENDING' | 'QUEUED' | 'SUCCESS' | 'FAILED'

export interface SeckillRushResult {
  requestId: string | null
  status: SeckillRushStatus
  orderId: number | null
  orderNo: string | null
  failureReason: string | null
}

export async function rush(id: number, payload: SeckillRushPayload): Promise<SeckillRushResult> {
  const { data } = await http.post(`/seckill/${id}/rush`, payload)
  return data.data as SeckillRushResult
}

export async function getRushResult(requestId: string): Promise<SeckillRushResult> {
  const { data } = await http.get(`/seckill/requests/${requestId}`)
  return data.data as SeckillRushResult
}

export async function cancel(id: number) {
  await http.patch(`/seckill/${id}/cancel`)
}

export async function createActivity(payload: { productId: number; seckillPrice: number; totalStock: number; limitPerUser: number; startAt: string; endAt: string }): Promise<SeckillActivity> {
  const { data } = await http.post('/admin/seckill', payload); return data.data as SeckillActivity
}
export async function publishActivity(id: number): Promise<void> { await http.patch(`/admin/seckill/${id}/publish`) }
export async function endActivity(id: number): Promise<void> { await http.patch(`/admin/seckill/${id}/end`) }
export async function cancelActivity(id: number): Promise<void> { await http.patch(`/admin/seckill/${id}/cancel`) }
