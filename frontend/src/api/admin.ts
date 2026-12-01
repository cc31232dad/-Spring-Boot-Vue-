import http from './http'

export interface DailySales { day: string; salesQuantity: number; salesAmount: number }
export interface FarmerSales { farmerId: number; farmerName: string; salesQuantity: number; salesAmount: number }
export interface AdminStatistics { salesAmount: number; salesQuantity: number; paidOrderCount: number; dailySales: DailySales[]; farmerRanking: FarmerSales[] }
export interface AdminUser { id: number; username: string; phone: string; enabled: boolean; roles: string[]; createdAt: string }
export interface AdminAuditLog { id: number; actorId: number; actorName: string; httpMethod: string; resourcePath: string; responseStatus: number; createdAt: string }

export async function getAdminStatistics(): Promise<AdminStatistics> {
  const { data } = await http.get('/admin/statistics')
  return data.data as AdminStatistics
}

export async function listAdmins(): Promise<AdminUser[]> {
  const { data } = await http.get('/admin/system/admins')
  return data.data as AdminUser[]
}

export async function createAdmin(payload: { username: string; password: string; phone: string }): Promise<AdminUser> {
  const { data } = await http.post('/admin/system/admins', payload)
  return data.data as AdminUser
}

export async function listAuditLogs(): Promise<AdminAuditLog[]> {
  const { data } = await http.get('/admin/system/audit-logs')
  return data.data as AdminAuditLog[]
}
