import type { ButtonHTMLAttributes } from 'react'
import './components.css'

type Props = ButtonHTMLAttributes<HTMLButtonElement> & { variant?: 'dark' | 'light' }

// dark = 주 버튼(결과 보기 등), light = 흰 보조 버튼(로그아웃 등). 비활성은 disabled로 쓴다.
export default function Button({ variant = 'dark', className = '', type = 'button', ...rest }: Props) {
  return <button type={type} className={`ui-btn ${variant} ${className}`.trim()} {...rest} />
}
