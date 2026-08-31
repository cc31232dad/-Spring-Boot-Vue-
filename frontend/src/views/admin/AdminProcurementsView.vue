<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { listProcurements, type Procurement } from '../../api/platform'
const rows = ref<Procurement[]>([])
onMounted(async () => { rows.value = await listProcurements() })
</script>
<template><main class="workspace-page"><h1>平台采购</h1><p v-if="!rows.length">暂无采购单</p><ul v-else><li v-for="row in rows" :key="row.id">采购单 #{{ row.id }}：{{ row.status }}，{{ row.quantity }} 件</li></ul></main></template>
