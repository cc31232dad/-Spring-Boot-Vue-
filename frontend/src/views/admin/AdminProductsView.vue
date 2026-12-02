<script setup lang="ts">
import { onMounted, ref } from 'vue'
import ConfirmationDialog from '../../components/ConfirmationDialog.vue'
import { useConfirmation } from '../../components/confirmation'
import { errorMessage } from '../../api/auth'
import { approveProduct, changeAdminProductSale, listAdminProducts, rejectProduct, type ProductDetail, type ProductStatus } from '../../api/products'

const products = ref<ProductDetail[]>([])
const status = ref<ProductStatus>('PENDING_REVIEW')
const loading = ref(true)
const error = ref('')
const message = ref('')
const busyId = ref<number | null>(null)
const rejectReasons = ref<Record<number, string>>({})
const { message: confirmation, request, settle } = useConfirmation()
const labels: Record<ProductStatus, string> = {
  PENDING_REVIEW: '待审核', ON_SALE: '已上架', OFF_SALE: '已下架', REJECTED: '已拒绝'
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    products.value = await listAdminProducts(status.value)
  } catch (cause) {
    error.value = errorMessage(cause)
  } finally {
    loading.value = false
  }
}

async function update(id: number, action: 'approve' | 'reject' | 'off' | 'on') {
  if (busyId.value !== null) return
  const reason = rejectReasons.value[id]?.trim()
  if (action === 'reject' && !reason) {
    error.value = '请先填写拒绝原因。'
    return
  }
  if (action === 'reject' || action === 'off') {
    const confirmed = await request(action === 'reject' ? '拒绝这件商品的上架申请？' : '下架后，买家将无法购买这件商品。确认下架？')
    if (!confirmed) return
  }
  busyId.value = id
  error.value = ''
  message.value = ''
  try {
    if (action === 'approve') await approveProduct(id)
    else if (action === 'reject') await rejectProduct(id, reason!)
    else await changeAdminProductSale(id, action === 'on')
    message.value = { approve: '审核通过，商品已上架。', reject: '已拒绝上架申请。', off: '商品已下架。', on: '商品已重新上架。' }[action]
    await load()
  } catch (cause) {
    error.value = errorMessage(cause)
  } finally {
    busyId.value = null
  }
}

onMounted(load)
</script>

<template>
  <main class="workspace-page platform-flow">
    <header class="workspace-page-header">
      <div><h1>商品管理与审核</h1><p>审核农户提交的商品，管理商城可售状态。</p></div>
      <button class="secondary-button" type="button" :disabled="loading || busyId !== null" @click="load">刷新</button>
    </header>
    <div class="admin-product-filters" aria-label="商品状态">
      <button v-for="(label, value) in labels" :key="value" type="button" :aria-pressed="status === value"
              :disabled="loading || busyId !== null" @click="status = value; message = ''; load()">{{ label }}</button>
    </div>
    <p v-if="error" class="form-error" role="alert">{{ error }}</p>
    <p v-if="message" class="workspace-warning" role="status">{{ message }}</p>
    <p v-if="loading" class="workspace-empty" role="status">正在加载商品…</p>
    <p v-else-if="!products.length" class="workspace-empty">这个状态下暂无商品。</p>
    <section v-else class="admin-product-grid" aria-label="商品列表">
      <article v-for="product in products" :key="product.id" class="admin-product">
        <img :src="product.imageUrl" :alt="product.name" />
        <div>
          <span class="workspace-status">{{ labels[product.status] }}</span>
          <h2>{{ product.name }}</h2>
          <p>{{ product.originPlace }} · 库存 {{ product.stock }} · ¥{{ product.price.toFixed(2) }}</p>
          <p v-if="product.reviewReason">拒绝原因 {{ product.reviewReason }}</p>
        </div>
        <div v-if="product.ownerType !== 'PLATFORM'" class="admin-product-actions">
          <template v-if="product.status === 'PENDING_REVIEW'">
            <button type="button" :disabled="busyId !== null" @click="update(product.id, 'approve')">通过审核</button>
            <input v-model="rejectReasons[product.id]" maxlength="255" :aria-label="'拒绝原因 ' + product.name" placeholder="填写拒绝原因" />
            <button class="secondary-button" type="button" :disabled="busyId !== null" @click="update(product.id, 'reject')">拒绝</button>
          </template>
          <button v-else-if="product.status === 'ON_SALE'" class="secondary-button" type="button" :disabled="busyId !== null" @click="update(product.id, 'off')">下架商品</button>
          <button v-else-if="product.status === 'OFF_SALE'" type="button" :disabled="busyId !== null" @click="update(product.id, 'on')">重新上架</button>
        </div>
      </article>
    </section>
    <ConfirmationDialog v-if="confirmation" :message="confirmation" @decision="settle" />
  </main>
</template>

<style scoped>
.admin-product-filters { display: flex; flex-wrap: wrap; gap: 8px; margin: 0 0 14px; }
.admin-product-filters button { border: 1px solid #dce5d7; color: #3a5035; background: #fff; }
.admin-product-filters button[aria-pressed="true"] { background: #40563a; border-color: #40563a; color: #fff; }
.admin-product-grid { display: grid; gap: 12px; }
.admin-product { display: grid; grid-template-columns: 78px minmax(0, 1fr) auto; align-items: center; gap: 14px; padding: 15px; background: #fff; border-radius: 12px; border: 1px solid #e1e7dc; }
.admin-product img { width: 78px; height: 72px; object-fit: cover; background: #f1f3ec; border-radius: 8px; }
.admin-product h2 { font-size: 1rem; margin-top: 6px; line-height: 1.35; }
.admin-product p { margin: 5px 0 0; color: #5b6457; font-size: .85rem; }
.admin-product-actions { display: flex; gap: 8px; align-items: center; flex-wrap: wrap; }
.admin-product-actions input { width: 124px; }
@media(max-width: 740px) {
  .admin-product { grid-template-columns: 60px minmax(0, 1fr); }
  .admin-product img { width: 60px; height: 58px; }
  .admin-product-actions { grid-column: 1 / -1; }
}
</style>
