import { describe, expect, it } from 'vitest'
import type { OrderStatus } from '../api/orders'
import { getOrderExperience, getOrderExperienceNotice } from './orderExperience'

describe('order experience actions', () => {
  it('offers payment only while an order is pending payment', () => {
    expect(getOrderExperience('PENDING_PAYMENT')).toEqual({ payment: true, review: false })
  })

  it('offers review only after an order is completed', () => {
    expect(getOrderExperience('COMPLETED')).toEqual({ payment: false, review: true })
  })

  it.each<OrderStatus>(['PENDING_SHIPMENT', 'SHIPPED', 'CANCELLED'])(
    'does not offer unsupported actions for %s',
    (status) => {
      expect(getOrderExperience(status)).toEqual({ payment: false, review: false })
    },
  )

  it('explains that sandbox payment updates the order without real charging', () => {
    expect(getOrderExperienceNotice('PENDING_PAYMENT', 'payment')).toBe(
      '沙箱支付只更新测试订单，不会产生真实扣款。',
    )
  })

  it('explains that completed orders accept one review per order item', () => {
    expect(getOrderExperienceNotice('COMPLETED', 'review')).toBe(
      '可对当前订单中的商品提交评价，每个订单商品项限评价一次。',
    )
  })

  it('ignores actions that do not match the current order status', () => {
    expect(getOrderExperienceNotice('COMPLETED', 'payment')).toBe('')
    expect(getOrderExperienceNotice('PENDING_PAYMENT', 'review')).toBe('')
    expect(getOrderExperienceNotice('SHIPPED', 'payment')).toBe('')
  })
})
