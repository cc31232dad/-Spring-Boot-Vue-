import { describe, expect, it, vi } from 'vitest'
import { readFileSync } from 'node:fs'

const modules = import.meta.glob('./confirmation.ts', { eager: true })
const factory = () => {
  const module = modules['./confirmation.ts'] as { createConfirmation?: () => { message: { value: string | null }; request: (message: string) => Promise<boolean>; settle: (confirmed: boolean) => void } } | undefined
  expect(typeof module?.createConfirmation).toBe('function')
  return module!.createConfirmation!()
}

describe('page confirmation', () => {
  it('waits for a choice and cancels without running the operation', async () => {
    const confirmation = factory()
    const operation = vi.fn()
    const action = (async () => { if (await confirmation.request('取消订单？')) operation() })()
    expect(confirmation.message.value).toBe('取消订单？')
    expect(operation).not.toHaveBeenCalled()
    confirmation.settle(false)
    await action
    expect(operation).not.toHaveBeenCalled()
    expect(confirmation.message.value).toBeNull()
  })

  it('confirms once, ignores duplicate requests and can be reused', async () => {
    const confirmation = factory()
    const operation = vi.fn()
    const action = (async () => { if (await confirmation.request('发货？')) operation() })()
    expect(await confirmation.request('重复发货？')).toBe(false)
    expect(confirmation.message.value).toBe('发货？')
    confirmation.settle(true)
    confirmation.settle(true)
    await action
    expect(operation).toHaveBeenCalledTimes(1)
    const next = confirmation.request('下一个操作？')
    confirmation.settle(false)
    expect(await next).toBe(false)
  })

  it('wires all six pages to modal confirmation with Escape and disposal cancellation', () => {
    factory()
    const component = readFileSync(new URL('./ConfirmationDialog.vue', import.meta.url), 'utf8')
    expect(component).toContain('showModal()')
    expect(component).toContain('@cancel.prevent="emit(\'decision\', false)"')
    expect(component).toContain('autofocus')
    expect(component).toContain('aria-labelledby')
    const state = readFileSync(new URL('./confirmation.ts', import.meta.url), 'utf8')
    expect(state).toContain('onUnmounted(() => confirmation.settle(false))')
    for (const page of ['admin/AdminProcurementsView.vue', 'farmer/FarmerProcurementsView.vue', 'admin/AdminPlatformOrdersView.vue', 'admin/AdminSeckillView.vue', 'OrderDetailView.vue', 'user/UserOrdersView.vue']) {
      const source = readFileSync(new URL(`../views/${page}`, import.meta.url), 'utf8')
      expect(source).toContain('<ConfirmationDialog')
      expect(source).toContain('await confirmation.request(')
      expect(source).not.toMatch(/\bconfirm\(/)
    }
  })
})
