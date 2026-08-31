<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { listPlatformOrders, type PlatformOrder } from '../../api/platform'
const rows = ref<PlatformOrder[]>([])
onMounted(async () => { rows.value = await listPlatformOrders() })
</script>
<template><main class="workspace-page"><h1>平台订单</h1><p v-if="!rows.length">暂无平台订单</p><ul v-else><li v-for="row in rows" :key="row.id">订单 #{{ row.id }}：{{ row.status }}</li></ul></main></template>
