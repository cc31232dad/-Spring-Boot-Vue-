import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import http from './http'
import { useAuthStore } from '../stores/auth'

describe('http authentication interceptor', () => {
  beforeEach(() => setActivePinia(createPinia()))

  it('rejects a switching 401 without clearing the session', async () => {
    const auth = useAuthStore()
    auth.isSwitchingSession = true
    auth.accessToken = 'target-token'
    const clearSession = vi.spyOn(auth, 'clearSession')
    const handler = (http.interceptors.response as unknown as { handlers: Array<{ rejected: (error: unknown) => Promise<never> }> }).handlers[0].rejected
    const error = { response: { status: 401 } }

    await expect(handler(error)).rejects.toBe(error)
    expect(clearSession).not.toHaveBeenCalled()
  })
})
