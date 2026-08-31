<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { listPlatformInventory, type PlatformInventory } from '../../api/platform'
const rows = ref<PlatformInventory[]>([])
onMounted(async () => { rows.value = await listPlatformInventory() })
</script>
<template><main class="workspace-page"><h1>平台库存</h1><p v-if="!rows.length">暂无平台库存</p><ul v-else><li v-for="row in rows" :key="row.platformProductId">商品 {{ row.platformProductId }}：可售 {{ row.availableStock }}，活动锁定 {{ row.activityReservedStock }}，订单锁定 {{ row.orderLockedStock }}</li></ul></main></template>
