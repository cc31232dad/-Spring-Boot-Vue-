<script setup lang="ts">
import { Heart, House, MapPin, ReceiptText, RotateCcw, Settings } from '@lucide/vue'
import ShopHeader from '../../components/ShopHeader.vue'

const links = [
  { name: 'user', label: '个人概览', icon: House },
  { name: 'user-orders', label: '我的订单', icon: ReceiptText },
  { name: 'user-after-sales', label: '退款售后', icon: RotateCcw },
  { name: 'user-address', label: '收货地址', icon: MapPin },
  { name: 'user-favorites', label: '收藏商品', icon: Heart },
  { name: 'user-settings', label: '账户设置', icon: Settings },
]
</script>

<template>
  <div class="storefront-page">
    <ShopHeader />
    <main class="storefront-content user-shell">
      <aside class="user-sidebar">
        <p>个人中心</p>
        <nav aria-label="个人中心导航">
          <RouterLink v-for="link in links" :key="link.name" :to="{ name: link.name }">
            <component :is="link.icon" :size="17" aria-hidden="true" />
            {{ link.label }}
          </RouterLink>
        </nav>
      </aside>
      <div class="user-content">
        <RouterView />
      </div>
    </main>
  </div>
</template>

<style scoped>
.user-shell {
  display: grid;
  grid-template-columns: 200px minmax(0, 1fr);
  align-items: start;
  gap: 28px;
  padding-top: 32px;
}

.user-sidebar {
  padding: 12px;
  border: 1px solid var(--shop-border);
  border-radius: 12px;
  background: var(--shop-card);
}

.user-sidebar p {
  margin: 4px 10px 10px;
  color: var(--shop-ink);
  font-weight: 750;
}

.user-sidebar nav { display: grid; gap: 3px; }

.user-sidebar a {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px;
  border-radius: 8px;
  color: var(--shop-muted);
  text-decoration: none;
  font-size: .88rem;
  min-height: 40px;
}

.user-sidebar a svg { flex: none; }

.user-sidebar a:hover,
.user-sidebar a.router-link-exact-active {
  background: #eaf0e5;
  color: var(--shop-green);
}

.user-sidebar a.router-link-exact-active { font-weight: 750; }
.user-content { min-width: 0; }

@media (max-width: 760px) {
  .user-shell { grid-template-columns: minmax(0, 1fr); gap: 22px; padding-top: 16px; }
  .user-sidebar { padding: 7px; }
  .user-sidebar p { display: none; }
  .user-sidebar nav { grid-template-columns: repeat(3, minmax(0, 1fr)); }
  .user-sidebar a { justify-content: center; gap: 5px; padding: 8px 3px; font-size: .8rem; }
}
</style>
