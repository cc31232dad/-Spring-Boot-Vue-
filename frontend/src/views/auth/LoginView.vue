<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { errorMessage, forgotPassword, resetPassword } from '../../api/auth'
import { useAuthStore } from '../../stores/auth'
import { resolvePostLoginRoute } from './loginNavigation'
const router = useRouter()
const route = useRoute()
const auth = useAuthStore()
const mode = ref<'buyer' | 'farmer' | 'admin'>('buyer')
const form = reactive({ username: '', password: '', rememberMe: false })
const error = ref('')
const submitting = ref(false)
const showRecovery = ref(false)
const recovering = ref(false)
const recoveryMessage = ref('')
const recovery = reactive({ identifier: '', token: '', newPassword: '', confirmPassword: '' })
const labels = {
  buyer: { placeholder: '手机号或用户名', hint: '使用手机号或用户名登录，新用户请先注册。' },
  farmer: { placeholder: '注册时的手机号', hint: '农户账号需审核通过后方可登录，请使用注册时的手机号。' },
  admin: { placeholder: '管理员账号', hint: '仅内部使用，请使用管理员账号登录。' }
}
async function submit() {
  error.value = ''
  submitting.value = true
  try {
    await auth.login({ ...form, role: mode.value === 'buyer' ? 'USER' : mode.value === 'farmer' ? 'FARMER' : 'ADMIN' })
    const user = await auth.loadCurrentUser()
    await router.replace(resolvePostLoginRoute(user.roles, typeof route.query.redirect === 'string' ? route.query.redirect : undefined))
  } catch (e) {
    error.value = errorMessage(e)
  } finally {
    submitting.value = false
  }
}
async function requestReset() {
  if (!recovery.identifier.trim()) { error.value = '请输入需要找回的账号或手机号。'; return }
  recovering.value = true
  error.value = ''
  try {
    const result = await forgotPassword(recovery.identifier.trim())
    recovery.token = result.resetToken ?? ''
    recoveryMessage.value = result.resetToken ? '开发环境重置凭证已生成并自动填入，有效期 15 分钟。' : result.message
  } catch (e) {
    error.value = errorMessage(e)
  } finally {
    recovering.value = false
  }
}
async function completeReset() {
  error.value = ''
  if (!/^(?=.*[A-Za-z])(?=.*\d).{8,72}$/.test(recovery.newPassword)) {
    error.value = '新密码需为 8–72 位，并同时包含字母和数字。'
    return
  }
  if (recovery.newPassword !== recovery.confirmPassword) { error.value = '两次输入的新密码不一致。'; return }
  recovering.value = true
  try {
    await resetPassword(recovery.token.trim(), recovery.newPassword)
    form.username = recovery.identifier.trim()
    form.password = ''
    showRecovery.value = false
    recoveryMessage.value = '密码已重置，旧登录状态已全部失效，请使用新密码登录。'
  } catch (e) {
    error.value = errorMessage(e)
  } finally {
    recovering.value = false
  }
}
</script>
<template>
  <main class="auth-page"><section class="auth-card" aria-labelledby="login-title">
    <p class="eyebrow">田间好物 · 直连校园</p><h1 id="login-title">回到助农商城</h1><p class="intro">登录后，继续发现来自田野的新鲜心意。</p>
    <div class="auth-tabs" role="tablist"><button type="button" :class="{active:mode==='buyer'}" @click="mode='buyer'">我是买家</button><button type="button" :class="{active:mode==='farmer'}" @click="mode='farmer'">我是农户</button></div>
    <p class="auth-hint" :class="{farmer:mode!=='buyer'}">{{ labels[mode].hint }}</p>
    <form class="auth-form" @submit.prevent="submit">
      <label>账号<input v-model.trim="form.username" :placeholder="labels[mode].placeholder" autocomplete="username" required /></label>
      <label>密码<input v-model="form.password" type="password" autocomplete="current-password" required /></label>
      <label><input v-model="form.rememberMe" type="checkbox" /> 记住我（30 天内保持登录）</label>
      <p v-if="error" class="form-error" role="alert">{{ error }}</p>
      <button type="submit" :disabled="submitting">{{ submitting ? '正在登录…' : '登录商城' }}</button>
    </form>
    <p class="auth-options"><button type="button" @click="showRecovery = !showRecovery">忘记密码</button></p>
    <p v-if="recoveryMessage" role="status">{{ recoveryMessage }}</p>
    <section v-if="showRecovery" class="auth-form" aria-label="找回密码">
      <label>账号或手机号<input v-model.trim="recovery.identifier" /></label>
      <button type="button" :disabled="recovering" @click="requestReset">获取重置凭证</button>
      <label>重置凭证<input v-model.trim="recovery.token" /></label>
      <label>新密码<input v-model="recovery.newPassword" type="password" autocomplete="new-password" /></label>
      <label>确认新密码<input v-model="recovery.confirmPassword" type="password" autocomplete="new-password" /></label>
      <button type="button" :disabled="recovering || !recovery.token" @click="completeReset">确认重置密码</button>
    </section>
    <p class="admin-channel"><button type="button" @click="mode = mode === 'admin' ? 'buyer' : 'admin'">{{ mode === 'admin' ? '返回买家登录' : '管理员通道' }}</button><small>仅内部使用</small></p>
    <p class="auth-switch">还没有账号？<RouterLink to="/register">去注册</RouterLink></p>
  </section></main>
</template>
