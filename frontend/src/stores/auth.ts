import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import * as authApi from '../api/auth'
import {
  readSavedSessions,
  removeSavedSession as removeStoredSession,
  upsertSavedSession,
  writeSavedSessions
} from '../features/accountSwitch/accountSessionStore'
import { isAccountSwitchEnabled } from '../features/accountSwitch/accountSwitchConfig'
import type { SavedAccountSession } from '../features/accountSwitch/accountSwitchTypes'

const TOKEN_KEY = 'agromall.access-token'

function readToken() {
  return typeof localStorage === 'undefined' ? '' : (localStorage.getItem(TOKEN_KEY) ?? '')
}

function writeToken(token: string) {
  if (typeof localStorage !== 'undefined') {
    localStorage.setItem(TOKEN_KEY, token)
  }
}

function removeToken() {
  if (typeof localStorage !== 'undefined') {
    localStorage.removeItem(TOKEN_KEY)
  }
}

export const useAuthStore = defineStore('auth', () => {
  const accessToken = ref(readToken())
  const userId = ref<number | null>(null)
  const username = ref('')
  const roles = ref<string[]>([])
  const isSwitchingSession = ref(false)
  const isLoggedIn = computed(() => Boolean(accessToken.value))

  async function login(credentials: authApi.LoginPayload) {
    const session = await authApi.login(credentials)
    accessToken.value = session.accessToken
    userId.value = null
    username.value = ''
    roles.value = []
    writeToken(session.accessToken)
  }

  async function loadCurrentUser() {
    const tokenAtRequest = accessToken.value
    const user = await authApi.me()
    if (tokenAtRequest !== accessToken.value) return user
    userId.value = user.userId
    username.value = user.username
    roles.value = user.roles
    if (isAccountSwitchEnabled() && tokenAtRequest) {
      upsertSavedSession({
        userId: user.userId,
        username: user.username,
        roles: user.roles,
        accessToken: tokenAtRequest,
        lastRoute: '',
        updatedAt: new Date().toISOString()
      })
    }
    return user
  }

  function saveCurrentSession(lastRoute = ''): void {
    if (isSwitchingSession.value || !isAccountSwitchEnabled() || !accessToken.value || userId.value === null || !username.value) return
    upsertSavedSession({
      userId: userId.value,
      username: username.value,
      roles: [...roles.value],
      accessToken: accessToken.value,
      lastRoute,
      updatedAt: new Date().toISOString()
    })
  }

  function listSavedSessions() {
    return isAccountSwitchEnabled() ? readSavedSessions() : []
  }

  async function switchSession(session: SavedAccountSession): Promise<authApi.CurrentUser> {
    if (!isAccountSwitchEnabled()) throw new Error('账号切换未启用')
    if (isSwitchingSession.value) throw new Error('账号切换进行中')
    const previousToken = accessToken.value
    const previousUserId = userId.value
    const previousUsername = username.value
    const previousRoles = roles.value
    isSwitchingSession.value = true
    try {
      accessToken.value = session.accessToken
      writeToken(session.accessToken)
      const user = await authApi.me()
      if (user.userId !== session.userId) throw new Error('切换账号身份不匹配')
      userId.value = user.userId
      username.value = user.username
      roles.value = user.roles
      upsertSavedSession({ ...session, username: user.username, roles: user.roles, updatedAt: new Date().toISOString() })
      return user
    } catch (error) {
      removeStoredSession(session.userId)
      accessToken.value = previousToken
      userId.value = previousUserId
      username.value = previousUsername
      roles.value = previousRoles
      if (previousToken) writeToken(previousToken)
      else removeToken()
      throw error
    } finally {
      isSwitchingSession.value = false
    }
  }

  function removeSavedSession(userId: number): void {
    if (isAccountSwitchEnabled()) removeStoredSession(userId)
  }

  function clearSavedSessions(): void {
    if (isAccountSwitchEnabled()) writeSavedSessions([])
  }

  function clearSession() {
    accessToken.value = ''
    userId.value = null
    username.value = ''
    roles.value = []
    removeToken()
  }

  return {
    accessToken, userId, username, roles, isSwitchingSession, isLoggedIn, login, loadCurrentUser, saveCurrentSession,
    listSavedSessions, switchSession, removeSavedSession, clearSavedSessions, clearSession
  }
})
