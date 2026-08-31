<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { getPlatformFunds, type FundAccount } from '../../api/platform'
const account = ref<FundAccount | null>(null)
onMounted(async () => { account.value = await getPlatformFunds() })
</script>
<template><main class="workspace-page"><h1>平台资金</h1><p v-if="account">可用余额：{{ account.balance }} 元，冻结金额：{{ account.frozenAmount }} 元</p><p v-else>正在加载平台资金...</p></main></template>
