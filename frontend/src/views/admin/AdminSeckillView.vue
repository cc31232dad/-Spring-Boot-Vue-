<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import * as api from '../../api/seckill'
const rows = ref<api.SeckillActivity[]>([]); const loading = ref(false); const message = ref('')
const form = reactive({ productId: 0, seckillPrice: 0, totalStock: 1, limitPerUser: 1, startAt: '', endAt: '' })
async function load() { loading.value = true; try { rows.value = await api.listActivities() } finally { loading.value = false } }
async function create() { message.value = ''; try { const { limitPerUser: _limit, ...payload } = form; await api.createActivity(payload); message.value = '活动草稿已创建'; await load() } catch (e) { message.value = e instanceof Error ? e.message : '创建失败' } }
async function publish(id: number) { await api.publishActivity(id); await load() }
async function end(id: number) { if (confirm('确定结束该秒杀活动吗？')) { await api.endActivity(id); await load() } }
onMounted(load)
</script>
<template><main class="workspace-page"><header class="workspace-page-header"><div><p class="eyebrow">平台经营</p><h1>秒杀活动</h1></div></header><form class="workspace-form" @submit.prevent="create"><label>平台商品 ID<input v-model.number="form.productId" type="number" min="1" required /></label><label>秒杀价<input v-model.number="form.seckillPrice" type="number" min="0.01" step="0.01" required /></label><label>活动库存<input v-model.number="form.totalStock" type="number" min="1" required /></label><label>每人限购<input v-model.number="form.limitPerUser" type="number" min="1" required /></label><label>开始时间<input v-model="form.startAt" type="datetime-local" required /></label><label>结束时间<input v-model="form.endAt" type="datetime-local" required /></label><button type="submit">创建活动</button></form><p v-if="message" role="status">{{ message }}</p><section class="workspace-list"><p v-if="loading">加载中...</p><p v-else-if="!rows.length">暂无秒杀活动</p><article v-for="row in rows" :key="row.id" class="workspace-list-row"><div><strong>活动 #{{ row.id }}</strong><span>{{ row.status }} · ¥{{ row.seckillPrice }} · {{ row.totalStock }} 件</span></div><div><button v-if="row.status === 'DRAFT'" type="button" @click="publish(row.id)">发布</button><button v-if="row.status === 'PUBLISHED'" type="button" @click="end(row.id)">结束</button></div></article></section></main></template>
