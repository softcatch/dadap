import { App, Badge, Button, ConfigProvider, Result, Spin, Tag } from 'antd'
import koKR from 'antd/locale/ko_KR'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { Link, Navigate, Outlet, useLocation, useNavigate, useOutletContext } from 'react-router-dom'
import { api, ApiError, type Me } from '../api'
import { ROLE_LABEL } from './util'
import './admin.css'

const theme = { token: { colorPrimary: '#3182f6', fontFamily: 'Pretendard, -apple-system, sans-serif', borderRadius: 8, colorBgLayout: '#f4f5f7' } }

export default function AdminLayout() {
  const me = useQuery({ queryKey: ['me'], queryFn: api.me })
  return (
    <ConfigProvider theme={theme} locale={koKR}>
      <App>
        {me.isPending ? <Spin style={{ display: 'block', marginTop: 120 }} />
          : me.error instanceof ApiError && me.error.status === 401 ? <Navigate to="/login" replace />
          : me.error ? <Result status="error" title="사용자 정보를 불러오지 못했습니다" subTitle={me.error.message} />
          : me.data.role === 'CUSTOMER' ? <Navigate to="/inquiries" replace />
          : <Shell me={me.data} />}
      </App>
    </ConfigProvider>
  )
}

/** /admin 첫 화면: 수리 담당자는 수리, 나머지는 문의함. */
export function AdminHome() {
  const me = useOutletContext<Me>()
  return <Navigate to={me.role === 'TECH' ? '/admin/repairs' : '/admin/inbox'} replace />
}

function Shell({ me }: { me: Me }) {
  const { pathname } = useLocation()
  const navigate = useNavigate()
  const qc = useQueryClient()
  const { message } = App.useApp()
  const stats = useQuery({ queryKey: ['stats'], queryFn: api.stats, refetchInterval: 30000, enabled: me.role !== 'TECH' })

  const logout = async () => {
    try {
      await api.logout()
      qc.clear()
      navigate('/login', { replace: true })
    } catch (e) { message.error((e as Error).message) }
  }

  return (
    <div className="adm">
      <aside className="adm-side">
        <div className="adm-logo">다<span>답</span> <Tag>관리자</Tag></div>
        <nav className="adm-nav">
          {me.role !== 'TECH' && <Link to="/admin/inbox" className={/^\/admin\/(inbox|inquiries)/.test(pathname) ? 'on' : ''}>
            문의함 <Badge count={stats.data?.open} color="#f04452" />
          </Link>}
          {me.role !== 'AGENT' && <Link to="/admin/repairs" className={pathname.startsWith('/admin/repairs') ? 'on' : ''}>수리 · 재고</Link>}
          {me.role === 'ADMIN' && <Link to="/admin/knowledge" className={pathname.startsWith('/admin/knowledge') ? 'on' : ''}>지식창고</Link>}
        </nav>
        <div className="adm-user">
          <span><b>{me.username}</b> <span className="adm-muted">{ROLE_LABEL[me.role]}</span></span>
          <Button size="small" type="text" onClick={logout}>로그아웃</Button>
        </div>
      </aside>
      <main className="adm-main">{me.role === 'TECH' && !pathname.startsWith('/admin/repairs') ? <Navigate to="/admin/repairs" replace /> : <Outlet context={me} />}</main>
    </div>
  )
}
