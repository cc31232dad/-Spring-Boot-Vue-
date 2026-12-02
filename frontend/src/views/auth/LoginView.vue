<script setup lang="ts">
import { ArrowLeft, ArrowRight, Eye, EyeOff, ShieldCheck } from '@lucide/vue'
import { nextTick, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { errorMessage, forgotPassword, resetPassword } from '../../api/auth'
import ShopHeader from '../../components/ShopHeader.vue'
import { useAuthStore } from '../../stores/auth'
import { resolvePostLoginRoute } from './loginNavigation'

const router = useRouter()
const route = useRoute()
const auth = useAuthStore()
type LoginMode = 'buyer' | 'farmer' | 'admin'
const mode = ref<LoginMode>(route.query.role === 'farmer' ? 'farmer' : 'buyer')
const form = reactive({ username: '', password: '', rememberMe: false })
const error = ref('')
const submitting = ref(false)
const passwordVisible = ref(false)
const accountInput = ref<HTMLInputElement | null>(null)
const recoveryInput = ref<HTMLInputElement | null>(null)
const showRecovery = ref(false)
const recovering = ref(false)
const recoveryMessage = ref('')
const recovery = reactive({ identifier: '', token: '', newPassword: '', confirmPassword: '' })
const labels = {
  buyer: { title: '登录助农商城', placeholder: '手机号或用户名', hint: '', action: '登录商城', role: 'USER' },
  farmer: { title: '农户登录', placeholder: '注册时的手机号', hint: '入驻申请审核通过后，即可登录农户工作台。', action: '登录工作台', role: 'FARMER' },
  admin: { title: '管理员登录', placeholder: '管理员账号', hint: '使用内部开通的管理员账号登录。', action: '登录管理后台', role: 'ADMIN' },
} as const

function selectMode(next: LoginMode) {
  mode.value = next
  error.value = ''
  recoveryMessage.value = ''
  passwordVisible.value = false
}

async function toggleRecovery(visible: boolean) {
  showRecovery.value = visible
  error.value = ''
  recoveryMessage.value = ''
  passwordVisible.value = false
  if (visible) recovery.identifier ||= form.username
  await nextTick()
  if (visible) recoveryInput.value?.focus()
  else accountInput.value?.focus()
}

async function submit() {
  error.value = ''
  submitting.value = true
  try {
    await auth.login({ ...form, role: labels[mode.value].role })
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
    await toggleRecovery(false)
    recovery.token = ''
    recovery.newPassword = ''
    recovery.confirmPassword = ''
    recoveryMessage.value = '密码已重置，旧登录状态已全部失效，请使用新密码登录。'
  } catch (e) {
    error.value = errorMessage(e)
  } finally {
    recovering.value = false
  }
}
</script>

<template>
  <div class="storefront-page">
    <ShopHeader hide-login />
    <main class="storefront-content login-content">
      <div class="login-scene">
        <section class="login-card" aria-labelledby="login-title">
          <template v-if="showRecovery">
            <button class="login-text-button recovery-back" type="button" :disabled="recovering" @click="toggleRecovery(false)">
              <ArrowLeft :size="16" aria-hidden="true" /> 返回登录
            </button>
            <h1 id="login-title">找回密码</h1>
            <form class="login-form" @submit.prevent="completeReset">
              <label>账号或手机号<input ref="recoveryInput" v-model.trim="recovery.identifier" autocomplete="username" required /></label>
              <button class="login-text-button recovery-request" type="button" :disabled="recovering" @click="requestReset">
                获取重置凭证
              </button>
              <p v-if="recoveryMessage" class="login-message" role="status">{{ recoveryMessage }}</p>
              <label>重置凭证<input v-model.trim="recovery.token" autocomplete="one-time-code" required /></label>
              <label>新密码<input v-model="recovery.newPassword" type="password" autocomplete="new-password" required /></label>
              <label>确认新密码<input v-model="recovery.confirmPassword" type="password" autocomplete="new-password" required /></label>
              <p v-if="error" class="form-error" role="alert">{{ error }}</p>
              <button class="login-submit" type="submit" :disabled="recovering || !recovery.token">确认重置密码</button>
            </form>
          </template>

          <template v-else>
            <h1 id="login-title">{{ labels[mode].title }}</h1>
            <div v-if="mode !== 'admin'" class="login-roles" role="group" aria-label="登录身份">
              <button type="button" :aria-pressed="mode === 'buyer'" :disabled="submitting" @click="selectMode('buyer')">我是买家</button>
              <button type="button" :aria-pressed="mode === 'farmer'" :disabled="submitting" @click="selectMode('farmer')">我是农户</button>
            </div>
            <p v-if="labels[mode].hint" class="login-hint">{{ labels[mode].hint }}</p>
            <p v-if="recoveryMessage" class="login-message" role="status">{{ recoveryMessage }}</p>

            <form class="login-form" @submit.prevent="submit">
              <label>
                账号
                <input ref="accountInput" v-model.trim="form.username" :placeholder="labels[mode].placeholder" :inputmode="mode === 'farmer' ? 'tel' : undefined" autocomplete="username" required />
              </label>
              <div class="login-password">
                <div class="login-password-heading">
                  <label for="login-password">密码</label>
                  <button class="login-text-button" type="button" :disabled="submitting" @click="toggleRecovery(true)">忘记密码</button>
                </div>
                <div class="login-password-field">
                  <input id="login-password" v-model="form.password" :type="passwordVisible ? 'text' : 'password'" placeholder="请输入密码" autocomplete="current-password" required />
                  <button class="login-password-toggle" type="button" :aria-label="passwordVisible ? '隐藏密码' : '显示密码'" @click="passwordVisible = !passwordVisible">
                    <EyeOff v-if="passwordVisible" :size="19" aria-hidden="true" />
                    <Eye v-else :size="19" aria-hidden="true" />
                  </button>
                </div>
              </div>
              <label class="login-remember"><input v-model="form.rememberMe" type="checkbox" /> 记住登录状态</label>
              <p v-if="error" class="form-error" role="alert">{{ error }}</p>
              <button class="login-submit" type="submit" :disabled="submitting">
                {{ submitting ? '正在登录…' : labels[mode].action }}
                <ArrowRight v-if="!submitting" :size="17" aria-hidden="true" />
              </button>
            </form>

            <footer class="login-footer">
              <p v-if="mode !== 'admin'">
                {{ mode === 'buyer' ? '还没有账号？' : '尚未入驻？' }}
                <RouterLink :to="{ name: 'register', query: mode === 'farmer' ? { role: 'farmer' } : undefined }">
                  {{ mode === 'buyer' ? '去注册' : '申请入驻' }}
                </RouterLink>
              </p>
              <button v-if="mode === 'admin'" class="login-text-button" type="button" :disabled="submitting" @click="selectMode('buyer')">
                <ArrowLeft :size="15" aria-hidden="true" /> 返回买家登录
              </button>
              <button v-else class="login-text-button" type="button" :disabled="submitting" @click="selectMode('admin')">
                <ShieldCheck :size="15" aria-hidden="true" /> 管理员通道
              </button>
            </footer>
          </template>
        </section>
      </div>
    </main>
  </div>
</template>

<style scoped>
.login-content { padding-block: 22px 32px; }

.login-scene {
  display: grid;
  align-items: center;
  justify-items: end;
  min-height: clamp(620px, calc(100svh - 128px), 820px);
  padding: 32px clamp(28px, 5vw, 70px);
  border-radius: 16px;
  background: #dce4cc url('../../assets/login-farm-morning.webp') 22% center / cover no-repeat;
}

.login-card {
  width: min(100%, 420px);
  padding: clamp(24px, 4vw, 36px);
  border: 1px solid var(--shop-border);
  border-radius: 16px;
  background: var(--shop-card);
  box-shadow: 0 18px 50px #24241c25;
}

.login-card h1 { font-size: clamp(1.75rem, 4vw, 2.1rem); letter-spacing: -.03em; }
.login-roles { display: grid; grid-template-columns: repeat(2, 1fr); gap: 4px; margin-top: 20px; padding: 4px; border: 1px solid var(--shop-border); border-radius: 10px; background: #f2eee6; }
.login-roles button { min-height: 38px; padding: 6px 8px; border-radius: 7px; background: transparent; color: var(--shop-muted); font-size: .88rem; }
.login-roles button[aria-pressed="true"] { background: var(--shop-green); color: #fff; }
.login-roles button:hover:not(:disabled) { transform: none; }
.login-hint, .login-message { margin: 12px 0 0; color: var(--shop-muted); font-size: .83rem; line-height: 1.6; }
.login-message { color: var(--shop-green); }
.login-form { display: grid; gap: 14px; margin-top: 18px; }
.login-form label { color: var(--shop-ink); font-size: .87rem; }
.login-form input:not([type="checkbox"]) { min-width: 0; min-height: 44px; padding: 10px 12px; border-color: var(--shop-border); border-radius: 8px; color: var(--shop-ink); font-size: 1rem; font-weight: 400; }
.login-form input::placeholder { color: var(--shop-muted); opacity: .84; }
.login-password { display: grid; gap: 8px; }
.login-password-heading { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
.login-password-field { position: relative; }
.login-form .login-password-field input { padding-right: 46px; }
.login-password-toggle { position: absolute; inset-block: 3px; right: 3px; display: grid; place-items: center; width: 38px; padding: 0; background: transparent; color: var(--shop-muted); }
.login-password-toggle:hover:not(:disabled) { transform: none; background: #f2eee6; color: var(--shop-ink); }
.login-form .login-remember { display: flex; align-items: center; gap: 8px; color: var(--shop-muted); font-weight: 500; }
.login-remember input { width: 16px; height: 16px; margin: 0; accent-color: var(--shop-green); }
.login-submit { display: flex; justify-content: center; align-items: center; gap: 8px; min-height: 45px; padding: 8px 12px; border-radius: 8px; background: var(--shop-green); }
.login-submit:hover:not(:disabled) { background: #344a30; }
.login-footer { display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: 10px; margin-top: 18px; padding-top: 14px; border-top: 1px solid var(--shop-border); }
.login-footer p { margin: 0; color: var(--shop-muted); font-size: .81rem; }
.login-footer a { color: var(--shop-green); font-weight: 750; text-underline-offset: 3px; }
.login-text-button { display: inline-flex; align-items: center; gap: 4px; padding: 0; border-radius: 3px; background: transparent; color: var(--shop-green); font-size: .81rem; font-weight: 650; }
.login-text-button:hover:not(:disabled) { transform: none; background: transparent; text-decoration: underline; text-underline-offset: 3px; }
.recovery-back { margin-bottom: 14px; }
.recovery-request { justify-self: start; }
.login-form .login-message { margin: 0; }

@media (max-width: 760px) {
  .login-content { padding-block: 12px 24px; }
  .login-scene { min-height: 0; justify-items: center; padding: 108px 12px 18px; background-color: var(--shop-background); background-position: left top; background-size: auto 295px; }
  .login-card { box-shadow: 0 12px 26px #24241c14; }
}
</style>
