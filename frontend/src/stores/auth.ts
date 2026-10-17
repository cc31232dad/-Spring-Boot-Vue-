import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import * as authApi from '../api/auth'
import {
  readSavedSessions,
  removeSavedSession as removeStoredSession,
  upsertSavedSession,
  writeSavedSessions
} from '../features/accountSwitch/accountSessionStore'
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
  const username = ref('')
  const roles = ref<string[]>([])
  const isLoggedIn = computed(() => Boolean(accessToken.value))

  async function login(credentials: authApi.LoginPayload) {
    const session = await authApi.login(credentials)
    accessToken.value = session.accessToken
    writeToken(session.accessToken)
  }

  async function loadCurrentUser() {
    const user = await authApi.me()
    username.value = user.username
    roles.value = user.roles
    if (accessToken.value) {
      upsertSavedSession({
        userId: user.userId,
        username: user.username,
        roles: user.roles,
        accessToken: accessToken.value,
        lastRoute: '',
        updatedAt: new Date().toISOString()
      })
    }
    return user
  }

  async function saveCurrentSession(lastRoute = ''): Promise<void> {
    const user = await authApi.me()
    username.value = user.username
    roles.value = user.roles
    if (accessToken.value) {
      upsertSavedSession({
        userId: user.userId,
        username: user.username,
        roles: user.roles,
        accessToken: accessToken.value,
        lastRoute,
        updatedAt: new Date().toISOString()
      })
    }
  }

  function listSavedSessions() {
    return readSavedSessions()
  }

  async function switchSession(session: SavedAccountSession): Promise<authApi.CurrentUser> {
    const previousToken = accessToken.value
    const previousUsername = username.value
    const previousRoles = roles.value
    accessToken.value = session.accessToken
    writeToken(session.accessToken)
    try {
      const user = await authApi.me()
      username.value = user.username
      roles.value = user.roles
      upsertSavedSession({ ...session, username: user.username, roles: user.roles, updatedAt: new Date().toISOString() })
      return user
    } catch (error) {
      removeStoredSession(session.userId)
      accessToken.value = previousToken
      username.value = previousUsername
      roles.value = previousRoles
      if (previousToken) writeToken(previousToken)
      else removeToken()
      throw error
    }
  }

  function removeSavedSession(userId: number): void {
    removeStoredSession(userId)
  }

  function clearSavedSessions(): void {
    writeSavedSessions([])
  }

  function clearSession() {
    accessToken.value = ''
    username.value = ''
    roles.value = []
    removeToken()
  }

  return {
    accessToken, username, roles, isLoggedIn, login, loadCurrentUser, saveCurrentSession,
    listSavedSessions, switchSession, removeSavedSession, clearSavedSessions, clearSession
  }
})
