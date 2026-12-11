// 관리자가 설비 결과를 확인한 설비 ID. 확인 상태를 저장하는 API가 없어 브라우저에 둔다.
// shortcut: 다른 브라우저에서는 확인 상태가 보이지 않음, 백엔드에 확인 API가 생기면 교체
const key = (analysisId: number) => `plab:admin-confirmed:${analysisId}`

export const confirmedOf = (analysisId: number): number[] => {
  try {
    return JSON.parse(localStorage.getItem(key(analysisId)) ?? '[]') as number[]
  } catch {
    return []
  }
}

export const confirm = (analysisId: number, equipmentId: number) => {
  const ids = confirmedOf(analysisId)
  if (!ids.includes(equipmentId)) localStorage.setItem(key(analysisId), JSON.stringify([...ids, equipmentId]))
}
