import { api } from './client'

// GET /api/dashboard/field 응답의 data. Notion "현장 사용자 대시보드 조회" 기준(미검증 명세, 필드명 바뀔 수 있음).
export type AnalysisStatus = 'QUEUED' | 'RUNNING' | 'COMPLETED' | 'FAILED'

export type FieldDashboard = {
  date: string // YYYY-MM-DD
  can_upload: boolean
  analysis: {
    analysis_id: number
    status: AnalysisStatus
    file_count: number
    submission_status: string // 값 목록은 공통 변환표 (DRAFT, SUBMITTED)
    reviewed_sensor_count: number
    total_sensor_count: number
    submitted_at: string | null
  } | null // 분석 시작 전이면 null
  inspection: { pending_request_count: number; unchecked_item_count: number; latest_request_id: number | null }
  maintenance: { awaiting_record_count: number; pending_review_count: number }
  upload_id: number | null
}

// 백엔드 대시보드 API가 준비되면 false로 바꾼다. 그러면 아래 mock 대신 실제 호출을 쓴다.
const USE_MOCK = true

function today(): string {
  const d = new Date()
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
}

// 분석 시작 전 상태. 분석 후 화면을 만들 때 analysis 값을 채운 mock을 추가한다.
const mock = (): FieldDashboard => ({
  date: today(),
  can_upload: true,
  analysis: null,
  inspection: { pending_request_count: 0, unchecked_item_count: 0, latest_request_id: null },
  maintenance: { awaiting_record_count: 0, pending_review_count: 0 },
  upload_id: null,
})

/** date 생략 시 서버가 오늘로 처리한다. */
export const getFieldDashboard = (date?: string): Promise<FieldDashboard> =>
  USE_MOCK ? Promise.resolve(mock()) : api.get<FieldDashboard>('/dashboard/field', { date })
