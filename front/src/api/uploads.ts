import { api } from './client'

// POST /api/uploads 응답의 data. 백엔드 UploadResponse·FileValidationResponse 기준(JSON은 snake_case).
export type UploadedFileResult = {
  file_id: number
  equipment_id: number
  original_name: string
  file_size: number
  upload_version: number
  validation_status: 'VALID' | 'INVALID'
  row_count: number | null
  measurement_column_count: number | null
  start_timestamp: string | null
  end_timestamp: string | null
  validation_errors: string[] // 예: date_mismatch, missing_columns, invalid_interval
}

export type UploadResult = {
  upload_id: number
  data_date: string // YYYY-MM-DD
  status: string
  files: UploadedFileResult[]
}

/** CSV 1개를 올리고 서버 검증 결과를 받는다. 같은 날짜·설비로 다시 올리면 기존 파일을 바꾼다.
 * equipmentId는 호기 번호(1·2·3)를 그대로 쓴다. 설비 테이블이 1·2·3호기 순서로 들어 있다는 전제다. */
export const uploadCsv = (dataDate: string, equipmentId: number, file: File): Promise<UploadResult> =>
  api.upload<UploadResult>('/uploads', file, 'file', { data_date: dataDate, equipment_id: String(equipmentId) })
