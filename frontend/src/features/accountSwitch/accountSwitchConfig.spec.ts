import { describe, expect, it } from 'vitest'
import { isAccountSwitchEnabled } from './accountSwitchConfig'
import { ACCOUNT_SWITCH_MAX_SESSIONS, ACCOUNT_SWITCH_STORAGE_KEY } from './accountSwitchTypes'

describe('account switch environment gate', () => {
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

  it('exports stable storage key and session limit', () => {
    expect(ACCOUNT_SWITCH_STORAGE_KEY).toBe('agromall.account-switch.sessions')
    expect(ACCOUNT_SWITCH_MAX_SESSIONS).toBe(10)
  })
})

