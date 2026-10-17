<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '../stores/auth'
import { isAccountSwitchEnabled } from '../features/accountSwitch/accountSwitchConfig'
import type { SavedAccountSession } from '../features/accountSwitch/accountSwitchTypes'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()
const enabled = isAccountSwitchEnabled()
const sessions = ref<SavedAccountSession[]>(enabled ? auth.listSavedSessions() : [])
const pendingUserId = ref<number | null>(null)
const error = ref('')
const switching = computed(() => auth.isSwitchingSession || pendingUserId.value !== null)
const roleLabels: Record<string, string> = { ADMIN: '管理员', FARMER: '农户', USER: '买家' }
const currentRoleLabels = computed(() => auth.roles.map(role => roleLabels[role] ?? role).filter(Boolean))

function refreshSessions() { sessions.value = enabled ? auth.listSavedSessions() : [] }
function roleTarget(roles: string[]) {
  if (roles.includes('ADMIN')) return { prefix: '/admin', base: '/admin' }
  if (roles.includes('FARMER')) return { prefix: '/farmer', base: '/farmer' }
  return { prefix: '/user', base: '/user' }
}
function isAllowedRoute(lastRoute: string, prefix: string) {
  return lastRoute.startsWith(prefix) && (lastRoute.length === prefix.length || lastRoute[prefix.length] === '/')
}

async function switchTo(session: SavedAccountSession) {
  if (switching.value) return
  error.value = ''
  pendingUserId.value = session.userId
  try {
    auth.saveCurrentSession(route.fullPath)
    const user = await auth.switchSession(session)
    refreshSessions()
    const targetRole = roleTarget(user.roles)
    const lastRoute = session.lastRoute
    const target = lastRoute && isAllowedRoute(lastRoute, targetRole.prefix) ? lastRoute : targetRole.base
    await router.replace(target)
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '切换账号失败，请稍后重试。'
    refreshSessions()
  } finally { pendingUserId.value = null }
}
function remove(userId: number) { if (switching.value) return; auth.removeSavedSession(userId); refreshSessions() }
function clearAll() { if (switching.value || !sessions.value.length) return; auth.clearSavedSessions(); refreshSessions() }
</script>

<template>
  <aside v-if="enabled" class="account-switcher" aria-label="暂存账号切换">
    <div class="account-switcher-heading"><div><p class="account-switcher-eyebrow">账号切换</p><h2>当前账号</h2></div><span class="account-switcher-current" :title="auth.username || '未登录'">{{ auth.username || '未登录' }}</span></div>
    <p v-if="currentRoleLabels.length" class="account-switcher-roles">{{ currentRoleLabels.join(' · ') }}</p>
    <p v-if="error" class="account-switcher-error" role="alert">{{ error }}</p>
    <div class="account-switcher-list" aria-live="polite">
      <article v-for="session in sessions" :key="session.userId" class="account-switcher-session"><div class="account-switcher-session-info"><strong :title="session.username">{{ session.username }}</strong><span>{{ session.roles.map(role => roleLabels[role] ?? role).join(' · ') }}</span></div><div class="account-switcher-actions"><button type="button" :disabled="switching" @click="switchTo(session)">切换到 {{ session.username }}</button><button type="button" :disabled="switching" @click="remove(session.userId)">移除</button></div></article>
      <p v-if="!sessions.length" class="account-switcher-empty">暂无暂存账号</p>
    </div>
    <button type="button" class="account-switcher-clear" :disabled="switching || !sessions.length" @click="clearAll">清除暂存账号</button>
  </aside>
</template>
