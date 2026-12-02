import { defineStore } from 'pinia'
import { ref } from 'vue'
import * as api from '../api/products'
import { mockCategories, mockProducts } from '../data/mockProducts'

export const useProductStore = defineStore('products', () => {
  const categories = ref<api.Category[]>([])
  const products = ref<api.ProductSummary[]>([])
  const currentProduct = ref<api.ProductDetail | null>(null)
  const keyword = ref('')
  const categoryId = ref<number | undefined>()
  const isUsingMockData = ref(false)

  let requestVersion = 0

  function matchingDemoProducts() {
    const query = keyword.value.toLowerCase()
    return mockProducts.filter((product) =>
      (categoryId.value === undefined || product.categoryId === categoryId.value) &&
      (!query || `${product.name} ${product.originPlace} ${product.categoryName}`.toLowerCase().includes(query)))
  }

  async function loadCatalog() {
    const version = ++requestVersion
    const [categoriesResult, unfiltered] = await Promise.all([api.listCategories(), api.listProducts()])
    if (version !== requestVersion) return
    isUsingMockData.value = unfiltered.length === 0
    categories.value = isUsingMockData.value ? mockCategories : categoriesResult
    if (isUsingMockData.value) products.value = matchingDemoProducts()
    else if (keyword.value || categoryId.value !== undefined) await refreshProducts()
    else products.value = unfiltered
  }

  async function refreshProducts() {
    const version = ++requestVersion
    if (isUsingMockData.value) {
      products.value = matchingDemoProducts()
      return
    }
    const result = await api.listProducts({ keyword: keyword.value || undefined, categoryId: categoryId.value })
    if (version === requestVersion) products.value = result
  }

  async function selectCategory(id?: number) {
    categoryId.value = id
    await refreshProducts()
  }

  async function search(value: string) {
    keyword.value = value.trim()
    await refreshProducts()
  }

  async function clearFilters() {
    keyword.value = ''
    categoryId.value = undefined
    await refreshProducts()
  }

  async function loadProduct(id: number) {
    currentProduct.value = await api.getProduct(id)
  }

  return { categories, products, currentProduct, keyword, categoryId, isUsingMockData, loadCatalog, selectCategory, search, clearFilters, loadProduct }
})
