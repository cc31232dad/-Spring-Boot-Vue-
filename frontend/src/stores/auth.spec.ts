import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import * as authApi from '../api/auth'
import { useAuthStore } from './auth'
import { ACCOUNT_SWITCH_STORAGE_KEY, SavedAccountSession } from '../features/accountSwitch/accountSwitchTypes'

describe('auth store', () => {
  beforeEach(() => {
    const values = new Map<string, string>()
    Object.defineProperty(globalThis, 'localStorage', {
      configurable: true,
      value: {
        getItem: (key: string) => values.get(key) ?? null,
        setItem: (key: string, value: string) => values.set(key, value),
        removeItem: (key: string) => values.delete(key)
      }
    })
    Object.defineProperty(globalThis, 'sessionStorage', {
      configurable: true,
      value: {
        getItem: (key: string) => (key === ACCOUNT_SWITCH_STORAGE_KEY ? (globalThis as any).__sessions ?? null : null),
        setItem: (key: string, value: string) => { if (key === ACCOUNT_SWITCH_STORAGE_KEY) (globalThis as any).__sessions = value },
        removeItem: (key: string) => { if (key === ACCOUNT_SWITCH_STORAGE_KEY) delete (globalThis as any).__sessions }
      }
    })
    delete (globalThis as any).__sessions
    setActivePinia(createPinia())
  })

  it('stores a successful login token', async () => {
    vi.spyOn(authApi, 'login').mockResolvedValue({ accessToken: 'jwt', tokenType: 'Bearer' })
    const store = useAuthStore()

    await store.login({ username: 'alice', password: 'Passw0rd!' })

    expect(store.accessToken).toBe('jwt')
    expect(localStorage.getItem('agromall.access-token')).toBe('jwt')
  })

  it('clears the persisted token and transient identity', () => {
    localStorage.setItem('agromall.access-token', 'jwt')
    const store = useAuthStore()
    store.username = 'alice'

    store.clearSession()

    expect(store.accessToken).toBe('')
    expect(store.username).toBe('')
    expect(localStorage.getItem('agromall.access-token')).toBeNull()
  })

  it('saves a current user snapshot after loading identity', async () => {
    vi.spyOn(authApi, 'login').mockResolvedValue({ accessToken: 'jwt', tokenType: 'Bearer' })
    vi.spyOn(authApi, 'me').mockResolvedValue({ userId: 7, username: 'alice', roles: ['USER'] })
    const store = useAuthStore()
    await store.login({ username: 'alice', password: 'Passw0rd!' })
    await store.loadCurrentUser()
    const saved = JSON.parse((globalThis as any).__sessions) as SavedAccountSession[]
    expect(saved[0]).toMatchObject({ userId: 7, username: 'alice', roles: ['USER'], accessToken: 'jwt', lastRoute: '' })
  })

  it('switches to an admin snapshot and removes only a rejected snapshot', async () => {
    const admin: SavedAccountSession = { userId: 9, username: 'admin', roles: ['ADMIN'], accessToken: 'admin-jwt', lastRoute: '/admin', updatedAt: '2026-01-01' }
    const rejected: SavedAccountSession = { userId: 10, username: 'bad', roles: ['USER'], accessToken: 'bad-jwt', lastRoute: '/', updatedAt: '2026-01-02' }
    ;(globalThis as any).__sessions = JSON.stringify([admin, rejected])
    vi.spyOn(authApi, 'me')
      .mockResolvedValueOnce({ userId: 9, username: 'admin', roles: ['ADMIN'] })
      .mockRejectedValueOnce(new Error('expired'))
    const store = useAuthStore()
    await store.switchSession(admin)
    expect(store.accessToken).toBe('admin-jwt')
    expect(store.username).toBe('admin')
    expect(store.roles).toEqual(['ADMIN'])
    await expect(store.switchSession(rejected)).rejects.toThrow('expired')
    expect(store.listSavedSessions().map((item) => item.userId)).toEqual([9])
  })
})
