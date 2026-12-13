import { api } from './client'

export type Role = 'USER' | 'ADMIN'
export type AuthUser = { id: number; email: string; name: string; role: Role; created_at: string }

export const ROLE_LABEL: Record<Role, string> = { USER: '현장 사용자', ADMIN: '관리자' }

export const login = (email: string, password: string, expected_role: Role) =>
  api.post<{ user: AuthUser }>('/auth/login', { email, password, expected_role }).then((r) => r.user)

export const me = () => api.get<{ user: AuthUser }>('/auth/me').then((r) => r.user)

export const logout = () => api.post<void>('/auth/logout')
