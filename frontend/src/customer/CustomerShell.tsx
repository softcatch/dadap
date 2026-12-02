// 고객 페이지 공용 가드 + 상단 바. 라우터는 계약상 고정이라 각 페이지가 이걸로 감싼다.
import type { ReactNode } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { Navigate, NavLink, useNavigate } from 'react-router-dom'
import { api, ApiError } from '../api'
import './customer.css'

export const Logo = () => <div className="logo">다<span>답</span></div>

export default function CustomerShell({ children }: { children: ReactNode }) {
  const me = useQuery({ queryKey: ['me'], queryFn: api.me })
  const qc = useQueryClient()
  const navigate = useNavigate()

  if (me.error instanceof ApiError && me.error.status === 401) return <Navigate to="/login" replace />
  if (me.data && me.data.role !== 'CUSTOMER') return <Navigate to="/admin" replace />

  const logout = async () => {
    await api.logout().catch(() => {}) // 실패해도 로그인 화면으로 보낸다
    qc.clear()
    navigate('/login', { replace: true })
  }

  return (
    <div className="cust">
      <header className="cust-top">
        <Logo />
        <nav aria-label="고객 메뉴">
          <NavLink to="/inquiries" end>내 문의 내역</NavLink>
          <NavLink to="/orders">주문 문의</NavLink>
          <NavLink to="/products">상품 문의</NavLink>
          <button type="button" className="link-btn" onClick={logout}>로그아웃</button>
        </nav>
      </header>
      {me.error ? <p className="error" role="alert">{me.error.message}</p>
        : me.data ? children : <p className="muted">불러오는 중…</p>}
    </div>
  )
}
