import { describe, expect, it } from 'vitest'
import router from './index'
import { hasRequiredRole } from './roleAccess'
import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'

describe('role workspace route contracts', () => {
  it('lets SUPER_ADMIN enter admin routes without requiring a second role', () => {
    expect(hasRequiredRole(['SUPER_ADMIN'], 'ADMIN')).toBe(true)
    expect(hasRequiredRole(['SUPER_ADMIN'], 'SUPER_ADMIN')).toBe(true)
    expect(hasRequiredRole(['USER'], 'ADMIN')).toBe(false)
  })

  it('keeps farmer and admin routes nested under role-protected roots', () => {
    const source = readFileSync(resolve(process.cwd(), 'src/router/index.ts'), 'utf8')
    expect(source).toContain("path: '/farmer', component: FarmerLayout, meta: { requiresAuth: true, requiredRole: 'FARMER' }")
    expect(source).toContain("path: '/admin', component: AdminLayout, meta: { requiresAuth: true, requiredRole: 'ADMIN' }")
    for (const name of ['farmer-dashboard', 'farmer-products', 'farmer-product-new', 'farmer-product-edit', 'farmer-orders', 'admin-dashboard', 'admin-products', 'admin-farmers', 'admin-orders']) {
      expect(source).toContain(`name: '${name}'`)
    }
    expect(router.getRoutes().some((route) => route.name === 'farmer-dashboard')).toBe(true)
  })

  it('uses an exact-only active class for both workspace dashboard links', () => {
    const sources = [
      readFileSync(resolve(process.cwd(), 'src/views/admin/AdminLayout.vue'), 'utf8'),
      readFileSync(resolve(process.cwd(), 'src/views/farmer/FarmerLayout.vue'), 'utf8')
    ]

    for (const source of sources) {
      expect(source).not.toContain('active-class="workspace-dashboard-link-active"')
      expect(source).toContain('exact-active-class="workspace-dashboard-link-exact-active"')
      expect(source).toContain('class="workspace-dashboard-link"')
    }
  })
})
