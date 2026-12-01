import type { OrderStatus } from '../api/orders'

export interface OrderExperience {
  payment: boolean
  review: boolean
}

export function getOrderExperience(status: OrderStatus, orderType?: 'NORMAL' | 'SECKILL'): OrderExperience {
  return {
    payment: status === 'PENDING_PAYMENT' && orderType !== 'SECKILL',
    review: status === 'COMPLETED',
  }
}

export function getOrderExperienceNotice(status: OrderStatus, action: unknown, orderType?: 'NORMAL' | 'SECKILL'): string {
  const experience = getOrderExperience(status, orderType)
  if (action === 'payment' && experience.payment) {
    return '沙箱支付只更新测试订单，不会产生真实扣款。'
  }
  if (action === 'review' && experience.review) {
    return '可对当前订单中的商品提交评价，每个订单商品项限评价一次。'
  }
  return ''
}
