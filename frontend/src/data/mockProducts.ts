import type { Category, ProductSummary } from '../api/products'

export const mockCategories: Category[] = [
  { id: 1, name: '新鲜水果' },
  { id: 2, name: '时令蔬菜' },
  { id: 3, name: '粮油米面' },
  { id: 4, name: '茶叶蜂蜜' },
  { id: 5, name: '地方特产' },
  { id: 6, name: '肉禽蛋品' }
]

const images = {
  apples: '/demo/apples.webp',
  blueberries: '/demo/blueberries.webp',
  mango: '/demo/mango.webp',
  orange: '/demo/orange.webp',
  tomato: '/demo/tomato.webp',
  vegetables: '/demo/vegetables.webp',
  rice: '/demo/rice.webp',
  tea: '/demo/tea.webp',
  honey: '/demo/honey.webp',
  eggs: '/demo/eggs.webp',
  chicken: '/demo/chicken.webp',
  mushroom: '/demo/mushroom.webp'
}

export const mockProducts: ProductSummary[] = [
  { id: 1001, categoryId: 1, categoryName: '新鲜水果', name: '陕西洛川高原红富士苹果 5 斤装', price: 39.9, stock: 88, originPlace: '陕西延安', imageUrl: images.apples },
  { id: 1002, categoryId: 1, categoryName: '新鲜水果', name: '云南高原蓝莓 125g × 4 盒', price: 49.9, stock: 65, originPlace: '云南玉溪', imageUrl: images.blueberries },
  { id: 1003, categoryId: 1, categoryName: '新鲜水果', name: '海南金煌芒果 新鲜现摘 5 斤', price: 45.8, stock: 72, originPlace: '海南三亚', imageUrl: images.mango },
  { id: 1004, categoryId: 1, categoryName: '新鲜水果', name: '江西赣南脐橙 橙香多汁 10 斤', price: 59.9, stock: 51, originPlace: '江西赣州', imageUrl: images.orange },
  { id: 1005, categoryId: 2, categoryName: '时令蔬菜', name: '农家自然熟普罗旺斯番茄 2.5kg', price: 29.9, stock: 42, originPlace: '山东潍坊', imageUrl: images.tomato },
  { id: 1006, categoryId: 2, categoryName: '时令蔬菜', name: '高山有机时令蔬菜礼盒 8 袋', price: 69.0, stock: 30, originPlace: '云南昆明', imageUrl: images.vegetables },
  { id: 1007, categoryId: 5, categoryName: '地方特产', name: '东北农家马铃薯 2.5kg', price: 35.9, stock: 94, originPlace: '黑龙江牡丹江', imageUrl: images.mushroom },
  { id: 1008, categoryId: 3, categoryName: '粮油米面', name: '五常生态稻花香大米 5kg', price: 89.0, stock: 38, originPlace: '黑龙江五常', imageUrl: images.rice },
  { id: 1010, categoryId: 4, categoryName: '茶叶蜂蜜', name: '安溪高山铁观音 清香型 250g', price: 79.0, stock: 46, originPlace: '福建安溪', imageUrl: images.tea },
  { id: 1011, categoryId: 4, categoryName: '茶叶蜂蜜', name: '云南百花成熟蜂蜜 500g', price: 58.0, stock: 64, originPlace: '云南大理', imageUrl: images.honey },
  { id: 1012, categoryId: 4, categoryName: '茶叶蜂蜜', name: '安徽黄山毛峰 明前春茶 100g', price: 99.0, stock: 26, originPlace: '安徽黄山', imageUrl: images.tea },
  { id: 1015, categoryId: 6, categoryName: '肉禽蛋品', name: '农家散养土鸡蛋 30 枚', price: 36.9, stock: 49, originPlace: '湖北荆门', imageUrl: images.eggs },
  { id: 1016, categoryId: 6, categoryName: '肉禽蛋品', name: '农家鸡胸肉 500g', price: 35.0, stock: 28, originPlace: '山东临沂', imageUrl: images.chicken }
]
