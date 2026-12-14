const p = (n: number) => String(n).padStart(2, '0')

/** ISO 시각 → "11/26 20:02" */
export const when = (iso: string) => {
  const d = new Date(iso)
  return `${p(d.getMonth() + 1)}/${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}`
}
