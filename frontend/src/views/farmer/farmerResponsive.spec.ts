import { describe, expect, it } from 'vitest'
import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'

describe('farmer product form responsive layout', () => {
  it('forces the workspace product form into one column on narrow screens', () => {
    const source = readFileSync(resolve(process.cwd(), 'src/styles.css'), 'utf8')
    expect(source).toContain('@media (max-width: 760px)')
    expect(source).toContain('.workspace-main .farmer-form-page .form-shell { grid-template-columns: 1fr;')
  })
})
