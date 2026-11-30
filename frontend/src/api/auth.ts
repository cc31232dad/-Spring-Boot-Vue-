import { isAxiosError } from 'axios'
import http from './http'

export interface ApiEnvelope<T> {
  code: number
  message: string
  data: T
}

export interface LoginPayload {
  username: string
  password: string
  role?: 'USER' | 'FARMER' | 'ADMIN'
}

export interface RegisterPayload extends LoginPayload {
  phone: string
}

export interface TokenResponse {
  tokenType: 'Bearer'
  accessToken: string
}

export interface CurrentUser {
  userId: number
  username: string
  roles: string[]
}

export interface FarmerApplicationPayload {
  phone: string; password: string; realName: string; idCard: string; province: string; city: string; district: string
  detailAddress: string; category: string; licenseNo?: string
}

export interface FarmerApplicationView extends FarmerApplicationPayload {
  id: number; userId: number; status: 'PENDING' | 'APPROVED' | 'REJECTED'; rejectReason?: string
}

function unwrap<T>(response: ApiEnvelope<T>): T {
  if (response.code !== 0) {
    throw new Error(response.message || '请求未成功，请稍后重试。')
  }

  return response.data
}

export async function login(payload: LoginPayload): Promise<TokenResponse> {
  const { data } = await http.post<ApiEnvelope<TokenResponse>>('/auth/login', payload)
  return unwrap(data)
}

export async function register(payload: RegisterPayload): Promise<CurrentUser> {
  const { data } = await http.post<ApiEnvelope<CurrentUser>>('/auth/register', payload)
  return unwrap(data)
}

export async function applyFarmer(payload: FarmerApplicationPayload): Promise<FarmerApplicationView> {
  const { data } = await http.post<ApiEnvelope<FarmerApplicationView>>('/auth/farmer/apply', payload)
  return unwrap(data)
}

export async function me(): Promise<CurrentUser> {
  const { data } = await http.get<ApiEnvelope<CurrentUser>>('/auth/me')
  return unwrap(data)
}

export function errorMessage(error: unknown): string {
  if (isAxiosError<ApiEnvelope<unknown>>(error)) {
    const code = error.response?.data?.code
    const messages: Record<number, string> = {
      1001: '该用户名或手机号已被使用。',
      1002: '账号或密码不正确。',
      1003: '请先登录后再操作。',
      1004: '当前账号无权执行此操作。',
      1005: '填写的信息不符合要求，请检查后重试。',
      1006: '商品不存在或已下架。',
      1009: '商品当前不可购买。',
      1010: '库存不足，请调整数量后重试。',
      1011: '订单不存在。',
      1012: '订单状态已变更，当前操作无法执行。',
      1013: '秒杀活动不存在或已不可用。',
      1014: '秒杀活动尚未开始。',
      1015: '秒杀活动已结束。',
      1016: '秒杀商品已售罄。',
      1017: '您已参加过该活动，取消订单后也不能再次抢购。',
      1018: '活动当前无法发布或操作，请检查状态、时间和可用库存。',
      1019: '抢购订单创建失败，请稍后重试。',
      1025: '您的入驻申请正在审核中，请耐心等待。',
      1026: '您的入驻申请未通过，可在农户注册页修改资料后重新提交。',
      1034: '平台可用资金不足。',
      1035: '平台资金操作无效，请刷新后重试。',
    }
    return (code && messages[code]) || error.response?.data?.message || '网络连接异常，请稍后重试。'
  }

  return error instanceof Error ? error.message : '操作未完成，请稍后重试。'
}
