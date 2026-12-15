import { useCallback, useEffect, useState } from 'react'
import { getInspection, listInspections, type InspectionDetail, type InspectionItem } from '../api/inspections'
import { listMaintenanceRecords, type MaintenanceRecord } from '../api/maintenance'
import { getAnalysisDetail } from '../api/analyses'

/** 정비 요청 한 줄 = 점검 지시의 센서 1개 + (있다면) 그 센서에 쓴 정비 기록 */
export type Row = { request: InspectionDetail; item: InspectionItem; record?: MaintenanceRecord; dataDate?: string }
export type RowState = 'review' | 'wait' | 'before'

// review = 현장 사용자가 쓰고 관리자 확인을 기다림, wait = 현장 확인은 했고 기록 작성을 기다림, before = 현장 확인 전
export const stateOf = (r: Row): RowState => (r.record ? 'review' : r.item.checked ? 'wait' : 'before')
const ORDER: Record<RowState, number> = { review: 0, wait: 1, before: 2 }

/** 점검 지시와 정비 기록을 불러와 "요청 현황"(확정 전)과 "정비 이력"(확정됨)으로 나눈다. */
export function useMaintenance() {
  const [data, setData] = useState<{ rows: Row[]; history: MaintenanceRecord[] } | null>(null)
  const [error, setError] = useState('')

  const reload = useCallback(async () => {
    try {
      const [list, records] = await Promise.all([listInspections(), listMaintenanceRecords()])
      const details = await Promise.all(list.items.map((r) => getInspection(r.request_id)))
      const byItem = new Map(records.items.map((r) => [r.inspection_item_id, r]))
      const ids = [...new Set(details.map((d) => d.analysis_id))]
      const dates = new Map(await Promise.all(ids.map(async (id) => [id, (await getAnalysisDetail(id).catch(() => null))?.data_date ?? ''] as const)))
      const latest = [...dates.values()].sort().at(-1) ?? ''
      const open = (r: Row) => !r.request.closes_at || new Date(r.request.closes_at) > new Date()
      const rows = details
        .flatMap((request) => request.items.map((item) => ({ request, item, record: byItem.get(item.item_id), dataDate: dates.get(request.analysis_id) })))
        .filter((r) => r.record?.status !== 'CONFIRMED' && (!!r.record || (r.dataDate === latest && open(r))))
        .sort((a, b) => a.item.equipment_name.localeCompare(b.item.equipment_name, 'ko', { numeric: true }) || ORDER[stateOf(a)] - ORDER[stateOf(b)] || a.item.item_id - b.item.item_id) // 1호기 → 2호기 → 3호기 순, 같은 설비 안에서는 확인 중 → 작성 대기 → 현장 확인 전
      const history = records.items.filter((r) => r.status === 'CONFIRMED').sort((a, b) => b.maintenance_date.localeCompare(a.maintenance_date) || b.record_id - a.record_id)
      setData({ rows, history })
      setError('')
    } catch (e) {
      setError((e as Error).message)
    }
  }, [])

  useEffect(() => { void reload() }, [reload])
  return { data, error, reload }
}
