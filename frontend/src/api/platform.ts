import http from './http'
import type { Order } from './orders'

export type ProcurementStatus = 'PENDING_FARMER' | 'ACCEPTED' | 'IN_TRANSIT' | 'RECEIVED' | 'REJECTED' | 'RETURNING' | 'CANCELLED'
export interface FundAccount { balance: number; frozenAmount: number; availableAmount?: number }
export interface FundLedger { id: number; type: string; amount: number; balanceAfter: number; frozenAfter: number; source?: string; reason?: string; createdAt?: string }
export interface Procurement { id: number; status: ProcurementStatus; quantity: number; unitPrice: number; totalAmount: number; platformProductId?: number | null; procurementNo?: string; farmerId?: number; farmerName?: string; sourceProductId?: number; productName?: string; productImageUrl?: string; deliveryDeadline?: string; note?: string; returnReason?: string; createdAt?: string }
export interface CreateProcurementPayload { farmerId: number; sourceProductId: number; quantity: number; unitPrice: number; deliveryDeadline: string; note: string }
export interface PlatformInventory { platformProductId: number; productName?: string; imageUrl?: string; availableStock: number; activityReservedStock: number; orderLockedStock: number }
export interface PlatformStockLedger { id: number; platformProductId: number; type: string; quantity: number; availableAfter?: number; activityReservedAfter?: number; orderLockedAfter?: number; referenceType?: string; referenceId?: number; createdAt?: string }
export type PlatformOrder = Order & { sellerType: 'PLATFORM' }
export interface ProcurementEvent {
  id: number
  action: 'CREATED' | 'ACCEPTED' | 'REJECTED' | 'SHIPPED' | 'RECEIVED' | 'CANCELLED' | 'RECEIPT_REJECTED' | 'RETURN_CONFIRMED'
  fromStatus: ProcurementStatus | null
  toStatus: ProcurementStatus
  operatorId: number
  operatorName: string | null
  note: string | null
  createdAt: string
}
export interface ProcurementTrace {
  events: ProcurementEvent[]
  funds: FundLedger[]
  inventory: PlatformStockLedger[]
}

export async function getProcurementTrace(id: number): Promise<ProcurementTrace> {
  const { data } = await http.get(`/admin/procurements/${id}/trace`)
  return data.data as ProcurementTrace
}

export async function getFarmerProcurementHistory(id: number): Promise<ProcurementEvent[]> {
  const { data } = await http.get(`/farmer/procurements/${id}/history`)
  return data.data as ProcurementEvent[]
}

export async function getPlatformFunds(): Promise<FundAccount> { const { data } = await http.get('/admin/platform/funds'); return data.data as FundAccount }
export async function listFundLedger(): Promise<FundLedger[]> { const { data } = await http.get('/admin/platform/funds/ledger'); return data.data as FundLedger[] }
export async function topUpPlatformFunds(payload: { amount: number; source: string; reason: string }): Promise<FundAccount> { const { data } = await http.post('/admin/platform/funds/top-ups', payload); return data.data as FundAccount }
export async function listProcurements(): Promise<Procurement[]> { const { data } = await http.get('/admin/procurements'); return data.data as Procurement[] }
export async function createProcurement(payload: CreateProcurementPayload): Promise<Procurement> { const { data } = await http.post('/admin/procurements', payload); return data.data as Procurement }
export async function cancelProcurement(id: number): Promise<Procurement> { const { data } = await http.patch(`/admin/procurements/${id}/cancel`); return data.data as Procurement }
export async function acceptProcurement(id: number): Promise<Procurement> { const { data } = await http.patch(`/farmer/procurements/${id}/accept`); return data.data as Procurement }
export async function rejectProcurement(id: number): Promise<Procurement> { const { data } = await http.patch(`/farmer/procurements/${id}/reject`); return data.data as Procurement }
export async function shipProcurement(id: number): Promise<Procurement> { const { data } = await http.patch(`/farmer/procurements/${id}/ship`); return data.data as Procurement }
export async function receiveProcurement(id: number): Promise<Procurement> { const { data } = await http.patch(`/admin/procurements/${id}/receive`); return data.data as Procurement }
export async function listPlatformInventory(): Promise<PlatformInventory[]> { const { data } = await http.get('/admin/platform/inventory'); return data.data as PlatformInventory[] }
export async function listPlatformOrders(): Promise<PlatformOrder[]> { const { data } = await http.get('/admin/platform/orders'); return data.data as PlatformOrder[] }
export async function shipPlatformOrder(id: number, payload: { carrier: string; trackingNo: string }): Promise<PlatformOrder> { const { data } = await http.patch(`/admin/platform/orders/${id}/ship`, payload); return data.data as PlatformOrder }
export async function listFarmerProcurements(): Promise<Procurement[]> { const { data } = await http.get('/farmer/procurements'); return data.data as Procurement[] }
export async function rejectProcurementReceipt(id: number, reason: string): Promise<Procurement> { const { data } = await http.patch(`/admin/procurements/${id}/reject-receipt`, { reason }); return data.data as Procurement }
export async function confirmProcurementReturn(id: number): Promise<Procurement> { const { data } = await http.patch(`/farmer/procurements/${id}/confirm-return`); return data.data as Procurement }
export async function listAllPlatformStockLedger(): Promise<PlatformStockLedger[]> { const { data } = await http.get('/admin/platform/inventory/ledger'); return data.data as PlatformStockLedger[] }
