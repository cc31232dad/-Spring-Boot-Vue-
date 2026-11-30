import type { SeckillActivity } from '../api/seckill'

export type ActivityState = 'UPCOMING' | 'RUNNING' | 'SOLD_OUT' | 'ENDED' | 'CANCELLED'

export function activityState(activity: Pick<SeckillActivity, 'status' | 'startAt' | 'endAt' | 'totalStock' | 'remainingStock'>, now = new Date()): ActivityState {
  if (activity.status === 'CANCELLED') return 'CANCELLED'
  if (activity.status === 'ENDED' || now >= new Date(activity.endAt)) return 'ENDED'
  if (now < new Date(activity.startAt)) return 'UPCOMING'
  if ((activity.remainingStock ?? activity.totalStock) <= 0) return 'SOLD_OUT'
  return 'RUNNING'
}
