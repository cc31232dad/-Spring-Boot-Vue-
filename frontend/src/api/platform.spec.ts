import { describe, expect, it, vi } from 'vitest'
import http from './http'
import { acceptProcurement, getPlatformFunds } from './platform'

vi.mock('./http', () => ({ default: { get: vi.fn(), patch: vi.fn(), post: vi.fn() } }))

describe('platform api', () => {
  it('accepts the farmer procurement through the scoped endpoint', async () => {
    vi.mocked(http.patch).mockResolvedValue({ data: { data: { id: 7, status: 'ACCEPTED' } } } as never)
    await acceptProcurement(7)
    expect(http.patch).toHaveBeenCalledWith('/farmer/procurements/7/accept')
  })

  it('loads the platform fund account', async () => {
    vi.mocked(http.get).mockResolvedValue({ data: { data: { balance: 10 } } } as never)
    await getPlatformFunds()
    expect(http.get).toHaveBeenCalledWith('/admin/platform/funds')
  })
})
