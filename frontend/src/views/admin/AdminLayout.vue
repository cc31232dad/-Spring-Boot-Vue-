<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ClipboardCheck, Coins, LayoutDashboard, LogOut, Menu, PackageSearch, ShieldCheck, ShoppingBag, Boxes, Zap, Truck, UsersRound, X } from '@lucide/vue'
import { useAuthStore } from '../../stores/auth'
const auth = useAuthStore(); const route = useRoute(); const router = useRouter(); const menuOpen = ref(false)
const titles: Record<string, string> = { 'admin-dashboard': '平台概览', 'admin-products': '商品审核', 'admin-farmers': '农户审核', 'admin-orders': '订单管理', 'admin-funds': '平台资金', 'admin-procurements': '平台采购', 'admin-platform-inventory': '平台库存', 'admin-seckill': '秒杀活动', 'admin-platform-orders': '平台订单', 'admin-after-sales': '售后审核', 'admin-system': '管理员与审计' }
const title = computed(() => titles[String(route.name)] ?? '管理后台'); const displayName = computed(() => auth.username || '管理员账号')
watch(() => route.fullPath, () => { menuOpen.value = false })
async function logout() { auth.clearSession(); await router.push({ name: 'login' }) }
</script>
<template>
  <div class="admin-shell workspace-shell">
    <button v-if="menuOpen" class="workspace-scrim" type="button" aria-label="关闭导航" @click="menuOpen = false"></button>
    <aside class="workspace-sidebar" :class="{ open: menuOpen }"><div class="workspace-brand"><span class="workspace-brand-mark"><ShieldCheck :size="22" /></span><div><strong>助农商城</strong><span>管理后台</span></div><button class="workspace-close" type="button" aria-label="关闭导航" @click="menuOpen = false"><X :size="20" /></button></div>
      <nav aria-label="管理后台导航"><RouterLink class="workspace-dashboard-link" :to="{ name: 'admin-dashboard' }" exact-active-class="workspace-dashboard-link-exact-active"><LayoutDashboard :size="19" /><span>工作台</span></RouterLink><RouterLink :to="{ name: 'admin-products' }"><PackageSearch :size="19" /><span>商品审核</span></RouterLink><RouterLink :to="{ name: 'admin-farmers' }"><UsersRound :size="19" /><span>农户审核</span></RouterLink><RouterLink :to="{ name: 'admin-orders' }"><ClipboardCheck :size="19" /><span>订单管理</span></RouterLink><RouterLink :to="{ name: 'admin-funds' }"><Coins :size="19" /><span>平台资金</span></RouterLink><RouterLink :to="{ name: 'admin-procurements' }"><Truck :size="19" /><span>平台采购</span></RouterLink><RouterLink :to="{ name: 'admin-platform-inventory' }"><Boxes :size="19" /><span>平台库存</span></RouterLink><RouterLink :to="{ name: 'admin-seckill' }"><Zap :size="19" /><span>秒杀活动</span></RouterLink><RouterLink :to="{ name: 'admin-platform-orders' }"><ClipboardCheck :size="19" /><span>平台订单</span></RouterLink><RouterLink :to="{ name: 'admin-after-sales' }"><ClipboardCheck :size="19" /><span>售后审核</span></RouterLink><RouterLink v-if="auth.roles.includes('SUPER_ADMIN')" :to="{ name: 'admin-system' }"><ShieldCheck :size="19" /><span>管理员与审计</span></RouterLink></nav>
      <div class="workspace-sidebar-footer"><RouterLink :to="{ name: 'home' }"><ShoppingBag :size="19" /><span>查看商城</span></RouterLink><button type="button" @click="logout"><LogOut :size="19" /><span>退出登录</span></button></div>
    </aside><section class="workspace-main"><header class="workspace-topbar"><button class="workspace-menu" type="button" aria-label="打开导航" @click="menuOpen = true"><Menu :size="21" /></button><div><span>助农商城管理后台</span><strong>{{ title }}</strong></div><p><span>{{ displayName.slice(0, 1).toUpperCase() }}</span>{{ displayName }}</p></header><RouterView /></section>
  </div>
</template>
