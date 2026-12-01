import http from './http'

export type AfterSaleType = 'REFUND' | 'RETURN_REFUND'
export type AfterSaleStatus = 'PENDING_REVIEW' | 'WAITING_RETURN' | 'RETURNED' | 'REJECTED' | 'REFUNDED' | 'CANCELLED'

export interface AfterSale {
  id: number
  afterSaleNo: string
  orderId: number
  orderNo: string
  type: AfterSaleType
  reason: string
  evidenceUrl?: string
  status: AfterSaleStatus
  reviewNote?: string
  returnCarrier?: string
  returnTrackingNo?: string
  refundedAt?: string
  createdAt: string
  updatedAt: string
}

export async function applyAfterSale(payload: { orderId: number; type: AfterSaleType; reason: string; evidenceUrl?: string }): Promise<AfterSale> {
  const { data } = await http.post('/after-sales', payload)
  return data.data as AfterSale
}

export async function listMyAfterSales(): Promise<AfterSale[]> {
  const { data } = await http.get('/after-sales/my')
  return data.data as AfterSale[]
}

export async function returnAfterSale(id: number, payload: { carrier: string; trackingNo: string }): Promise<AfterSale> {
  const { data } = await http.post(`/after-sales/${id}/return`, payload)
  return data.data as AfterSale
}

export async function cancelAfterSale(id: number): Promise<AfterSale> {
  const { data } = await http.patch(`/after-sales/${id}/cancel`)
  return data.data as AfterSale
}

export async function listAdminAfterSales(): Promise<AfterSale[]> {
  const { data } = await http.get('/admin/after-sales')
  return data.data as AfterSale[]
}

export async function reviewAfterSale(id: number, approve: boolean, reviewNote: string): Promise<AfterSale> {
  const { data } = await http.patch(`/admin/after-sales/${id}/review`, { approve, reviewNote })
  return data.data as AfterSale
}

export async function refundAfterSale(id: number): Promise<AfterSale> {
  const { data } = await http.patch(`/admin/after-sales/${id}/refund`)
  return data.data as AfterSale
}
