<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowLeft, Heart, MapPin, ShoppingBag } from '@lucide/vue'
import { getProduct, type ProductDetail } from '../api/products'
import { useAuthStore } from '../stores/auth'
import { useCartStore } from '../stores/cart'
import { useUserCenterStore } from '../stores/userCenter'
import { listProductReviews, type ProductReview } from '../api/reviews'
import { mockProducts } from '../data/mockProducts'
import ShopHeader from '../components/ShopHeader.vue'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const cart = useCartStore()
const user = useUserCenterStore()
const product = ref<ProductDetail | null>(null)
const demo = computed(() => route.name === 'demo-product-detail')
const loadError = ref('')
const actionError = ref('')
const quantity = ref(1)
const adding = ref(false)
const favoriteBusy = ref(false)
const favorite = ref(false)
const reviews = ref<ProductReview[]>([])
const reviewsUnavailable = ref(false)
const canShop = computed(() => !auth.isLoggedIn || auth.roles.includes('USER'))
const returnLink = { name: 'home', hash: '#product-list-title' }

watch(() => [route.name, route.params.id], async (_, __, onCleanup) => {
  let current = true
  onCleanup(() => { current = false })
  product.value = null
  reviews.value = []
  reviewsUnavailable.value = false
  favorite.value = false
  loadError.value = ''
  actionError.value = ''
  quantity.value = 1
  const id = Number(route.params.id)
  if (demo.value) {
    const sample = mockProducts.find(item => item.id === id)
    if (!sample) loadError.value = '没有找到这件演示商品。'
    else product.value = {
      ...sample, farmerId: 0, status: 'ON_SALE',
      description: '这件商品用于展示商品图、规格和产地信息。'
    }
    return
  }
  try {
    const detail = await getProduct(id)
    if (!current) return
    product.value = detail
    void listProductReviews(id).then(data => { if (current) reviews.value = data })
      .catch(() => { if (current) reviewsUnavailable.value = true })
    if (auth.isLoggedIn && auth.roles.includes('USER')) {
      void user.loadFavorites().then(() => {
        if (current) favorite.value = user.favorites.some(item => item.productId === id)
      }).catch(() => {})
    }
  } catch {
    if (current) loadError.value = '商品暂时无法查看，可能已下架。'
  }
}, { immediate: true })

async function toggleFavorite() {
  if (!product.value || demo.value || favoriteBusy.value) return
  if (!auth.isLoggedIn) {
    await router.push({ name: 'login', query: { redirect: route.fullPath } })
    return
  }
  favoriteBusy.value = true
  actionError.value = ''
  try {
    if (favorite.value) await user.removeFavorite(product.value.id)
    else await user.addFavorite(product.value.id)
    favorite.value = !favorite.value
  } catch {
    actionError.value = '收藏状态更新失败，请重试。'
  } finally {
    favoriteBusy.value = false
  }
}

async function addToCart() {
  if (!product.value || demo.value || adding.value) return
  const amount = Number(quantity.value)
  actionError.value = ''
  if (!Number.isInteger(amount) || amount < 1 || amount > product.value.stock) {
    actionError.value = `购买数量须在 1 至 ${product.value.stock} 件之间。`
    return
  }
  if (!auth.isLoggedIn) {
    await router.push({ name: 'login', query: { redirect: route.fullPath } })
    return
  }
  adding.value = true
  try {
    await cart.addItem({ productId: product.value.id, quantity: amount })
    await router.push({ name: 'cart' })
  } catch {
    actionError.value = '加入购物车失败，请确认库存后重试。'
  } finally {
    adding.value = false
  }
}
</script>

<template>
  <div class="storefront-page">
    <ShopHeader />
    <main class="storefront-content detail-content">
      <RouterLink class="shop-return" :to="returnLink"><ArrowLeft :size="17" />返回商品目录</RouterLink>
      <div v-if="loadError" class="shop-state" role="alert">{{ loadError }}</div>
      <div v-else-if="!product" class="shop-state" role="status">正在加载商品…</div>
      <template v-else>
        <article class="shop-detail">
          <img class="shop-detail-photo" :src="product.imageUrl" :alt="product.name" />
          <div class="shop-detail-info">
            <p class="shop-detail-label">{{ demo ? '演示商品' : product.categoryName }}</p>
            <h1>{{ product.name }}</h1>
            <p class="shop-detail-origin"><MapPin :size="17" />{{ product.originPlace }}</p>
            <p class="shop-detail-price">¥{{ product.price.toFixed(2) }}</p>
            <p v-if="!demo" class="shop-detail-stock">库存 {{ product.stock }} 件 · 已售 {{ product.salesCount ?? 0 }} 件</p>
            <div v-if="!demo && canShop" class="shop-detail-actions">
              <label>购买数量
                <input v-model.number="quantity" type="number" min="1" :max="product.stock" :disabled="product.stock < 1" />
              </label>
              <button class="shop-primary-button detail-add" type="button" :disabled="adding || product.stock < 1" @click="addToCart">
                <ShoppingBag :size="19" />{{ product.stock < 1 ? '已售罄' : adding ? '正在加入…' : '加入购物车' }}
              </button>
              <button class="shop-detail-favorite" type="button" :disabled="favoriteBusy" :aria-pressed="favorite" @click="toggleFavorite">
                <Heart :size="19" />{{ favorite ? '已收藏' : '收藏' }}
              </button>
            </div>
            <RouterLink v-else-if="demo" class="shop-primary-button" :to="returnLink">继续浏览</RouterLink>
            <p v-if="actionError" class="form-error" role="alert">{{ actionError }}</p>
            <div class="shop-detail-description">
              <h2>商品说明</h2>
              <p>{{ product.description }}</p>
            </div>
          </div>
        </article>
        <section v-if="!demo" class="shop-reviews" aria-labelledby="reviews-title">
          <h2 id="reviews-title">买家评价 <span v-if="reviews.length">({{ reviews.length }})</span></h2>
          <p v-if="reviewsUnavailable">评价暂时无法加载。</p>
          <p v-else-if="!reviews.length">暂无评价。</p>
          <article v-for="review in reviews" :key="review.id">
            <strong>{{ review.buyerName }} · {{ review.rating }} 分</strong>
            <p>{{ review.content }}</p>
            <small>{{ new Date(review.createdAt).toLocaleString() }}</small>
          </article>
        </section>
      </template>
    </main>
  </div>
</template>
<style scoped>
.detail-content { padding-bottom: 100px; }
.shop-return { display: inline-flex; align-items: center; gap: 8px; margin: 22px 0; color: var(--shop-green); text-decoration: none; font-size: .92rem; }
.shop-detail { display: grid; grid-template-columns: minmax(0, 1.1fr) minmax(0, .9fr); gap: clamp(24px, 6vw, 74px); }
.shop-detail-photo { display: block; width: 100%; aspect-ratio: 5/4; object-fit: cover; border-radius: 14px; background: #efeade; }
.shop-detail-info { align-self: center; }
.shop-detail-label { margin: 4px 0 10px; color: var(--shop-green); font-weight: 700; font-size: .84rem; }
.shop-detail h1 { font-size: clamp(1.75rem, 3.75vw, 3.1rem); line-height: 1.23; overflow-wrap: anywhere; }
.shop-detail-origin { display: flex; align-items: center; gap: 5px; color: var(--shop-muted); }
.shop-detail-price { margin: 20px 0 6px; color: var(--shop-accent); font-weight: 800; font-size: 2rem; font-variant-numeric: tabular-nums; }
.shop-detail-stock { margin: 0 0 14px; color: var(--shop-muted); font-size: .88rem; }
.shop-detail-actions { display: flex; gap: 9px; align-items: end; flex-wrap: wrap; }
.shop-detail-actions label { display: grid; gap: 4px; font-size: .78rem; }
.shop-detail-actions input { width: 78px; min-height: 39px; border-color: var(--shop-border); }
.shop-detail-favorite { display: flex; gap: 5px; align-items: center; border: 1px solid var(--shop-border); background: var(--shop-card); color: var(--shop-green); }
.shop-detail-favorite[aria-pressed="true"] { background: #f0eadc; color: var(--shop-accent); }
.shop-detail-description { padding-top: 16px; margin-top: 22px; border-top: 1px solid var(--shop-border); }
.shop-detail-description h2 { font-size: 1.05rem; }
.shop-detail-description p, .shop-reviews p { color: var(--shop-muted); font-size: .93rem; line-height: 1.65; white-space: pre-line; }
.shop-reviews { padding: 25px 0; margin-top: 36px; border-top: 1px solid var(--shop-border); }
.shop-reviews h2 { font-size: 1.3rem; }
.shop-reviews article { padding: 14px 0; border-bottom: 1px solid var(--shop-border); }
.shop-reviews small { color: var(--shop-muted); }
@media(max-width: 760px) {
  .shop-detail { grid-template-columns: 1fr; gap: 18px; }
  .shop-detail-photo { aspect-ratio: 4/3; }
  .detail-add { position: fixed; z-index: 5; inset-inline: 16px; bottom: max(12px, env(safe-area-inset-bottom)); justify-content: center; min-height: 44px; box-shadow: 0 6px 17px #27261a36; }
}
</style>
