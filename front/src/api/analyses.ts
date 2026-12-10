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
  equipments: {
    equipment_id: number
    equipment_code: string
    equipment_name: string
    status: EquipmentStatus['status']
    risk_level: string | null
    health_index: number | null
    total_sensor_count: number
    reviewed_sensor_count: number
    reviewed: boolean // 센서를 모두 확인(판정)했는지
  }[]
}

export const getAnalysisDetail = (analysisId: number) => api.get<AnalysisDetail>(`/analyses/${analysisId}`)
