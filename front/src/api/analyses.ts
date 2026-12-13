import { api } from './client'

export type EquipmentStatus = {
  equipment_id: number
  file_id: number | null
  status: 'QUEUED' | 'PROCESSING' | 'COMPLETED' | 'FAILED'
  error_code: string | null
  error_message: string | null
  can_retry: boolean // 실패 뒤 CSV를 다시 올려 검증을 통과해야 true
}

// GET /api/analyses/{id}/status 응답의 data. 백엔드 AnalysisStatusResponse 기준(snake_case).
export type AnalysisStatus = {
  analysis_id: number
  status: 'QUEUED' | 'PROCESSING' | 'JUDGING' | 'SUBMITTED' | 'FAILED' | 'UPLOADING'
  total_count: number
  completed_count: number
  failed_count: number
  failure_code: string | null
  failure_reason: string | null
  equipments: EquipmentStatus[]
}

/** 분석을 시작한다. 업로드 ID(= upload_id)로 첫 분석과 실패 뒤 재시도를 모두 처리한다. */
export const startAnalysis = (uploadId: number) => api.post<{ analysis_id: number; status: string }>('/analyses', { upload_id: uploadId })

export const getAnalysisStatus = (analysisId: number) => api.get<AnalysisStatus>(`/analyses/${analysisId}/status`)

// GET /api/analyses/{id} 응답의 data. 백엔드 AnalysisDetailResponse 기준(snake_case).
export type AnalysisDetail = {
  analysis_id: number
  data_date: string
  status: AnalysisStatus['status']
  submitted: boolean
  submitted_at: string | null
  ai_summary: string | null
  equipments: {
    equipment_id: number
    equipment_code: string
    equipment_name: string
    status: EquipmentStatus['status']
    ai_status: string | null // 설비 AI 판단. 센서와 같은 NORMAL / ANOMALY / UNANALYZED
    risk_level: string | null // NORMAL / WARNING / DANGER
    health_index: number | null
    alarm_hours: number | null
    unanalyzed_reason: string | null
    total_sensor_count: number
    reviewed_sensor_count: number
    reviewed: boolean // 센서를 모두 확인(판정)했는지
  }[]
}

export const getAnalysisDetail = (analysisId: number) => api.get<AnalysisDetail>(`/analyses/${analysisId}`)

export type AnalysisInterval = {
  interval_id: number
  start_time: string // 시간대 표기 없는 ISO. CSV 시각 그대로라 문자열을 잘라서 쓴다
  end_time: string
  alarm_minutes: number | null
  risk_level: string
  top_sensors: { sensor: string; share_pct: number }[] // 기여도 순
  description: string | null
}

// GET /api/analyses/{id}/equipment/{equipmentId} 응답의 data. 백엔드 EquipmentAnalysisResponse 기준.
export type EquipmentDetail = {
  equipment_id: number
  equipment_name: string
  data_date: string
  status: EquipmentStatus['status']
  ai_status: string | null
  risk_level: string | null
  health_index: number | null
  alarm_hours: number | null
  unanalyzed_reason: string | null
  ai_explanation: string | null
  explanation_status: string | null // PENDING / SUCCESS / FAILED
  reviewed: boolean
  sensor_results: {
    sensor_name: string
    ai_status: string
    reviewed: boolean
    ai_explanation: string | null
    explanation_status: string | null
  }[]
  intervals: AnalysisInterval[]
}

// GET .../series?sensor= 응답의 data. 시각은 UTC 표기(Z)지만 CSV 시각을 그대로 담은 값이라 문자열로 자른다.
export type SensorSeries = {
  sensor_name: string
  start: string
  sensor_series: { interval_sec: number; timestamps: string[]; values: (number | null)[] } | null
}

export const getEquipmentDetail = (analysisId: number, equipmentId: number) => api.get<EquipmentDetail>(`/analyses/${analysisId}/equipment/${equipmentId}`)

export const getSensorSeries = (analysisId: number, equipmentId: number, sensor: string) =>
  api.get<SensorSeries>(`/analyses/${analysisId}/equipment/${equipmentId}/series`, { sensor })
