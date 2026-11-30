import { describe, expect, it } from 'vitest'
import * as flows from './platformFlows'
import { readFileSync } from 'node:fs'

const source = (file: string) => readFileSync(new URL(file, import.meta.url), 'utf8')

describe('platform flow contracts', () => {
  it('rejects invalid platform fund top-ups', () => {
    expect(typeof flows.validateTopUp).toBe('function')
    const { validateTopUp } = flows
    expect(validateTopUp(0, '银行', '补充')).toBe('请输入大于 0 的金额')
    expect(validateTopUp(10, '', '补充')).toBe('请填写资金来源')
    expect(validateTopUp(10, '银行', '')).toBe('请填写补充原因')
    expect(validateTopUp(10, '银行', '补充')).toBe('')
  })

  it('exposes only legal procurement actions for each status', () => {
    expect(typeof flows.procurementActions).toBe('function')
    const { procurementActions } = flows
    expect(procurementActions('PENDING_FARMER')).toMatchObject({ accept: true, reject: true, cancel: true, ship: false })
    expect(procurementActions('ACCEPTED')).toMatchObject({ ship: true, cancel: true, accept: false })
    expect(procurementActions('RETURNING')).toMatchObject({ confirmReturn: true, receive: false })
  })

  it('enforces server text limits for fund and receipt forms', () => {
    expect(flows.validateTopUp(10, '来'.repeat(100), '因'.repeat(255))).toBe('')
    expect(flows.validateTopUp(10, '来'.repeat(101), '补充')).toBe('资金来源最多 100 字')
    expect(flows.validateTopUp(10, '银行', '因'.repeat(256))).toBe('补充原因最多 255 字')
    expect(flows.validateReceiptReason('因'.repeat(255))).toBe('')
    expect(flows.validateReceiptReason('因'.repeat(256))).toBe('拒收原因最多 255 字')
    expect(flows.validateReceiptReason('   ')).toBe('请填写拒收原因')
    const funds = source('./admin/AdminPlatformFundsView.vue')
    expect(funds).toMatch(/v-model="form.source" maxlength="100"/)
    expect(funds).toMatch(/v-model="form.reason" maxlength="255"/)
    expect(source('./admin/AdminProcurementsView.vue')).toMatch(/v-model="returnReasons\[row.id\]" maxlength="255"/)
  })

  it('counts down to activity start and end without negative remaining time', () => {
    expect(typeof flows.seckillCountdown).toBe('function')
    const activity = { status: 'PUBLISHED' as const, startAt: '2026-10-10T10:00:00', endAt: '2026-10-10T12:00:00' }
    expect(flows.seckillCountdown(activity, new Date('2026-10-10T09:58:59'))).toBe('距开始 00:01:01')
    expect(flows.seckillCountdown(activity, new Date('2026-10-10T10:00:00'))).toBe('距结束 02:00:00')
    expect(flows.seckillCountdown(activity, new Date('2026-10-10T12:00:00'))).toBe('活动已结束')
    expect(flows.seckillCountdown({ ...activity, status: 'CANCELLED' }, new Date('2026-10-10T11:00:00'))).toBe('活动已取消')
    expect(source('./SeckillView.vue')).toContain('seckillCountdown(activity, new Date(now))')
  })

  it('uses real product names and consistent labels for seckill cards', () => {
    expect(typeof flows.seckillProductName).toBe('function')
    const { seckillProductName, seckillStateLabel } = flows
    expect(seckillProductName({ productId: 3, productName: '  番茄  ' })).toBe('番茄')
    expect(seckillProductName({ productId: 3 })).toBe('平台商品 #3')
    expect(seckillStateLabel('SOLD_OUT')).toBe('已售罄')
  })

  it('requires a current eligible farmer product, integer quantity, precise quote and future deadline', () => {
    expect(typeof flows.validateProcurement).toBe('function')
    const draft = { farmerId: 2, sourceProductId: 3, quantity: 4, unitPrice: 5, deliveryDeadline: '2026-10-10T12:00', note: '' }
    const products = [{ id: 3, farmerId: 2, status: 'ON_SALE' as const, ownerType: 'FARMER' as const }]
    expect(flows.validateProcurement(draft, products, new Date('2026-10-09'))).toBe('')
    expect(flows.validateProcurement({ ...draft, quantity: 0.5 }, products, new Date('2026-10-09'))).toBe('请输入大于 0 的整数数量')
    expect(flows.validateProcurement(draft, [], new Date('2026-10-09'))).toBe('请选择已审核在售的农户商品')
    expect(flows.validateProcurement({ ...draft, unitPrice: 1.005 }, products, new Date('2026-10-09'))).toBe('采购单价须大于 0 且最多两位小数')
    expect(flows.validateProcurement(draft, products, new Date('2026-10-11'))).toBe('交付期限必须晚于当前时间')
  })

  it('connects admin funds, farmer actions and platform fulfillment to the real APIs', () => {
    const funds = source('./admin/AdminPlatformFundsView.vue')
    expect(funds).toContain('topUpPlatformFunds')
    expect(funds).toContain('listFundLedger')
    expect(funds).toContain('availableAmount')
    const farmer = source('./farmer/FarmerProcurementsView.vue')
    expect(farmer).toContain('listFarmerProcurements')
    expect(farmer).toContain('confirmProcurementReturn')
    expect(source('./admin/AdminPlatformOrdersView.vue')).toContain('shipPlatformOrder')
    expect(source('./admin/AdminProcurementsView.vue')).toContain('rejectProcurementReceipt')
  })

  it('renders public seckill product evidence and cleans up the activity clock', () => {
    const view = source('./SeckillView.vue')
    expect(view).toContain('activity.imageUrl')
    expect(view).toContain('activity.originalPrice')
    expect(view).toContain('activity.remainingStock')
    expect(view).toContain('平台自营')
    expect(view).toContain('onUnmounted')
    expect(view).not.toContain('await store.loadActivities()')
    expect(view).not.toContain('产地直发限时价')
  })

  it('offers inventory-based activity creation, fixed limit and cancel/end actions', () => {
    const admin = source('./admin/AdminSeckillView.vue')
    expect(admin).toContain('listPlatformInventory')
    expect(admin).toContain('cancelActivity')
    expect(admin).toContain('endActivity')
    expect(admin).not.toContain('v-model.number="form.limitPerUser"')
    expect(source('./admin/AdminPlatformInventoryView.vue')).toContain('listAllPlatformStockLedger')
  })

  it('lets buyer details cancel unshipped platform orders without regular payment or repurchase', () => {
    const detail = source('./OrderDetailView.vue')
    expect(detail).toContain('cancelOrder')
    expect(detail).toContain('completeOrder')
    expect(detail).toContain("order.sellerType !== 'PLATFORM'")
  })
})
