import {
  ACCOUNT_SWITCH_MAX_SESSIONS,
  ACCOUNT_SWITCH_STORAGE_KEY,
  SavedAccountSession
} from './accountSwitchTypes'

function isSavedAccountSession(value: unknown): value is SavedAccountSession {
  if (!value || typeof value !== 'object') return false
  const item = value as Partial<SavedAccountSession>
  const userId = item.userId
  return typeof userId === 'number' && Number.isInteger(userId) && userId > 0 &&
    typeof item.username === 'string' && item.username.length > 0 &&
    typeof item.accessToken === 'string' && item.accessToken.length > 0 &&
    typeof item.lastRoute === 'string' && typeof item.updatedAt === 'string' &&
    item.updatedAt.length > 0 && Array.isArray(item.roles) &&
    item.roles.every((role) => typeof role === 'string')
}

function storage(): Storage | undefined {
  try {
    return typeof sessionStorage === 'undefined' ? undefined : sessionStorage
  } catch {
    return undefined
  }
}

function normalize(sessions: unknown): SavedAccountSession[] {
  if (!Array.isArray(sessions)) return []
  const byUser = new Map<number, SavedAccountSession>()
  for (const item of sessions) {
    if (isSavedAccountSession(item)) byUser.set(item.userId, item)
  }
  return [...byUser.values()]
    .sort((a, b) => b.updatedAt.localeCompare(a.updatedAt))
    .slice(0, ACCOUNT_SWITCH_MAX_SESSIONS)
}

export function readSavedSessions(): SavedAccountSession[] {
  const store = storage()
  if (!store) return []
  try {
    const raw = store.getItem(ACCOUNT_SWITCH_STORAGE_KEY)
    return raw ? normalize(JSON.parse(raw)) : []
  } catch {
    return []
  }
}

export function writeSavedSessions(sessions: SavedAccountSession[]): void {
  const store = storage()
  if (!store) return
  try {
    store.setItem(ACCOUNT_SWITCH_STORAGE_KEY, JSON.stringify(normalize(sessions)))
  } catch {
    // Storage quota and access errors must not break authentication.
  }
}

export function upsertSavedSession(session: SavedAccountSession): SavedAccountSession[] {
  const sessions = readSavedSessions().filter((item) => item.userId !== session.userId)
  sessions.push(session)
  const result = normalize(sessions)
  writeSavedSessions(result)
  return result
}

export function removeSavedSession(userId: number): SavedAccountSession[] {
  const result = readSavedSessions().filter((session) => session.userId !== userId)
  writeSavedSessions(result)
  return result
}
