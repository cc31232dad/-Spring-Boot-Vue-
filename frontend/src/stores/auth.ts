import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import * as authApi from '../api/auth'
import { useCartStore } from './cart'
import { useOrderStore } from './orders'
import { useUserCenterStore } from './userCenter'

const TOKEN_KEY = 'agromall.access-token'

function readToken() {
  if (typeof localStorage === 'undefined') return ''
  return localStorage.getItem(TOKEN_KEY) ?? (typeof sessionStorage === 'undefined' ? '' : sessionStorage.getItem(TOKEN_KEY) ?? '')
}

function writeToken(token: string, rememberMe: boolean) {
  if (typeof localStorage === 'undefined') return
  localStorage.removeItem(TOKEN_KEY)
  if (typeof sessionStorage !== 'undefined') sessionStorage.removeItem(TOKEN_KEY)
  const storage = rememberMe || typeof sessionStorage === 'undefined' ? localStorage : sessionStorage
  storage.setItem(TOKEN_KEY, token)
}

function removeToken() {
  if (typeof localStorage !== 'undefined') localStorage.removeItem(TOKEN_KEY)
  if (typeof sessionStorage !== 'undefined') sessionStorage.removeItem(TOKEN_KEY)
}

export const useAuthStore = defineStore('auth', () => {
  const accessToken = ref(readToken())
  const username = ref('')
  const roles = ref<string[]>([])
  const isLoggedIn = computed(() => Boolean(accessToken.value))

  function resetAccountData() {
    useUserCenterStore().reset()
    useCartStore().reset()
    useOrderStore().reset()
  }

  async function login(credentials: authApi.LoginPayload) {
    const session = await authApi.login(credentials)
    resetAccountData()
    accessToken.value = session.accessToken
    writeToken(session.accessToken, credentials.rememberMe === true)
  }

  async function loadCurrentUser() {
    const user = await authApi.me()
    username.value = user.username
    roles.value = user.roles
    return user
  }

  function clearSession() {
    accessToken.value = ''
    username.value = ''
    roles.value = []
    removeToken()
    resetAccountData()
  }

  return { accessToken, username, roles, isLoggedIn, login, loadCurrentUser, clearSession }
})
