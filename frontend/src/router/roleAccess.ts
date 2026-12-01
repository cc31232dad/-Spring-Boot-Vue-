export function hasRequiredRole(roles: string[], requiredRole: string): boolean {
  return roles.includes(requiredRole) || (requiredRole === 'ADMIN' && roles.includes('SUPER_ADMIN'))
}
