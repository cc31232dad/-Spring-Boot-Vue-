<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { getPlatformFunds, listFundLedger, topUpPlatformFunds, type FundAccount, type FundLedger } from '../../api/platform'
import { errorMessage } from '../../api/auth'
import { dateTime, money, validateTopUp } from '../platformFlows'
import '../platformFlows.css'
const account = ref<FundAccount | null>(null)
const ledger = ref<FundLedger[]>([])
const loading = ref(false), saving = ref(false), error = ref(''), message = ref('')
const form = reactive({ amount: 0, source: '', reason: '' })
const available = computed(() => account.value?.availableAmount ?? Number(account.value?.balance ?? 0) - Number(account.value?.frozenAmount ?? 0))
const types: Record<string, string> = { TOP_UP: '补充资金', FREEZE: '采购冻结', RELEASE: '解除冻结', SETTLE: '采购结算' }
async function load() {
  loading.value = true; error.value = ''
  try { [account.value, ledger.value] = await Promise.all([getPlatformFunds(), listFundLedger()]) }
  catch (cause) { error.value = errorMessage(cause) }
  finally { loading.value = false }
}
async function topUp() {
  if (saving.value) return
  error.value = validateTopUp(form.amount, form.source, form.reason); message.value = ''
  if (error.value) return
  saving.value = true
  try {
    account.value = await topUpPlatformFunds({ amount: form.amount, source: form.source.trim(), reason: form.reason.trim() })
    message.value = '资金已补充'; form.amount = 0; form.source = ''; form.reason = ''
    await load()
  } catch (cause) { error.value = errorMessage(cause) }
  finally { saving.value = false }
}
onMounted(load)
</script>
<template>
  <main class="workspace-page platform-flow">
    <header class="workspace-page-header"><h1>平台资金</h1><button type="button" :disabled="loading || saving" @click="load">刷新</button></header>
    <p v-if="error" class="form-error" role="alert">{{ error }}</p><p v-if="message" role="status">{{ message }}</p><p v-if="loading" role="status">正在加载平台资金...</p>
    <dl v-if="account" class="flow-metrics"><div><dt>总余额</dt><dd>¥{{ money(account.balance) }}</dd></div><div><dt>冻结金额</dt><dd>¥{{ money(account.frozenAmount) }}</dd></div><div><dt>可用金额</dt><dd>¥{{ money(available) }}</dd></div></dl>
    <section class="flow-section"><h2>补充资金</h2><form class="flow-form" @submit.prevent="topUp"><label>金额（元）<input v-model.number="form.amount" type="number" min="0.01" step="0.01" required :disabled="saving" /></label><label>资金来源<input v-model="form.source" maxlength="100" required :disabled="saving" /></label><label>补充原因<input v-model="form.reason" maxlength="255" required :disabled="saving" /></label><button type="submit" :disabled="saving || loading">{{ saving ? '提交中...' : '补充资金' }}</button></form></section>
    <section class="flow-section"><h2>资金流水</h2><p v-if="!loading && !ledger.length">暂无资金流水</p><div v-if="ledger.length" class="flow-table-wrap"><table class="flow-table"><thead><tr><th>时间</th><th>类型</th><th>金额</th><th>变更后余额</th><th>变更后冻结</th><th>来源 / 原因</th></tr></thead><tbody><tr v-for="row in ledger" :key="row.id"><td>{{ dateTime(row.createdAt) }}</td><td>{{ types[row.type] || row.type }}</td><td>¥{{ money(row.amount) }}</td><td>¥{{ money(row.balanceAfter) }}</td><td>¥{{ money(row.frozenAfter) }}</td><td>{{ row.source || '暂无' }} / {{ row.reason || '暂无' }}</td></tr></tbody></table></div></section>
  </main>
</template>
