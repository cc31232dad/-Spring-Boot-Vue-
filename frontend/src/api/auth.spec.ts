import { describe, expect, it, vi } from 'vitest'
import { errorMessage } from './auth'

vi.mock('./http', () => ({ default: {} }))

describe('business error messages', () => {
  it.each([
    [1003, '请先登录后再操作。'],
    [1004, '当前账号无权执行此操作。'],
    [1005, '填写的信息不符合要求，请检查后重试。'],
    [1006, '商品不存在或已下架。'],
    [1009, '商品当前不可购买。'],
    [1010, '库存不足，请调整数量后重试。'],
    [1011, '订单不存在。'],
    [1012, '订单状态已变更，当前操作无法执行。'],
    [1013, '秒杀活动不存在或已不可用。'],
    [1014, '秒杀活动尚未开始。'],
    [1015, '秒杀活动已结束。'],
    [1016, '秒杀商品已售罄。'],
    [1017, '您已参加过该活动，取消订单后也不能再次抢购。'],
    [1018, '活动当前无法发布或操作，请检查状态、时间和可用库存。'],
    [1019, '抢购订单创建失败，请稍后重试。'],
    [1034, '平台可用资金不足。'],
    [1035, '平台资金操作无效，请刷新后重试。'],
  ])('translates server code %s even when the server message is English', (code, expected) => {
    expect(errorMessage({ isAxiosError: true, response: { data: { code, message: 'English server message' } } })).toBe(expected)
  })

  it('preserves unknown server messages and handles missing responses', () => {
    expect(errorMessage({ isAxiosError: true, response: { data: { code: 7777, message: '服务暂不可用' } } })).toBe('服务暂不可用')
    expect(errorMessage({ isAxiosError: true })).toBe('网络连接异常，请稍后重试。')
  })
})
