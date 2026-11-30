import { beforeEach, describe, expect, it, vi } from 'vitest'
import http from './http'
import { acceptProcurement, getPlatformFunds } from './platform'
import * as platform from './platform'

vi.mock('./http', () => ({ default: { get: vi.fn(), patch: vi.fn(), post: vi.fn() } }))

describe('platform api', () => {
  beforeEach(() => vi.clearAllMocks())
  it('loads only the current farmer procurement list', async () => {
    expect(typeof platform.listFarmerProcurements).toBe('function')
    vi.mocked(http.get).mockResolvedValue({ data: { data: [{ id: 7 }] } } as never)
    expect(await platform.listFarmerProcurements()).toEqual([{ id: 7 }])
    expect(http.get).toHaveBeenCalledWith('/farmer/procurements')
  })

  it('rejects delivery with a reason and confirms returned goods through scoped endpoints', async () => {
    expect(typeof platform.rejectProcurementReceipt).toBe('function')
    expect(typeof platform.confirmProcurementReturn).toBe('function')
    vi.mocked(http.patch).mockResolvedValue({ data: { data: { id: 7 } } } as never)
    await platform.rejectProcurementReceipt(7, '品质不符')
    expect(http.patch).toHaveBeenCalledWith('/admin/procurements/7/reject-receipt', { reason: '品质不符' })
    await platform.confirmProcurementReturn(7)
    expect(http.patch).toHaveBeenCalledWith('/farmer/procurements/7/confirm-return')
  })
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
