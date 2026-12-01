<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { getAdminStatistics, type AdminStatistics } from '../../api/admin'
import { loadAdminDashboard, orderSellerLabel, type AdminDashboardData } from './adminDashboard'
const data = ref<AdminDashboardData | null>(null)
const statistics = ref<AdminStatistics | null>(null)
const loading = ref(true)
const statisticsError = ref('')
const statusLabels: Record<string, string> = { PENDING_PAYMENT: '待支付', PENDING_SHIPMENT: '待发货', SHIPPED: '已发货', COMPLETED: '已完成', CANCELLED: '已取消', REFUNDED: '已退款' }
const metric = (value: number | null | undefined) => value == null ? '暂不可用' : String(value)
const maxDailyQuantity = computed(() => Math.max(1, ...(statistics.value?.dailySales.map(item => item.salesQuantity) ?? [1])))
async function load() {
  loading.value = true
  statisticsError.value = ''
  const [dashboardResult, statisticsResult] = await Promise.allSettled([loadAdminDashboard(), getAdminStatistics()])
  if (dashboardResult.status === 'fulfilled') data.value = dashboardResult.value
  if (statisticsResult.status === 'fulfilled') statistics.value = statisticsResult.value
  else statisticsError.value = '销售统计暂时无法加载。'
  loading.value = false
}
onMounted(load)
</script>
<template>
  <main class="workspace-page">
    <header class="workspace-page-header"><div><p class="eyebrow">管理员后台</p><h1>平台概览</h1><p>真实订单、销售趋势和农户业绩汇总。</p></div><button class="secondary-button" type="button" :disabled="loading" @click="load">刷新数据</button></header>
    <section v-if="loading" class="workspace-empty">正在汇总平台数据...</section>
    <template v-else-if="data">
      <p v-if="data.errors.length || statisticsError" class="workspace-warning" role="alert">部分数据暂时无法加载，其余管理信息仍可正常查看。{{ statisticsError }}</p>
      <section v-if="statistics" class="workspace-metrics" aria-label="真实销售指标"><article><span>实际销售额</span><strong>¥{{ statistics.salesAmount.toFixed(2) }}</strong></article><article><span>实际销量</span><strong>{{ statistics.salesQuantity }}</strong></article><article><span>已支付订单</span><strong>{{ statistics.paidOrderCount }}</strong></article><article><span>待审核商品</span><strong>{{ metric(data.stats.pendingProducts) }}</strong></article></section>
      <section v-if="statistics" class="workspace-panel"><div class="workspace-panel-heading"><div><p class="eyebrow">已支付且未退款</p><h2>销量趋势</h2></div></div><p v-if="!statistics.dailySales.length" class="workspace-empty">暂无销售数据。</p><div v-else class="sales-trend"><div v-for="item in statistics.dailySales" :key="item.day" class="sales-trend-row"><span>{{ item.day }}</span><div><i :style="{ width: `${Math.max(3, item.salesQuantity / maxDailyQuantity * 100)}%` }"></i></div><strong>{{ item.salesQuantity }} 件 · ¥{{ item.salesAmount.toFixed(2) }}</strong></div></div></section>
      <section v-if="statistics" class="workspace-panel"><div class="workspace-panel-heading"><div><p class="eyebrow">按真实成交件数排序</p><h2>农户销量排行</h2></div></div><p v-if="!statistics.farmerRanking.length" class="workspace-empty">暂无农户销售数据。</p><div v-else class="farmer-ranking"><article v-for="(farmer, index) in statistics.farmerRanking" :key="farmer.farmerId"><strong>{{ index + 1 }}. {{ farmer.farmerName }}</strong><span>{{ farmer.salesQuantity }} 件 · ¥{{ farmer.salesAmount.toFixed(2) }}</span></article></div></section>
      <section class="workspace-metrics" aria-label="平台指标"><article><span>待审核商品</span><strong>{{ metric(data.stats.pendingProducts) }}</strong></article><article><span>待审核农户</span><strong>{{ metric(data.stats.pendingFarmers) }}</strong></article><article><span>已上架商品</span><strong>{{ metric(data.stats.onSaleProducts) }}</strong></article><article><span>平台订单</span><strong>{{ metric(data.stats.orders) }}</strong></article></section>
      <section class="workspace-panel"><div class="workspace-panel-heading"><div><p class="eyebrow">平台事务</p><h2>最近订单</h2></div><RouterLink :to="{ name: 'admin-orders' }">查看全部</RouterLink></div><div v-if="data.recentOrders.length" class="workspace-order-list"><article v-for="order in data.recentOrders" :key="order.id"><div><strong>{{ order.orderNo }}</strong><span>买家 #{{ order.buyerId }} · {{ orderSellerLabel(order) }}</span></div><span class="workspace-status">{{ statusLabels[order.status] }}</span><strong>¥{{ order.totalAmount }}</strong></article></div><p v-else class="workspace-empty">平台暂时没有订单记录。</p></section>
    </template>
  </main>
</template>
<style scoped>.sales-trend { display: grid; gap: 12px; }.sales-trend-row { display: grid; grid-template-columns: 100px 1fr 180px; align-items: center; gap: 12px; }.sales-trend-row>div { height: 12px; overflow: hidden; border-radius: 999px; background: var(--field-mist); }.sales-trend-row i { display: block; height: 100%; border-radius: inherit; background: var(--leaf-green); }.farmer-ranking { display: grid; gap: 10px; }.farmer-ranking article { display: flex; justify-content: space-between; gap: 16px; padding: 12px; border-radius: 10px; background: var(--field-mist); }@media(max-width:700px){.sales-trend-row{grid-template-columns:1fr}.farmer-ranking article{flex-direction:column}}</style>
