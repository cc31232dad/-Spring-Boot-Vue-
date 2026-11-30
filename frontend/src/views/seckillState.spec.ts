import { describe, expect, it } from 'vitest'
import { activityState } from './seckillState'

const base = { status: 'PUBLISHED' as const, startAt: '2026-08-31T10:00:00', endAt: '2026-08-31T12:00:00', totalStock: 5 }
describe('seckill activity state', () => {
  it('labels upcoming and sold out activities', () => {
    expect(activityState({ ...base }, new Date('2026-08-31T09:00:00'))).toBe('UPCOMING')
    expect(activityState({ ...base, totalStock: 0 }, new Date('2026-08-31T11:00:00'))).toBe('SOLD_OUT')
  })
  it('uses remaining stock instead of initial activity allocation', () => {
    expect(activityState({ ...base, remainingStock: 0 }, new Date('2026-08-31T11:00:00'))).toBe('SOLD_OUT')
  })
})
