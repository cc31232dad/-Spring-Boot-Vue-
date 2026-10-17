import { beforeEach, describe, expect, it } from 'vitest'
import {
  ACCOUNT_SWITCH_STORAGE_KEY,
  SavedAccountSession
} from './accountSwitchTypes'
import {
  readSavedSessions,
  removeSavedSession,
  upsertSavedSession,
  writeSavedSessions
} from './accountSessionStore'

const session = (userId: number, updatedAt: string): SavedAccountSession => ({
  userId,
  username: `user-${userId}`,
  roles: ['USER'],
  accessToken: `token-${userId}`,
  lastRoute: '/home',
  updatedAt
})

describe('account session store', () => {
  let values: Map<string, string>

  beforeEach(() => {
    values = new Map()
    Object.defineProperty(globalThis, 'sessionStorage', {
      configurable: true,
      value: {
        getItem: (key: string) => values.get(key) ?? null,
        setItem: (key: string, value: string) => values.set(key, value),
        removeItem: (key: string) => values.delete(key)
      }
    })
  })

  it('returns an empty list for empty, malformed, or invalid storage', () => {
    expect(readSavedSessions()).toEqual([])
    values.set(ACCOUNT_SWITCH_STORAGE_KEY, '{bad')
    expect(readSavedSessions()).toEqual([])
    values.set(ACCOUNT_SWITCH_STORAGE_KEY, JSON.stringify([session(1, '2026-01-01'), { userId: 'bad' }]))
    expect(readSavedSessions()).toEqual([session(1, '2026-01-01')])
  })

  it('replaces duplicate users, orders newest first, and caps at ten sessions', () => {
    const sessions = Array.from({ length: 11 }, (_, index) => session(index + 1, `2026-01-${String(index + 1).padStart(2, '0')}`))
    const result = upsertSavedSession({ ...session(3, '2027-01-01'), username: 'new-user' })
    expect(result).toHaveLength(1)
    writeSavedSessions(sessions)
    const capped = upsertSavedSession(session(3, '2027-01-01'))
    expect(capped).toHaveLength(10)
    expect(capped[0].userId).toBe(3)
    expect(capped.find((item) => item.userId === 3)?.updatedAt).toBe('2027-01-01')
  })

  it('removes only the requested user and tolerates storage failures', () => {
    writeSavedSessions([session(1, '2026-01-01'), session(2, '2026-01-02')])
    expect(removeSavedSession(1).map((item) => item.userId)).toEqual([2])
    Object.defineProperty(globalThis, 'sessionStorage', {
      configurable: true,
      get() { throw new Error('storage unavailable') }
    })
    expect(readSavedSessions()).toEqual([])
    expect(writeSavedSessions([session(1, '2026-01-01')])).toBeUndefined()
  })
})
