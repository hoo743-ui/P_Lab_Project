import { useEffect, useState } from 'react'
import { getEquipmentDetail, getSensorSeries, type AnalysisInterval, type EquipmentDetail, type SensorSeries } from '../api/analyses'
import { getJudgments, type Decision, type JudgmentList } from '../api/judgments'

/** 하루 안의 분(0~1440)과 값. 그래프 한 점. */
export type Pt = { m: number; v: number }
/** 이상 구간. n은 화면에 쓰는 구간 번호(시작 순서, 1부터). from·to는 하루 안의 분. */
export type Span = { n: number; from: number; to: number; interval: AnalysisInterval }

const SENSOR_LABELS: Record<string, { name: string; unit: string }> = {
  TP2: { name: 'TP2 압축기 압력', unit: 'bar' },
  TP3: { name: 'TP3 공압 패널 압력', unit: 'bar' },
  H1: { name: 'H1 필터 배출 압력', unit: 'bar' },
  DV_pressure: { name: 'DV 압력', unit: 'bar' },
  Reservoirs: { name: 'Reservoirs 저장 탱크 압력', unit: 'bar' },
  Oil_temperature: { name: '오일 온도', unit: '°C' },
  Motor_current: { name: '모터 전류', unit: 'A' },
}
export const sensorLabel = (code: string) => SENSOR_LABELS[code] ?? { name: code, unit: '' }

/** 시각 문자열 "YYYY-MM-DDTHH:MM:SS..."에서 시:분만 꺼낸다. Date로 바꾸면 브라우저 시간대로 밀린다. */
export const clock = (iso: string) => iso.slice(11, 16)
const minuteOf = (iso: string, day: string) => (iso.slice(0, 10) > day ? 1440 : +iso.slice(11, 13) * 60 + +iso.slice(14, 16) + +(iso.slice(17, 19) || 0) / 60)

/** 시작 시각 순으로 번호를 붙인 이상 구간 */
export const spansOf = (d: EquipmentDetail): Span[] =>
  [...d.intervals]
    .sort((a, b) => a.start_time.localeCompare(b.start_time))
    .map((interval, i) => ({ n: i + 1, interval, from: minuteOf(interval.start_time, d.data_date), to: minuteOf(interval.end_time, d.data_date) }))

/** 이 센서가 기여도 순위에 든 이상 구간. rank는 1부터. */
export const causesOf = (spans: Span[], sensor: string) =>
  spans.flatMap((s) => {
    const i = s.interval.top_sensors.findIndex((t) => t.sensor === sensor)
    return i < 0 ? [] : [{ span: s, rank: i + 1, share: s.interval.top_sensors[i].share_pct }]
  })

/** 3분 평균으로 줄인다(10초 8,640개 → 480개). 그래프를 가볍게 그리기 위함. */
export function downsample(s: SensorSeries, binMin = 3): Pt[] {
  const ser = s.sensor_series
  if (!ser) return []
  const day = s.start.slice(0, 10)
  const sums = new Map<number, [number, number]>()
  ser.timestamps.forEach((t, i) => {
    const v = ser.values[i]
    if (v == null || !Number.isFinite(v)) return
    const b = Math.floor(minuteOf(t, day) / binMin)
    const e = sums.get(b) ?? [0, 0]
    sums.set(b, [e[0] + v, e[1] + 1])
  })
  return [...sums].sort((a, b) => a[0] - b[0]).map(([b, [sum, n]]) => ({ m: b * binMin + binMin / 2, v: sum / n }))
}

/** 구간 안·밖 평균(원본 값 기준). spans가 비면 전체 평균. */
export function mean(s: SensorSeries, within?: { from: number; to: number } | 'outside', spans: Span[] = []): number | null {
  const ser = s.sensor_series
  if (!ser) return null
  const day = s.start.slice(0, 10)
  let sum = 0
  let n = 0
  ser.timestamps.forEach((t, i) => {
    const v = ser.values[i]
    if (v == null) return
    const m = minuteOf(t, day)
    const inside = spans.some((x) => m >= x.from && m < x.to)
    const ok = within === 'outside' ? !inside : within ? m >= within.from && m < within.to : true
    if (ok) {
      sum += v
      n++
    }
  })
  return n ? sum / n : null
}

export type EquipmentData = { detail: EquipmentDetail; spans: Span[]; raw: Record<string, SensorSeries>; pts: Record<string, Pt[]> }

/** 설비 한 대의 분석 결과와 센서 그래프. 분석이 끝나지 않은 설비는 그래프를 부르지 않는다(409). */
export function useEquipmentData(analysisId: number, equipmentId: number | undefined) {
  const [data, setData] = useState<EquipmentData | null>(null)
  const [error, setError] = useState('')
  useEffect(() => {
    if (!equipmentId) return
    let off = false
    setData(null)
    setError('')
    getEquipmentDetail(analysisId, equipmentId)
      .then(async (detail) => {
        const done = detail.status === 'COMPLETED'
        const got = done ? await Promise.all(detail.sensor_results.map((s) => getSensorSeries(analysisId, equipmentId, s.sensor_name))) : []
        if (off) return
        const raw = Object.fromEntries(got.map((s) => [s.sensor_name, s]))
        setData({ detail, spans: spansOf(detail), raw, pts: Object.fromEntries(got.map((s) => [s.sensor_name, downsample(s)])) })
      })
      .catch((e: Error) => !off && setError(e.message))
    return () => {
      off = true
    }
  }, [analysisId, equipmentId])
  return { data, error }
}

/** 분석 하나의 센서 판정 내역(GET /judgments). reload로 다시 받는다. */
export function useJudgments(analysisId: number | undefined) {
  const [list, setList] = useState<JudgmentList | null>(null)
  const [error, setError] = useState('')
  const [tick, setTick] = useState(0)
  useEffect(() => {
    if (!analysisId) return
    let off = false
    getJudgments(analysisId).then((l) => !off && setList(l), (e: Error) => !off && setError(e.message))
    return () => {
      off = true
    }
  }, [analysisId, tick])
  return { list, error, reload: () => setTick((t) => t + 1) }
}

// 판정은 설비를 완료할 때까지 브라우저에만 둔다(설비 단위 일괄 전송). 다른 브라우저로 접속하면 진행분이 보이지 않는다.
export type Staged = Record<string, { decision: Decision; at: string }>
const key = (a: number, e: number) => `plab:judgments:${a}:${e}`
export function loadStaged(a: number, e: number): Staged {
  try {
    return JSON.parse(localStorage.getItem(key(a, e)) ?? '{}') as Staged
  } catch {
    return {}
  }
}
export const saveStaged = (a: number, e: number, s: Staged) => localStorage.setItem(key(a, e), JSON.stringify(s))
export const clearStaged = (a: number, e: number) => localStorage.removeItem(key(a, e))

export const hm = (m: number) => `${Math.floor(m / 60)}시간 ${Math.round(m % 60)}분`
/** 월/일 시:분. 실제 시각(Instant)을 보여 줄 때 쓴다. */
export const stamp = (iso: string) => {
  const d = new Date(iso)
  const p = (n: number) => String(n).padStart(2, '0')
  return `${d.getMonth() + 1}/${d.getDate()} ${p(d.getHours())}:${p(d.getMinutes())}`
}
export const RISK_LABEL: Record<string, string> = { NORMAL: '정상', WARNING: '주의', DANGER: '위험' }
