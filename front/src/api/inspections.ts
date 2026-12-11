import { api } from './client'

// POST /api/inspection-requests 응답의 data. 백엔드 CreateInspectionResponse 기준(snake_case).
export type InspectionCreated = {
  request_id: number
  analysis_id: number
  status: string
  memo: string | null
  items: { item_id: number; judgment_id: number; equipment_id: number; checked: boolean; sensor: string }[]
  created_at: string
}

/** 센서 점검 지시를 보낸다. 판정 ID로 센서를 고르고, 설비마다 1회만 보낼 수 있다(재지시 불가). */
export const createInspection = (analysisId: number, judgmentIds: number[], memo?: string) =>
  api.post<InspectionCreated>('/inspection-requests', { analysis_id: analysisId, judgment_ids: judgmentIds, ...(memo ? { memo } : {}) })
