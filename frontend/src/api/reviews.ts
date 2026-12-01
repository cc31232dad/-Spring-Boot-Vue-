import http from './http'

export interface ProductReview {
  id: number
  orderId: number
  orderItemId: number
  productId: number
  rating: number
  content: string
  buyerName: string
  createdAt: string
}

export interface CreateReviewPayload {
  orderItemId: number
  rating: number
  content: string
}

export async function listProductReviews(productId: number): Promise<ProductReview[]> {
  const { data } = await http.get(`/products/${productId}/reviews`)
  return data.data as ProductReview[]
}

export async function listOrderReviews(orderId: number): Promise<ProductReview[]> {
  const { data } = await http.get(`/orders/${orderId}/reviews`)
  return data.data as ProductReview[]
}

export async function createReview(orderId: number, payload: CreateReviewPayload): Promise<ProductReview> {
  const { data } = await http.post(`/orders/${orderId}/reviews`, payload)
  return data.data as ProductReview
}
