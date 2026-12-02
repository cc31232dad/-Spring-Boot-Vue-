import { createMemoryHistory, createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '../stores/auth'
import { hasRequiredRole } from './roleAccess'
import HomeView from '../views/HomeView.vue'
import ProductDetailView from '../views/ProductDetailView.vue'
import LoginView from '../views/auth/LoginView.vue'
import RegisterView from '../views/auth/RegisterView.vue'
import ProductFormView from '../views/farmer/ProductFormView.vue'
import CartView from '../views/CartView.vue'
import OrderListView from '../views/OrderListView.vue'
import OrderDetailView from '../views/OrderDetailView.vue'
import FarmerOrdersView from '../views/farmer/FarmerOrdersView.vue'
import AdminOrdersView from '../views/admin/AdminOrdersView.vue'
import AdminProductsView from '../views/admin/AdminProductsView.vue'
import AdminFarmersView from '../views/admin/AdminFarmersView.vue'
import AdminLayout from '../views/admin/AdminLayout.vue'
import AdminDashboardView from '../views/admin/AdminDashboardView.vue'
import FarmerProductsView from '../views/farmer/FarmerProductsView.vue'
import FarmerLayout from '../views/farmer/FarmerLayout.vue'
import FarmerDashboardView from '../views/farmer/FarmerDashboardView.vue'
import SeckillView from '../views/SeckillView.vue'
import AdminPlatformFundsView from '../views/admin/AdminPlatformFundsView.vue'
import AdminProcurementsView from '../views/admin/AdminProcurementsView.vue'
import AdminPlatformInventoryView from '../views/admin/AdminPlatformInventoryView.vue'
import AdminSeckillView from '../views/admin/AdminSeckillView.vue'
import AdminPlatformOrdersView from '../views/admin/AdminPlatformOrdersView.vue'
import FarmerProcurementsView from '../views/farmer/FarmerProcurementsView.vue'
import UserLayout from '../views/user/UserLayout.vue'
import UserOverviewView from '../views/user/UserOverviewView.vue'
import UserOrdersView from '../views/user/UserOrdersView.vue'
import UserAddressView from '../views/user/UserAddressView.vue'
import UserFavoritesView from '../views/user/UserFavoritesView.vue'
import UserSettingsView from '../views/user/UserSettingsView.vue'
import UserAfterSalesView from '../views/user/UserAfterSalesView.vue'
import AdminAfterSalesView from '../views/admin/AdminAfterSalesView.vue'
import AdminSystemView from '../views/admin/AdminSystemView.vue'

const router = createRouter({
  history: typeof window === 'undefined' ? createMemoryHistory() : createWebHistory(),
  routes: [
    { path: '/', name: 'home', component: HomeView },
    { path: '/products/:id', name: 'product-detail', component: ProductDetailView },
    { path: '/demo-products/:id', name: 'demo-product-detail', component: ProductDetailView },
    { path: '/cart', name: 'cart', component: CartView, meta: { requiresAuth: true } },
    { path: '/orders', name: 'orders', component: OrderListView, meta: { requiresAuth: true } },
    { path: '/orders/:id', name: 'order-detail', component: OrderDetailView, meta: { requiresAuth: true } },
    { path: '/seckill', name: 'seckill', component: SeckillView },
    { path: '/user', component: UserLayout, meta: { requiresAuth: true }, children: [
      { path: '', name: 'user', component: UserOverviewView },
      { path: 'orders', name: 'user-orders', component: UserOrdersView },
      { path: 'after-sales', name: 'user-after-sales', component: UserAfterSalesView },
      { path: 'address', name: 'user-address', component: UserAddressView },
      { path: 'favorites', name: 'user-favorites', component: UserFavoritesView },
      { path: 'settings', name: 'user-settings', component: UserSettingsView }
    ] },
    {
      path: '/farmer', component: FarmerLayout, meta: { requiresAuth: true, requiredRole: 'FARMER' }, children: [
        { path: '', name: 'farmer-dashboard', component: FarmerDashboardView },
        { path: 'products', name: 'farmer-products', component: FarmerProductsView },
        { path: 'products/new', name: 'farmer-product-new', component: ProductFormView },
        { path: 'products/:id/edit', name: 'farmer-product-edit', component: ProductFormView },
        { path: 'orders', name: 'farmer-orders', component: FarmerOrdersView }
        ,{ path: 'procurements', name: 'farmer-procurements', component: FarmerProcurementsView }
      ]
    },
    {
      path: '/admin', component: AdminLayout, meta: { requiresAuth: true, requiredRole: 'ADMIN' }, children: [
        { path: '', name: 'admin-dashboard', component: AdminDashboardView },
        { path: 'products', name: 'admin-products', component: AdminProductsView },
        { path: 'farmers', name: 'admin-farmers', component: AdminFarmersView },
        { path: 'orders', name: 'admin-orders', component: AdminOrdersView }
        ,{ path: 'funds', name: 'admin-funds', component: AdminPlatformFundsView }
        ,{ path: 'procurements', name: 'admin-procurements', component: AdminProcurementsView }
        ,{ path: 'inventory', name: 'admin-platform-inventory', component: AdminPlatformInventoryView }
        ,{ path: 'seckill', name: 'admin-seckill', component: AdminSeckillView }
        ,{ path: 'platform-orders', name: 'admin-platform-orders', component: AdminPlatformOrdersView }
        ,{ path: 'after-sales', name: 'admin-after-sales', component: AdminAfterSalesView }
        ,{ path: 'system', name: 'admin-system', component: AdminSystemView, meta: { requiredRole: 'SUPER_ADMIN' } }
      ]
    },
    { path: '/login', name: 'login', component: LoginView },
    { path: '/register', name: 'register', component: RegisterView }
  ]
})

router.beforeEach(async (to) => {
  if (to.meta.requiresAuth && !useAuthStore().isLoggedIn) {
    return { name: 'login', query: { redirect: to.fullPath } }
  }

  const requiredRole = to.meta.requiredRole as string | undefined
  if (requiredRole) {
    const auth = useAuthStore()
    if (!auth.roles.length) {
      try { await auth.loadCurrentUser() } catch { return { name: 'login', query: { redirect: to.fullPath } } }
    }
    if (!hasRequiredRole(auth.roles, requiredRole)) return { name: 'home' }
  }

  if ((to.name === 'login' || to.name === 'register') && useAuthStore().isLoggedIn) {
    return { name: 'home' }
  }
})

export default router
