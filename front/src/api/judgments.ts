import { api } from './client'

export type Decision = 'ACTUAL_ANOMALY' | 'NORMAL'
export type Result = 'TRUE_POSITIVE' | 'FALSE_POSITIVE' | 'FALSE_NEGATIVE' | 'TRUE_NEGATIVE'
export type AiStatus = 'NORMAL' | 'ANOMALY' | 'UNANALYZED'

// 4분류 이름. 백엔드 Result 기준.
export const RESULT_LABEL: Record<Result, string> = { TRUE_POSITIVE: '정탐', FALSE_POSITIVE: '오경보', FALSE_NEGATIVE: '탐지 놓침', TRUE_NEGATIVE: '정상 확인' }

/** AI 판단 × 사람 판정 → 4분류. 백엔드 판정 저장 응답의 result와 같은 규칙이다. */
export const classify = (ai: AiStatus, human: Decision): Result =>
  ai === 'ANOMALY' ? (human === 'ACTUAL_ANOMALY' ? 'TRUE_POSITIVE' : 'FALSE_POSITIVE') : human === 'ACTUAL_ANOMALY' ? 'FALSE_NEGATIVE' : 'TRUE_NEGATIVE'

/** 센서 ai_status는 대소문자가 섞여 올 수 있어 대문자로 맞춘다. */
export const aiOf = (s: string | null | undefined): AiStatus => (s?.toUpperCase() === 'ANOMALY' ? 'ANOMALY' : s?.toUpperCase() === 'NORMAL' ? 'NORMAL' : 'UNANALYZED')

// GET /api/analyses/{id}/judgments 응답의 data. 백엔드 JudgmentListResponse 기준(snake_case).
export type JudgmentItem = {
  equipment_id: number
  sensor: string
  display_order: number
  ai_status: AiStatus
  judgment: Decision | null
  result: Result | null
  reviewed: boolean
  judged_by: { id: number; name: string; role: string } | null
  judged_at: string | null // Instant(Z). 실제 시각이라 브라우저 시간대로 보여 준다
  judgment_id: number | null // 판정을 저장하면 생긴다. 점검 지시는 이 ID로 보낸다
  inspection_requested: boolean // 이미 점검 지시를 보낸 센서(설비 단위로 1회만 지시)
  can_request_inspection: boolean
}
export type JudgmentList = {
  analysis_id: number
  submission_status: 'DRAFT' | 'SUBMITTED'
  total_sensor_count: number
  reviewed_sensor_count: number
  can_submit: boolean
  items: JudgmentItem[]
}

export const getJudgments = (analysisId: number) => api.get<JudgmentList>(`/analyses/${analysisId}/judgments`)

const sensorPath = (a: number, e: number, sensor: string) => `/analyses/${a}/equipment/${e}/sensors/${encodeURIComponent(sensor)}`

/** 판정 저장. 같은 값을 다시 보내도 확인 상태가 유지되므로 재시도해도 안전하다. */
export const saveJudgment = (a: number, e: number, sensor: string, judgment: Decision) => api.put<{ result: Result }>(`${sensorPath(a, e, sensor)}/judgment`, { judgment })

/** 센서 확인 완료. 판정을 바꾸면 확인이 초기화되므로 판정 저장 뒤에 부른다. */
export const reviewSensor = (a: number, e: number, sensor: string) => api.put<{ reviewed: boolean }>(`${sensorPath(a, e, sensor)}/review`)

/** 관리자에게 보내기. 3대 확인이 끝나야 한다(can_submit). */
export const submitAnalysis = (analysisId: number) => api.post<{ submitted_at: string }>(`/analyses/${analysisId}/submission`)
