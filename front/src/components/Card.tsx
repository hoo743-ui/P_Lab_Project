import type { HTMLAttributes } from 'react'
import './components.css'

type Props = HTMLAttributes<HTMLDivElement> & { tone?: 'default' | 'alert' }

// default = 흰 패널, alert = 분홍 테두리(미확인 설비 행 등)
export default function Card({ tone = 'default', className = '', ...rest }: Props) {
  return <div className={`ui-card ${tone} ${className}`.trim()} {...rest} />
}
