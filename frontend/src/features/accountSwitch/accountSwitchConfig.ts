export interface AccountSwitchConfigInput {
  mode: string
  flag?: string
}

export function isAccountSwitchEnabled(input: AccountSwitchConfigInput = { mode: import.meta.env.MODE }): boolean {
  if (input.mode === 'production') return false
  return input.flag !== 'false'
}
