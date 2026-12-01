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
  rememberMe?: boolean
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

export interface ForgotPasswordView {
  message: string
  resetToken?: string
  expiresAt?: string
}

export async function forgotPassword(identifier: string): Promise<ForgotPasswordView> {
  const { data } = await http.post('/auth/password/forgot', { identifier })
  return data.data as ForgotPasswordView
}

export async function resetPassword(token: string, newPassword: string): Promise<void> {
  await http.post('/auth/password/reset', { token, newPassword })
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
      1007: '商品分类不存在。',
      1008: '购物车商品不存在或已被移除。',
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
      1020: '收货地址不存在。',
      1021: '收藏记录不存在。',
      1022: '用户不存在。',
      1023: '商品当前状态不允许该操作。',
      1024: '当前密码不正确。',
      1025: '您的入驻申请正在审核中，请耐心等待。',
      1026: '您的入驻申请未通过，可在农户注册页修改资料后重新提交。',
      1027: '农户申请状态已变化，请刷新后重试。',
      1028: '农户资料不存在。',
      1029: '支付单不存在。',
      1030: '支付单状态已变化，请刷新后重试。',
      1031: '支付验签失败，请重新发起支付。',
      1032: '支付金额与订单金额不一致。',
      1033: '支付单已过期，请重新创建支付单。',
      1034: '平台可用资金不足。',
      1035: '平台资金操作无效，请刷新后重试。',
      1036: '重置凭证无效或已过期，请重新获取。',
      1037: '当前订单商品不能评价或已经评价过。',
      1038: '售后申请不存在。',
      1039: '当前订单或售后状态不允许该操作。',
      1041: '管理员操作无效，请刷新后重试。',
      1042: '请求的接口不存在。',
      1043: '当前操作方式不被支持。',
    }
    return (code && messages[code]) || error.response?.data?.message || '网络连接异常，请稍后重试。'
  }

  return error instanceof Error ? error.message : '操作未完成，请稍后重试。'
}
