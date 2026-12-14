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

export type InspectionStatus = 'PENDING_CHECK' | 'IN_PROGRESS' | 'COMPLETED'

// GET /api/inspection-requests 응답의 data. 백엔드 InspectionRequestListResponse 기준.
export type InspectionList = {
  items: { request_id: number; status: InspectionStatus; memo: string | null; requested_by_name: string; equipment_codes: string[]; total_item_count: number; checked_item_count: number; created_at: string; sensors: string[] }[]
  page: number; size: number; total_elements: number; has_next: boolean
}

export type InspectionItem = {
  item_id: number; judgment_id: number; equipment_id: number; equipment_code: string; equipment_name: string
  health_score: number | null; condition: string | null; checked: boolean; checked_at: string | null
  maintenance_record_ids: number[]; can_write_maintenance: boolean; sensor: string
}

// GET /api/inspection-requests/{id} 응답의 data. 백엔드 InspectionRequestDetailResponse 기준.
export type InspectionDetail = {
  request_id: number; analysis_id: number; status: InspectionStatus; memo: string | null
  requested_by: { id: number; name: string }; items: InspectionItem[]
  checked_item_count: number; total_item_count: number; created_at: string; closes_at: string | null
}

export const listInspections = () => api.get<InspectionList>('/inspection-requests', { size: 100 })
export const getInspection = (requestId: number) => api.get<InspectionDetail>(`/inspection-requests/${requestId}`)

/** 점검 항목을 현장에서 확인했는지 저장한다. 확인한 센서부터 정비 기록을 쓸 수 있다. */
export const checkInspectionItem = (requestId: number, itemId: number, checked: boolean) =>
  api.put<{ request_id: number; item_id: number; checked: boolean; status: InspectionStatus; checked_item_count: number; total_item_count: number; can_write_maintenance: boolean; sensor: string }>(
    `/inspection-requests/${requestId}/items/${itemId}/check`, { checked })
