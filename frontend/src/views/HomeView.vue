<script setup lang="ts">
import { nextTick, onMounted, ref } from 'vue'
import { ArrowDown, ArrowRight, MapPin, Search, Zap } from '@lucide/vue'
import ShopHeader from '../components/ShopHeader.vue'
import HeroCarousel from '../components/HeroCarousel.vue'
import { useAuthStore } from '../stores/auth'
import { useProductStore } from '../stores/products'

const auth = useAuthStore()
const productStore = useProductStore()
const searchText = ref(productStore.keyword)
const loadError = ref('')
const loading = ref(true)
const catalogHeading = ref<HTMLElement>()
let request = 0

async function updateCatalog(action: () => Promise<void>) {
  const current = ++request
  loading.value = true
  loadError.value = ''
  try {
    await action()
  } catch {
    if (current === request) loadError.value = '商品目录暂时无法加载，请重试。'
  } finally {
    if (current === request) loading.value = false
  }
}

async function search() {
  await updateCatalog(() => productStore.search(searchText.value))
  await nextTick()
  catalogHeading.value?.scrollIntoView({ block: 'start' })
}

function reset() {
  searchText.value = ''
  void updateCatalog(productStore.clearFilters)
}

onMounted(() => {
  void updateCatalog(productStore.loadCatalog)
  if (auth.isLoggedIn) void auth.loadCurrentUser().catch(() => {})
})
</script>

<template>
  <div class="storefront-page">
    <ShopHeader />
    <main class="storefront-content">
      <form class="shop-search" role="search" @submit.prevent="search">
        <Search :size="20" aria-hidden="true" />
        <input v-model="searchText" type="search" aria-label="搜索农产品" placeholder="搜索农产品，如苹果、茶叶" />
        <button type="submit" :disabled="loading">搜索</button>
      </form>

      <section class="market-feature" aria-labelledby="market-title">
        <div class="market-feature-copy">
          <p class="market-kicker">从产地到餐桌</p>
          <h1 id="market-title">好味道，<br />从产地来。</h1>
          <p>逛一逛当季鲜果、时令蔬菜和各地风味。</p>
          <a class="shop-primary-button" href="#product-list-title">浏览商品 <ArrowDown :size="16" aria-hidden="true" /></a>
        </div>
        <HeroCarousel />
      </section>

      <section class="shop-catalog" aria-labelledby="product-list-title">
        <header class="shop-section-heading">
          <div>
            <h2 id="product-list-title" ref="catalogHeading">{{ productStore.keyword ? '搜索结果' : '全部农产品' }}</h2>
            <p aria-live="polite">{{ loading ? '正在加载商品…' : productStore.keyword ? `“${productStore.keyword}” · ${productStore.products.length} 件商品` : `共 ${productStore.products.length} 件商品` }}</p>
          </div>
          <RouterLink class="shop-inline-link" :to="{ name: 'seckill' }"><Zap :size="17" aria-hidden="true" />限时秒杀<ArrowRight :size="15" aria-hidden="true" /></RouterLink>
        </header>

        <div class="shop-categories" aria-label="商品分类">
          <button type="button" :aria-pressed="productStore.categoryId === undefined" @click="updateCatalog(() => productStore.selectCategory())">全部</button>
          <button v-for="category in productStore.categories" :key="category.id" type="button"
                  :aria-pressed="productStore.categoryId === category.id" @click="updateCatalog(() => productStore.selectCategory(category.id))">
            {{ category.name }}
          </button>
        </div>

        <p v-if="productStore.isUsingMockData && !loadError" class="demo-notice">当前为演示目录，商品仅供浏览。</p>
        <div v-if="loadError" class="shop-state" role="alert">
          <p>{{ loadError }}</p><button type="button" @click="updateCatalog(productStore.loadCatalog)">重新加载</button>
        </div>
        <div v-else-if="loading" class="shop-state" role="status">正在加载商品…</div>
        <div v-else-if="productStore.products.length" class="shop-grid">
          <RouterLink v-for="(product, index) in productStore.products" :key="product.id" class="shop-product"
                      :to="{ name: productStore.isUsingMockData ? 'demo-product-detail' : 'product-detail', params: { id: product.id } }">
            <div class="shop-product-image">
              <img :src="product.imageUrl" :alt="product.name" :loading="index < 4 ? 'eager' : 'lazy'" />
            </div>
            <div class="shop-product-copy">
              <span class="shop-product-category">{{ product.categoryName }}</span>
              <h3>{{ product.name }}</h3>
              <p><MapPin :size="14" aria-hidden="true" />{{ product.originPlace }}</p>
              <div class="shop-product-bottom">
                <strong>¥{{ product.price.toFixed(2) }}</strong>
                <ArrowRight :size="18" aria-hidden="true" />
              </div>
            </div>
          </RouterLink>
        </div>
        <div v-else class="shop-state">
          <p>没有找到符合条件的商品。</p><button type="button" @click="reset">清除筛选</button>
        </div>
      </section>
    </main>
  </div>
</template>
