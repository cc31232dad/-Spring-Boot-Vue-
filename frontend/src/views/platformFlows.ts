import type { CreateProcurementPayload, ProcurementStatus } from '../api/platform'
import type { ActivityState } from './seckillState'
import type { SeckillActivity } from '../api/seckill'

export function validateTopUp(amount: number, source: string, reason: string): string {
  if (!Number.isFinite(amount) || amount <= 0 || Math.abs(amount * 100 - Math.round(amount * 100)) > 1e-6) return '请输入大于 0 的金额'
  if (!source.trim()) return '请填写资金来源'
  if (source.trim().length > 100) return '资金来源最多 100 字'
  if (!reason.trim()) return '请填写补充原因'
  if (reason.trim().length > 255) return '补充原因最多 255 字'
  return ''
}

export function validateReceiptReason(reason: string): string {
  if (!reason.trim()) return '请填写拒收原因'
  return reason.trim().length > 255 ? '拒收原因最多 255 字' : ''
}

export function validateProcurement(form: CreateProcurementPayload, products: { id: number; farmerId: number; status: string; ownerType?: string }[], now = new Date()): string {
  if (!products.some(p => p.id === form.sourceProductId && p.farmerId === form.farmerId && p.status === 'ON_SALE' && p.ownerType !== 'PLATFORM')) return '请选择已审核在售的农户商品'
  if (!Number.isInteger(form.quantity) || form.quantity <= 0) return '请输入大于 0 的整数数量'
  if (!Number.isFinite(form.unitPrice) || form.unitPrice <= 0 || Math.abs(form.unitPrice * 100 - Math.round(form.unitPrice * 100)) > 1e-6) return '采购单价须大于 0 且最多两位小数'
  if (!form.deliveryDeadline || !Number.isFinite(Date.parse(form.deliveryDeadline)) || new Date(form.deliveryDeadline) <= now) return '交付期限必须晚于当前时间'
  return ''
}

export function procurementActions(status: ProcurementStatus) {
  return { accept: status === 'PENDING_FARMER', reject: status === 'PENDING_FARMER', ship: status === 'ACCEPTED', cancel: status === 'PENDING_FARMER' || status === 'ACCEPTED', receive: status === 'IN_TRANSIT', confirmReturn: status === 'RETURNING' }
}

export const procurementLabels: Record<ProcurementStatus, string> = { PENDING_FARMER: '待农户确认', ACCEPTED: '待农户发货', IN_TRANSIT: '运输中', RECEIVED: '已验收入库', REJECTED: '农户已拒绝', RETURNING: '退回中', CANCELLED: '已取消' }
export const orderLabels: Record<string, string> = { PENDING_PAYMENT: '待支付', PENDING_SHIPMENT: '待发货', SHIPPED: '已发货', COMPLETED: '已完成', CANCELLED: '已取消', REFUNDED: '已退款' }
export const money = (value: number) => Number(value).toFixed(2)
export const dateTime = (value?: string) => value ? value.replace('T', ' ').slice(0, 19) : '暂无'

export function seckillProductName(activity: { productName?: string; productId: number }) {
  return activity.productName?.trim() || `平台商品 #${activity.productId}`
}

export function seckillStateLabel(state: ActivityState) {
  return { UPCOMING: '即将开始', RUNNING: '立即抢购', SOLD_OUT: '已售罄', ENDED: '活动已结束', CANCELLED: '活动已取消' }[state]
}

export function seckillCountdown(activity: Pick<SeckillActivity, 'status' | 'startAt' | 'endAt'>, now = new Date()): string {
  if (activity.status === 'CANCELLED') return '活动已取消'
  if (activity.status === 'ENDED' || now >= new Date(activity.endAt)) return '活动已结束'
  const upcoming = now < new Date(activity.startAt)
  const seconds = Math.max(0, Math.ceil((new Date(upcoming ? activity.startAt : activity.endAt).getTime() - now.getTime()) / 1000))
  const time = [Math.floor(seconds / 3600), Math.floor(seconds / 60) % 60, seconds % 60].map(value => String(value).padStart(2, '0')).join(':')
  return `${upcoming ? '距开始' : '距结束'} ${time}`
}
