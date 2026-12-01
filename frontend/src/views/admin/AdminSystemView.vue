<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { createAdmin, listAdmins, listAuditLogs, type AdminAuditLog, type AdminUser } from '../../api/admin'
import { errorMessage } from '../../api/auth'
const admins = ref<AdminUser[]>([])
const logs = ref<AdminAuditLog[]>([])
const form = reactive({ username: '', password: '', phone: '' })
const error = ref('')
const message = ref('')
const busy = ref(false)
async function load() {
  error.value = ''
  try { [admins.value, logs.value] = await Promise.all([listAdmins(), listAuditLogs()]) }
  catch (cause) { error.value = errorMessage(cause) }
}
async function submit() {
  busy.value = true
  error.value = ''
  message.value = ''
  try {
    await createAdmin({ ...form })
    form.username = ''
    form.password = ''
    form.phone = ''
    message.value = '普通管理员已创建，可立即登录管理后台。'
    await load()
  } catch (cause) { error.value = errorMessage(cause) }
  finally { busy.value = false }
}
onMounted(load)
</script>
<template><main class="workspace-page"><header class="workspace-page-header"><h1>管理员分级与操作审计</h1><button type="button" @click="load">刷新</button></header><p>超级管理员可以创建普通管理员并查看审计；普通管理员只能处理业务，不能进入本页面。</p><p v-if="error" class="form-error" role="alert">{{ error }}</p><p v-if="message" role="status">{{ message }}</p><section class="admin-system-grid"><article><h2>创建普通管理员</h2><form class="admin-form" @submit.prevent="submit"><label>用户名<input v-model.trim="form.username" required /></label><label>密码<input v-model="form.password" type="password" minlength="8" required /></label><label>手机号<input v-model.trim="form.phone" pattern="1[3-9][0-9]{9}" required /></label><button type="submit" :disabled="busy">创建管理员</button></form><h2>管理员列表</h2><div v-for="admin in admins" :key="admin.id" class="admin-row"><strong>{{ admin.username }}</strong><span>{{ admin.roles.includes('SUPER_ADMIN') ? '超级管理员' : '普通管理员' }}</span></div></article><article><h2>最近操作审计</h2><p v-if="!logs.length">暂无写操作记录</p><div v-for="log in logs" :key="log.id" class="audit-row"><strong>{{ log.actorName }} · {{ log.httpMethod }}</strong><span>{{ log.resourcePath }}</span><small>HTTP {{ log.responseStatus }} · {{ new Date(log.createdAt).toLocaleString() }}</small></div></article></section></main></template>
<style scoped>.admin-system-grid { display: grid; grid-template-columns: minmax(280px, 1fr) minmax(320px, 1.4fr); gap: 20px; }.admin-system-grid article { padding: 20px; border-radius: 16px; background: var(--card-white); }.admin-form { display: grid; gap: 12px; }.admin-form label { display: grid; gap: 6px; }.admin-form input { padding: 10px; border: 1px solid var(--input-border); border-radius: 8px; }.admin-form button { padding: 10px; }.admin-row, .audit-row { display: flex; justify-content: space-between; gap: 10px; padding: 12px 0; border-bottom: 1px solid var(--input-border); }.audit-row { flex-direction: column; }.audit-row small { color: var(--muted-ink); }@media(max-width:800px){.admin-system-grid{grid-template-columns:1fr}}</style>
