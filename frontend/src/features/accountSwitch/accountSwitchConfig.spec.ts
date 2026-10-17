import { afterEach, describe, expect, it, vi } from 'vitest'
import { isAccountSwitchEnabled } from './accountSwitchConfig'
import { ACCOUNT_SWITCH_MAX_SESSIONS, ACCOUNT_SWITCH_STORAGE_KEY } from './accountSwitchTypes'

describe('account switch environment gate', () => {
  afterEach(() => vi.unstubAllEnvs())

  it('enables development and test modes by default', () => {
    expect(isAccountSwitchEnabled({ mode: 'development' })).toBe(true)
    expect(isAccountSwitchEnabled({ mode: 'test' })).toBe(true)
  })

  it('always hides the feature in production', () => {
    expect(isAccountSwitchEnabled({ mode: 'production' })).toBe(false)
    expect(isAccountSwitchEnabled({ mode: 'production', flag: 'true' })).toBe(false)
  })

  it('honors an explicit false flag while allowing true', () => {
    expect(isAccountSwitchEnabled({ mode: 'development', flag: 'false' })).toBe(false)
    expect(isAccountSwitchEnabled({ mode: 'development', flag: 'true' })).toBe(true)
  })

  it('reads VITE_ENABLE_ACCOUNT_SWITCH when no input override is provided', () => {
    vi.stubEnv('MODE', 'development')
    vi.stubEnv('VITE_ENABLE_ACCOUNT_SWITCH', 'false')
    expect(isAccountSwitchEnabled()).toBe(false)
    vi.stubEnv('VITE_ENABLE_ACCOUNT_SWITCH', 'true')
    expect(isAccountSwitchEnabled()).toBe(true)
  })

  it('exports stable storage key and session limit', () => {
    expect(ACCOUNT_SWITCH_STORAGE_KEY).toBe('agromall.account-switch.sessions')
    expect(ACCOUNT_SWITCH_MAX_SESSIONS).toBe(10)
  })
})
