<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { listPlatformInventory, type PlatformInventory } from '../../api/platform'
const rows = ref<PlatformInventory[]>([]); const loading = ref(false); const message = ref('')
async function load() { loading.value = true; message.value = ''; try { rows.value = await listPlatformInventory() } catch { message.value = '库存加载失败，请重试' } finally { loading.value = false } }
onMounted(load)
</script>
<template><main class="workspace-page"><h1>平台库存</h1><button type="button" @click="load" :disabled="loading">刷新库存</button><p v-if="message" role="alert">{{ message }}</p><p v-if="loading">加载中...</p><p v-else-if="!rows.length">暂无平台库存</p><ul v-else><li v-for="row in rows" :key="row.platformProductId">商品 {{ row.platformProductId }}：可售 {{ row.availableStock }}，活动锁定 {{ row.activityReservedStock }}，订单锁定 {{ row.orderLockedStock }}</li></ul></main></template>
