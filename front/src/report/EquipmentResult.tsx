import { useNavigate, useParams } from 'react-router'
import { useAuthUser } from '../components/RequireAuth'
import Button from '../components/Button'
import Card from '../components/Card'
import PageTitle from '../components/PageTitle'
import { Sparkline } from './Charts'
import { causesOf, useEquipmentData } from './data'
import AiSummary from './AiSummary'
import ReportShell from './ReportShell'
import SensorTable from './SensorTable'

// 설비 분석 결과(Figma 07). AI 요약, 이상 구간, 센서 7개 하루 그래프를 보여 주고 센서 판정으로 넘어간다.
export default function EquipmentResult() {
  const navigate = useNavigate()
  const user = useAuthUser()
  const p = useParams()
  const analysisId = Number(p.analysisId)
  const equipmentId = Number(p.equipmentId)
  const { data, error } = useEquipmentData(analysisId, equipmentId)
  const back = <Button variant="light" className="rbtn" onClick={() => navigate(`/report/${analysisId}`)}>← 리포트 확인하기</Button>

  if (error) return <ReportShell>{back}<p>분석 결과를 불러오지 못했습니다. {error}</p></ReportShell>
  if (!data) return <ReportShell>{back}</ReportShell>

  const { detail, spans } = data
  const name = detail.equipment_name
  if (detail.status !== 'COMPLETED')
    return <ReportShell>{back}<PageTitle title={`${name} 분석 결과`} description={detail.unanalyzed_reason ?? '이 설비는 분석을 마치지 못해 결과를 볼 수 없습니다.'} /></ReportShell>

  // 판정은 설비를 완료하면 확정된다. 확정된 설비와 관리자는 보기만 한다.
  const readOnly = detail.reviewed || user.role === 'ADMIN'
  const go = () => navigate(readOnly ? `/report/${analysisId}/equipment/${equipmentId}/done` : `/report/${analysisId}/equipment/${equipmentId}/sensor/1`)

  return (
    <ReportShell>
      {back}
      <PageTitle title={`${name} 분석 결과`} description={`${name} 분석 결과입니다. 센서 ${detail.sensor_results.length}개를 하나씩 보며 이상인지 정상인지 판정하세요. 판정은 이 브라우저에 임시 저장되고, 설비 완료를 눌러야 확정됩니다.`} />

      <AiSummary data={data} />

      <Card className="rrecords">
        <h2>{name} 센서 {detail.sensor_results.length}개 기록 <span>{detail.data_date.slice(5).replace('-', '/')} 00:00~24:00</span></h2>
        <SensorTable data={data} group={`아날로그 ${detail.sensor_results.length}개`}>
          {(sensor) => <Sparkline pts={data.pts[sensor] ?? []} spans={spans} cause={causesOf(spans, sensor).map((c) => c.span)} />}
        </SensorTable>
      </Card>

      <div className="rcta"><Button className="big" onClick={go}>{readOnly ? `${name} 판정 결과 보기` : `${name} 센서 판정하기`}</Button></div>
    </ReportShell>
  )
}
