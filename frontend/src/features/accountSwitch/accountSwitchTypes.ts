export const ACCOUNT_SWITCH_STORAGE_KEY = 'agromall.account-switch.sessions'
export const ACCOUNT_SWITCH_MAX_SESSIONS = 10

export interface SavedAccountSession {
  userId: number
  username: string
  roles: string[]
  accessToken: string
  lastRoute: string
  updatedAt: string
}

