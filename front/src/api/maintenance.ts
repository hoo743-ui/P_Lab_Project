import { api } from './client'

export type RecordStatus = 'SUBMITTED' | 'CONFIRMED'

// GET /api/maintenance-records 응답의 항목. 백엔드 MaintenanceRecordListResponse.Item 기준(snake_case).
export type MaintenanceRecord = {
  record_id: number; request_id: number; inspection_item_id: number; equipment_id: number
  equipment_code: string; equipment_name: string; maintenance_date: string; part_name: string; action_description: string
  author_name: string; status: RecordStatus; is_edited: boolean; version: number; sensor: string; created_at: string
}

type Page = { items: MaintenanceRecord[]; page: number; size: number; total_elements: number; has_next: boolean }

// 수정·확정·삭제는 If-Match에 기록의 version을 ETag 형식("3")으로 보내야 한다. 다른 사람이 먼저 바꿨으면 거절된다.
const ifMatch = (version: number) => ({ 'If-Match': `"${version}"` })

export const listMaintenanceRecords = (status?: RecordStatus) => api.get<Page>('/maintenance-records', { status, size: 100 })

/** 현장 사용자가 점검 항목에 정비 기록을 쓴다. 쓰면 관리자 확인 대기(SUBMITTED)가 된다. */
export const createMaintenanceRecord = (inspectionItemId: number, maintenanceDate: string, partName: string, actionDescription: string) =>
  api.post<{ record_id: number; status: RecordStatus; version: number }>('/maintenance-records', {
    inspection_item_id: inspectionItemId, maintenance_date: maintenanceDate, part_name: partName, action_description: actionDescription,
  })

/** 관리자가 정비 기록을 고친다. */
export const updateMaintenanceRecord = (r: MaintenanceRecord, v: { maintenance_date: string; part_name: string; action_description: string }) =>
  api.patch<{ record_id: number; status: RecordStatus; version: number }>(`/maintenance-records/${r.record_id}`, v, ifMatch(r.version))

/** 관리자가 정비 기록을 확정한다. 확정하면 정비 이력으로 내려간다. */
export const confirmMaintenanceRecord = (r: MaintenanceRecord) =>
  api.post<{ record_id: number; status: RecordStatus; version: number }>(`/maintenance-records/${r.record_id}/confirmation`, undefined, ifMatch(r.version))

export const deleteMaintenanceRecord = (r: MaintenanceRecord) => api.delete<void>(`/maintenance-records/${r.record_id}`, ifMatch(r.version))
