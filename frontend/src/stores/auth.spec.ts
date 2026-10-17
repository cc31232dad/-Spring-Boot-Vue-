import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import * as authApi from '../api/auth'
import { useAuthStore } from './auth'
import { ACCOUNT_SWITCH_STORAGE_KEY, SavedAccountSession } from '../features/accountSwitch/accountSwitchTypes'
import * as accountSwitchConfig from '../features/accountSwitch/accountSwitchConfig'

describe('auth store', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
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
    store.userId = 7

    store.clearSession()

    expect(store.accessToken).toBe('')
    expect(store.userId).toBeNull()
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

  it('saves synchronously from the already verified identity without calling /auth/me', async () => {
    const me = vi.spyOn(authApi, 'me').mockResolvedValue({ userId: 7, username: 'alice', roles: ['USER'] })
    vi.spyOn(authApi, 'login').mockResolvedValue({ accessToken: 'jwt', tokenType: 'Bearer' })
    const store = useAuthStore()
    await store.login({ username: 'alice', password: 'Passw0rd!' })
    await store.loadCurrentUser()

    const result = store.saveCurrentSession('/orders')

    expect(result).toBeUndefined()
    expect(me).toHaveBeenCalledTimes(1)
    expect(store.listSavedSessions()[0]).toMatchObject({ userId: 7, lastRoute: '/orders' })
  })

  it('does not persist a stale loadCurrentUser response after the token changes', async () => {
    vi.spyOn(authApi, 'login').mockResolvedValue({ accessToken: 'jwt', tokenType: 'Bearer' })
    let resolveMe!: (user: authApi.CurrentUser) => void
    vi.spyOn(authApi, 'me').mockReturnValue(new Promise((resolve) => { resolveMe = resolve }))
    const store = useAuthStore()
    await store.login({ username: 'alice', password: 'Passw0rd!' })
    const pending = store.loadCurrentUser()

    store.accessToken = 'new-jwt'
    localStorage.setItem('agromall.access-token', 'new-jwt')
    resolveMe({ userId: 7, username: 'alice', roles: ['USER'] })
    await pending

    expect(store.listSavedSessions()).toEqual([])
  })

  it('restores the full previous identity and removes only a mismatched target snapshot', async () => {
    const target: SavedAccountSession = { userId: 9, username: 'admin', roles: ['ADMIN'], accessToken: 'admin-jwt', lastRoute: '/admin', updatedAt: '2026-01-01' }
    const other: SavedAccountSession = { userId: 10, username: 'other', roles: ['USER'], accessToken: 'other-jwt', lastRoute: '/', updatedAt: '2026-01-02' }
    ;(globalThis as any).__sessions = JSON.stringify([target, other])
    vi.spyOn(authApi, 'login').mockResolvedValue({ accessToken: 'current-jwt', tokenType: 'Bearer' })
    vi.spyOn(authApi, 'me').mockResolvedValue({ userId: 7, username: 'alice', roles: ['USER'] })
    const store = useAuthStore()
    await store.login({ username: 'alice', password: 'Passw0rd!' })
    await store.loadCurrentUser()

    vi.mocked(authApi.me).mockResolvedValueOnce({ userId: 99, username: 'wrong', roles: ['ADMIN'] })
    await expect(store.switchSession(target)).rejects.toThrow(/身份不匹配/)

    expect(store.accessToken).toBe('current-jwt')
    expect(localStorage.getItem('agromall.access-token')).toBe('current-jwt')
    expect(store.username).toBe('alice')
    expect(store.roles).toEqual(['USER'])
    expect(store.userId).toBe(7)
    expect(store.listSavedSessions().map((item) => item.userId)).toEqual(expect.arrayContaining([7, 10]))
    expect(store.listSavedSessions()).toHaveLength(2)
  })

  it('does not save a mixed identity while a session switch is verifying', async () => {
    const target: SavedAccountSession = { userId: 9, username: 'admin', roles: ['ADMIN'], accessToken: 'admin-jwt', lastRoute: '/admin', updatedAt: '2026-01-01' }
    let resolveSwitch!: (user: authApi.CurrentUser) => void
    vi.spyOn(authApi, 'login').mockResolvedValue({ accessToken: 'current-jwt', tokenType: 'Bearer' })
    vi.spyOn(authApi, 'me')
      .mockResolvedValueOnce({ userId: 7, username: 'alice', roles: ['USER'] })
      .mockReturnValueOnce(new Promise((resolve) => { resolveSwitch = resolve }))
    const store = useAuthStore()
    await store.login({ username: 'alice', password: 'Passw0rd!' })
    await store.loadCurrentUser()

    const switching = store.switchSession(target)
    await Promise.resolve()
    store.saveCurrentSession('/mixed')
    expect(store.listSavedSessions().map((item) => item.userId)).toEqual([7])
    expect(store.listSavedSessions()[0]).toMatchObject({ userId: 7, accessToken: 'current-jwt', lastRoute: '' })

    resolveSwitch({ userId: 9, username: 'admin', roles: ['ADMIN'] })
    await switching
  })

  it('rejects a concurrent switch without changing state while the first switch completes', async () => {
    const first: SavedAccountSession = { userId: 9, username: 'admin', roles: ['ADMIN'], accessToken: 'admin-jwt', lastRoute: '/admin', updatedAt: '2026-01-01' }
    const second: SavedAccountSession = { userId: 10, username: 'other', roles: ['USER'], accessToken: 'other-jwt', lastRoute: '/', updatedAt: '2026-01-02' }
    let resolveFirst!: (user: authApi.CurrentUser) => void
    vi.spyOn(authApi, 'login').mockResolvedValue({ accessToken: 'current-jwt', tokenType: 'Bearer' })
    const me = vi.spyOn(authApi, 'me')
      .mockResolvedValueOnce({ userId: 7, username: 'alice', roles: ['USER'] })
      .mockReturnValueOnce(new Promise((resolve) => { resolveFirst = resolve }))
    const store = useAuthStore()
    await store.login({ username: 'alice', password: 'Passw0rd!' })
    await store.loadCurrentUser()

    const firstSwitch = store.switchSession(first)
    await expect(store.switchSession(second)).rejects.toThrow(/进行中/)
    expect(store.accessToken).toBe('admin-jwt')
    expect(store.userId).toBe(7)
    expect(me).toHaveBeenCalledTimes(2)

    resolveFirst({ userId: 9, username: 'admin', roles: ['ADMIN'] })
    await firstSwitch
    expect(store.accessToken).toBe('admin-jwt')
    expect(store.userId).toBe(9)
    expect(store.username).toBe('admin')
    expect(store.roles).toEqual(['ADMIN'])
  })

  it('disables all account switch persistence and switching when the feature is gated', async () => {
    vi.spyOn(accountSwitchConfig, 'isAccountSwitchEnabled').mockReturnValue(false)
    vi.spyOn(authApi, 'login').mockResolvedValue({ accessToken: 'jwt', tokenType: 'Bearer' })
    vi.spyOn(authApi, 'me').mockResolvedValue({ userId: 7, username: 'alice', roles: ['USER'] })
    const store = useAuthStore()
    await store.login({ username: 'alice', password: 'Passw0rd!' })
    await store.loadCurrentUser()
    store.saveCurrentSession('/orders')
    expect(store.listSavedSessions()).toEqual([])

    const target: SavedAccountSession = { userId: 9, username: 'admin', roles: ['ADMIN'], accessToken: 'admin-jwt', lastRoute: '/admin', updatedAt: '2026-01-01' }
    expect(() => store.removeSavedSession(9)).not.toThrow()
    expect(() => store.clearSavedSessions()).not.toThrow()
    await expect(store.switchSession(target)).rejects.toThrow(/未启用/)
    expect(store.accessToken).toBe('jwt')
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
