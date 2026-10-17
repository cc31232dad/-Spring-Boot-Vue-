export interface AccountSwitchConfigInput {
  mode: string
  flag?: string
}

export function isAccountSwitchEnabled(input: AccountSwitchConfigInput = {
  mode: import.meta.env.MODE,
  flag: import.meta.env.VITE_ENABLE_ACCOUNT_SWITCH
}): boolean {
  if (input.mode === 'production') return false
  return input.flag !== 'false'
}
