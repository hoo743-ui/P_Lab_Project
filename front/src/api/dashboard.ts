import { api } from './client'

// 분석 세션 상태. 백엔드 AnalysisSession.Status 기준.
export type SessionStatus = 'UPLOADING' | 'QUEUED' | 'PROCESSING' | 'JUDGING' | 'SUBMITTED' | 'FAILED'

export type DashboardSession = {
  analysis_id: number
  status: SessionStatus
  submitted: boolean
  submitted_at: string | null
}

// GET /api/dashboard/field 응답의 data. 백엔드 DashboardResponses.Field 기준(snake_case).
export type FieldDashboard = {
  date: string // 요청한 날짜(YYYY-MM-DD)
  analysis: DashboardSession | null // 그 날짜의 분석 세션. 파일을 올리기 전이면 null
  inspection: { pending_check: number; in_progress: number; completed: number }
  maintenance: { submitted: number; confirmed: number }
  review: { total_sensors: number; reviewed_sensors: number; pending_reviews: number; pending_judgments: number }
}

// GET /api/dashboard/admin 응답의 data. 판정을 제출한(SUBMITTED) 세션이 있을 때만 analysis가 채워진다.
export type AdminDashboard = {
  date: string
  analysis: DashboardSession | null
  equipments: { equipment_id: number; equipment_code: string; equipment_name: string; status: string; risk_level: string | null; health_index: number | null }[]
  maintenance: { submitted: number; confirmed: number }
}

const pad = (n: number) => String(n).padStart(2, '0')
const iso = (d: Date) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`

/** 오늘 날짜(헤더에 표시) */
export const todayIso = () => iso(new Date())

/** 분석을 시작할 때 쓴 기록 날짜를 오늘 하루 기억해 둔다. CSV가 어제 기록이 아니어도 대시보드가 그 분석을 찾게 한다. */
export const rememberRecordDate = (date: string) => localStorage.setItem('plab:record-date', JSON.stringify({ on: todayIso(), date }))

/** 기록 날짜. 분석 세션은 CSV 기록 날짜(보통 어제)로 저장되므로 대시보드도 이 날짜로 조회한다. */
export const recordIso = () => {
  try {
    const m = JSON.parse(localStorage.getItem('plab:record-date') ?? 'null') as { on: string; date: string } | null
    if (m && m.on === todayIso()) return m.date
  } catch {
    // 저장값이 깨졌으면 어제 날짜로 돌아간다
  }
  const d = new Date()
  d.setDate(d.getDate() - 1)
  return iso(d)
}

export const getFieldDashboard = (date: string = recordIso()) => api.get<FieldDashboard>('/dashboard/field', { date })

export const getAdminDashboard = (date: string = recordIso()) => api.get<AdminDashboard>('/dashboard/admin', { date })
