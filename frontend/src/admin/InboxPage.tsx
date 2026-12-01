import { Alert, Card, Input, Select, Statistic, Table } from 'antd'
import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useLocation, useNavigate, useSearchParams } from 'react-router-dom'
import { api, STATUS_LABEL, type Category, type InquiryFilter, type InquiryRow, type Status } from '../api'
import { CATEGORY_OPTIONS, fmt } from './util'
import { CategoryTag, Conf, StatusTag } from './ui'

const PAGE_SIZE = 20
const STATUS_OPTIONS = [{ value: 'OPEN', label: '미처리' }, { value: 'ALL', label: '전체' }, ...(Object.keys(STATUS_LABEL) as Status[]).map(value => ({ value, label: STATUS_LABEL[value] }))]

const columns = [
  { title: '접수', dataIndex: 'createdAt', width: 120, render: (v: string) => <span className="adm-muted">{fmt(v)}</span> },
  { title: '상태', dataIndex: 'status', width: 130, render: (v: Status) => <StatusTag s={v} /> },
  { title: '스토어 · 모델', key: 'product', width: 190, ellipsis: true, render: (_: unknown, r: InquiryRow) => r.model ? `${r.storeName} · ${r.model}` : <span className="adm-muted">—</span> },
  // 상담원이 확정한 유형이 있으면 그걸 보여 준다
  { title: '유형', key: 'category', width: 120, render: (_: unknown, r: InquiryRow) => (
    <><CategoryTag c={r.finalCategory ?? r.aiCategory} />{r.finalCategory && <span className="adm-muted" style={{ fontSize: 12 }}>✓확정</span>}</>
  ) },
  { title: '신뢰도', dataIndex: 'confidence', width: 110, render: (v: number | null) => <Conf v={v} /> },
  { title: '내용', dataIndex: 'contentPreview', ellipsis: true },
  { title: '담당', dataIndex: 'assignee', width: 100, render: (v: string | null) => v ?? <span className="adm-muted">미배정</span> },
]

export default function InboxPage() {
  const navigate = useNavigate()
  const { search } = useLocation()
  const [sp, setSp] = useSearchParams()
  // URL이 필터의 원본. status가 없으면 기본값 미처리(검토 대기 + 수동 분류 필요), 'ALL'이면 전체.
  const status = sp.get('status') ?? 'OPEN'
  const category = sp.get('category') ?? undefined
  const q = sp.get('q') ?? ''
  const page = Number(sp.get('page') ?? 0)
  const filter: InquiryFilter = {
    status: status === 'ALL' ? undefined : (status as InquiryFilter['status']), category: category as Category | undefined,
    q: q || undefined, page, size: PAGE_SIZE,
  }

  const set = (k: string, v: string | undefined) => {
    const next = new URLSearchParams(sp)
    if (v) next.set(k, v); else next.delete(k)
    if (k !== 'page') next.delete('page')
    setSp(next, { replace: true })
  }

  const stats = useQuery({ queryKey: ['stats'], queryFn: api.stats, refetchInterval: 30000 })
  const list = useQuery({
    queryKey: ['inquiries', filter], queryFn: () => api.adminInquiries(filter),
    refetchInterval: 30000, placeholderData: keepPreviousData,
  })
  const s = stats.data
  const avg = s?.avgFirstResponseMinutes

  return (
    <>
      <div className="adm-head"><h1>문의함</h1></div>
      <div className="adm-stats">
        <Card><Statistic title="오늘 접수" value={s?.receivedToday ?? '—'} loading={stats.isPending} /></Card>
        <Card><Statistic title="미처리" value={s?.open ?? '—'} loading={stats.isPending} /></Card>
        <Card><Statistic title="오늘 답변" value={s?.answeredToday ?? '—'} loading={stats.isPending} /></Card>
        <Card><Statistic title="평균 첫 응답" value={avg == null ? '—' : `${avg}분`} loading={stats.isPending} /></Card>
      </div>
      <div className="adm-filters">
        <Select value={status} options={STATUS_OPTIONS} onChange={v => set('status', v)} style={{ width: 150 }} prefix="상태" />
        <Select value={category} options={CATEGORY_OPTIONS} onChange={v => set('category', v)} allowClear placeholder="전체" prefix="유형" style={{ width: 150 }} />
        <Input.Search key={q} defaultValue={q} onSearch={v => set('q', v.trim())} allowClear placeholder="주문번호·내용 검색" style={{ flex: 1, minWidth: 160 }} />
      </div>
      {list.error && <Alert type="error" title={list.error.message} style={{ marginBottom: 12 }} />}
      <Table<InquiryRow>
        rowKey="id" columns={columns} dataSource={list.data?.content} loading={list.isPending}
        scroll={{ x: 950 }} onRow={r => ({ onClick: () => navigate(`/admin/inquiries/${r.id}`, { state: { from: search } }), style: { cursor: 'pointer' } })}
        pagination={{
          current: page + 1, pageSize: PAGE_SIZE, total: list.data?.totalElements, showSizeChanger: false,
          onChange: p => set('page', p > 1 ? String(p - 1) : undefined),
        }}
      />
    </>
  )
}
