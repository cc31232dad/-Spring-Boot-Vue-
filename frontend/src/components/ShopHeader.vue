<script setup lang="ts">
import { ShoppingBag, Sprout } from '@lucide/vue'
import { onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '../stores/auth'

defineProps<{ hideLogin?: boolean }>()

const auth = useAuthStore()
const router = useRouter()

onMounted(() => {
  if (auth.isLoggedIn && !auth.roles.length) {
    void auth.loadCurrentUser().catch(() => {})
  }
})

async function logout() {
  auth.clearSession()
  await router.replace({ name: 'login' })
}
</script>

<template>
  <header class="shop-header">
    <RouterLink class="shop-brand" :to="{ name: 'home' }" aria-label="助农商城首页">
      <span class="shop-mark"><Sprout :size="22" aria-hidden="true" /></span>
      <strong>助农商城</strong>
    </RouterLink>
    <nav class="shop-primary" aria-label="商城导航">
      <RouterLink :to="{ name: 'home' }">商品</RouterLink>
      <RouterLink :to="{ name: 'seckill' }">限时秒杀</RouterLink>
    </nav>
    <div class="shop-account">
      <RouterLink v-if="!auth.isLoggedIn || auth.roles.includes('USER')" class="shop-cart" :to="{ name: 'cart' }" aria-label="购物车">
        <ShoppingBag :size="19" aria-hidden="true" />
        <span>购物车</span>
      </RouterLink>
      <details v-if="auth.isLoggedIn" class="user-dropdown">
        <summary>{{ auth.username || '我的账户' }}</summary>
        <div class="dropdown-menu">
          <template v-if="auth.roles.includes('USER')">
            <RouterLink :to="{ name: 'user' }">个人中心</RouterLink>
            <RouterLink :to="{ name: 'user-orders' }">我的订单</RouterLink>
            <RouterLink :to="{ name: 'user-address' }">收货地址</RouterLink>
            <RouterLink :to="{ name: 'user-favorites' }">收藏商品</RouterLink>
            <RouterLink :to="{ name: 'user-settings' }">账户设置</RouterLink>
          </template>
          <RouterLink v-if="auth.roles.includes('FARMER')" :to="{ name: 'farmer-dashboard' }">农户工作台</RouterLink>
          <RouterLink v-if="auth.roles.some(role => role === 'ADMIN' || role === 'SUPER_ADMIN')" :to="{ name: 'admin-dashboard' }">管理后台</RouterLink>
          <button type="button" @click="logout">退出登录</button>
        </div>
      </details>
      <RouterLink v-else-if="!hideLogin" class="shop-login" :to="{ name: 'login' }">登录</RouterLink>
    </div>
  </header>
</template>
