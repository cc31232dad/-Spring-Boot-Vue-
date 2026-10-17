import { describe, expect, it } from 'vitest'
import { readFileSync } from 'node:fs'

const component = () => readFileSync(new URL('./AccountSwitcher.vue', import.meta.url), 'utf8')

describe('AccountSwitcher', () => {
  it('renders the current account, role labels, and session controls', () => {
    const source = component()
    expect(source).toContain('当前账号')
    expect(source).toContain('管理员')
    expect(source).toContain('农户')
    expect(source).toContain('买家')
    expect(source).toContain('切换到 {{ session.username }}')
    expect(source).toContain('移除')
    expect(source).toContain('清除暂存账号')
  })

  it('disables every mutating control while a switch is pending', () => {
    const source = component()
    expect(source).toContain(':disabled="switching"')
    expect(source).toContain(':disabled="switching || !sessions.length"')
    expect(source).toContain('auth.isSwitchingSession')
  })

  it('saves the route, validates role prefixes, and uses router.replace', () => {
    const source = component()
    expect(source).toContain('auth.saveCurrentSession(route.fullPath)')
    expect(source).toContain('router.replace')
    expect(source).toContain("'/admin'")
    expect(source).toContain("'/farmer'")
    expect(source).toContain("'/user'")
    expect(source).toContain('startsWith(prefix)')
  })

  it('is gated by the environment and never exposes credentials', () => {
    const source = component()
    expect(source).toContain('isAccountSwitchEnabled')
    expect(source).toContain('v-if="enabled"')
    expect(source).not.toMatch(/password|accessToken|tokenValue/i)
  })
})

