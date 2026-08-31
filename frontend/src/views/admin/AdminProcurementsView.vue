<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { cancelProcurement, receiveProcurement, listProcurements, type Procurement } from '../../api/platform'
const rows = ref<Procurement[]>([])
const message = ref('')
async function load() { rows.value = await listProcurements() }
async function cancel(id: number) { if (confirm('确定取消采购单吗？')) { await cancelProcurement(id); message.value = '采购单已取消'; await load() } }
async function receive(id: number) { await receiveProcurement(id); message.value = '已验收入库'; await load() }
onMounted(load)
</script>
<template><main class="workspace-page"><h1>平台采购</h1><p v-if="message" role="status">{{ message }}</p><p v-if="!rows.length">暂无采购单</p><ul v-else><li v-for="row in rows" :key="row.id">采购单 #{{ row.id }}：{{ row.status }}，{{ row.quantity }} 件 <button v-if="row.status === 'PENDING_FARMER' || row.status === 'ACCEPTED'" type="button" @click="cancel(row.id)">取消</button><button v-if="row.status === 'IN_TRANSIT'" type="button" @click="receive(row.id)">验收入库</button></li></ul></main></template>
