import { useEffect, useRef, useState } from 'react'

export type Pos = 'above' | 'in' | 'below'

// 화면에 들어오면 'in', 나가면 나간 방향('above' 위 / 'below' 아래). 들어올 때마다 다시 감지한다.
export function useInView<T extends Element>() {
  const ref = useRef<T>(null)
  const [pos, setPos] = useState<Pos>('below')
  useEffect(() => {
    const el = ref.current
    if (!el) return
    const io = new IntersectionObserver(
      ([e]) => setPos(e.isIntersecting ? 'in' : e.boundingClientRect.top < 0 ? 'above' : 'below'),
      { threshold: 0.15 },
    )
    io.observe(el)
    return () => io.disconnect()
  }, [])
  return [ref, pos] as const
}
