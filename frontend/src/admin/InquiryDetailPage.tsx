import { useState } from 'react'
import { Alert, App, Button, Card, Input, Popconfirm, Result, Spin, Typography } from 'antd'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom'
import { api, type Citation, type InquiryDetail } from '../api'
import { fmt, stripCitations } from './util'
import { StatusTag } from './ui'

// 라우트 파라미터가 바뀌면 편집 중인 초안 상태도 새로 시작하도록 key로 다시 마운트.
export default function InquiryDetailPage() {
  const { id } = useParams()
  return <Detail key={id} id={Number(id)} />
}

// [전화번호] 같은 마스킹 토큰을 회색 코드 배지로 강조. 숫자 인용 [1]은 건드리지 않는다.
const Masked = ({ text }: { text: string }) =>
  text.split(/(\[[^\]\d\s][^\]\s]{0,19}\])/).map((part, i) => (i % 2 ? <Typography.Text code key={i}>{part}</Typography.Text> : part))

function Detail({ id }: { id: number }) {
  const qc = useQueryClient()
  const { message } = App.useApp()
  const navigate = useNavigate()
  const inbox = `/admin/inbox${(useLocation().state as { from?: string } | null)?.from ?? ''}` // 문의함에서 들어올 때의 필터 유지
  const q = useQuery({ queryKey: ['inquiry', id], queryFn: () => api.adminInquiry(id) })
  const [edited, setEdited] = useState<string | null>(null) // null = 서버 초안 그대로

  const onSuccess = (d: InquiryDetail, msg: string) => {
    qc.setQueryData(['inquiry', id], d) // 응답이 곧 최신 상세라 다시 받지 않고 그대로 넣는다
    qc.invalidateQueries({ queryKey: ['inquiries'] })
    qc.invalidateQueries({ queryKey: ['stats'] })
    message.success(msg)
  }
  const onError = (e: Error) => message.error(e.message)
  const redraft = useMutation({ mutationFn: () => api.redraft(id), onSuccess: d => { setEdited(null); onSuccess(d, '초안을 다시 생성했습니다') }, onError })
  const send = useMutation({ mutationFn: (a: string) => api.answer(id, a), onSuccess: d => { onSuccess(d, '답변을 발송했습니다'); navigate(inbox) }, onError })

  if (q.isPending) return <Spin style={{ display: 'block', marginTop: 120 }} />
  if (q.error) return <Result status="error" title="문의를 불러오지 못했습니다" subTitle={q.error.message} extra={<Link to="/admin/inbox">문의함으로</Link>} />
  const d = q.data
  const text = edited ?? d.draft ?? ''
  const dirty = edited !== null && edited !== (d.draft ?? '')
  const answered = d.status === 'ANSWERED'
  const toSend = stripCitations(text)

  return (
    <>
      <div className="adm-head">
        <div style={{ minWidth: 0 }}>
          <Link to={inbox} className="adm-muted">← 문의함</Link>
          <h1 style={{ marginTop: 6, overflowWrap: 'anywhere' }}>{d.content.slice(0, 40)}{d.content.length > 40 && '…'}</h1>
        </div>
        <StatusTag s={d.status} />
      </div>
      <div className="adm-detail">
        <div className="adm-col">
          <Card title="고객 문의" extra={<span className="adm-muted">{fmt(d.createdAt)}</span>}>
            {d.model && <p style={{ marginBottom: 8 }}><b>{d.storeName} · {d.model}</b></p>}
            <p className="adm-muted" style={{ marginBottom: 8 }}>{d.orderNo
              ? <>구매 후 · 주문 {d.orderNo} · 주문일 {d.orderedOn} · {d.deliveredOn ? <b>수령 후 {d.daysSinceDelivery}일</b> : '배송 중'}</>
              : '구매 전 문의'}</p>
            <p className="adm-body"><Masked text={d.content} /></p>
            {d.askItems && <p className="adm-muted" style={{ marginTop: 10, fontSize: 12 }}>확인할 항목: {d.askItems}</p>}
            {d.maskedCount > 0 && <p className="adm-muted" style={{ marginTop: 10, fontSize: 12 }}>🔒 개인정보 {d.maskedCount}건 마스킹됨</p>}
          </Card>
          <Card title="AI 정보"><span className="adm-muted">모델 {d.aiModel ?? '—'} · {d.aiLatencyMs != null ? `${d.aiLatencyMs}ms` : '—'}</span></Card>
        </div>

        {answered ? (
          <div className="adm-col">
          <Card title="보낸 답변" extra={<span className="adm-muted">{d.answeredBy ?? '—'} · {d.answeredAt && fmt(d.answeredAt)}</span>}>
            <p className="adm-body">{d.answer}</p>
          </Card>
          </div>
        ) : (
          <Card title="답변 초안" extra={
            <Popconfirm title="편집한 내용을 새 초안으로 덮어쓸까요?" disabled={!dirty} onConfirm={() => redraft.mutate()}>
              <Button size="small" loading={redraft.isPending} onClick={() => !dirty && redraft.mutate()}>↻ 다시 생성</Button>
            </Popconfirm>
          }>
            {d.draft == null && <Alert type="info" title="AI 초안을 만들지 못했습니다. 직접 작성하거나 다시 생성하세요." style={{ marginBottom: 12 }} />}
            <Input.TextArea value={text} onChange={e => setEdited(e.target.value)} autoSize={{ minRows: 8 }} maxLength={3000} showCount style={{ lineHeight: 1.7 }} />
            {d.citations.length > 0 && <h3 style={{ margin: '20px 0 4px', fontSize: 15 }}>근거 문서</h3>}
            {d.citations.map(c => <SourceCard key={c.no} c={c} />)}
            <div style={{ marginTop: 20, display: 'flex', justifyContent: 'flex-end' }}>
              <Popconfirm title="고객에게 발송할까요?" description="인용 번호 [n]은 빼고 보냅니다." onConfirm={() => send.mutate(toSend)}>
                <Button type="primary" loading={send.isPending} disabled={!toSend}>발송</Button>
              </Popconfirm>
            </div>
          </Card>
        )}
      </div>
    </>
  )
}

/** 근거 카드: 앞 200자를 보여 주고, 잘렸으면 그 자리에서 청크 전체로 펼친다. 원문 화면은 새 탭. */
function SourceCard({ c }: { c: Citation }) {
  const [open, setOpen] = useState(false)
  const long = !!c.text && c.text !== c.snippet
  return (
    <div className="adm-src">
      <b>[{c.no}]</b>{c.title}{c.section && ` › ${c.section}`}
      <div className="adm-muted" style={{ marginTop: 4, whiteSpace: 'pre-wrap' }}>{open && c.text ? c.text : c.snippet}</div>
      <div style={{ marginTop: 4, fontSize: 12, display: 'flex', gap: 8, alignItems: 'center' }}>
        {long && <Button type="link" size="small" style={{ padding: 0, height: 'auto', fontSize: 12 }} aria-expanded={open} onClick={() => setOpen(!open)}>{open ? '접기' : '펼치기'}</Button>}
        {/* 옛 문의의 근거에는 출처가 없다. 주소는 http(s)만 링크로 연다. */}
        {c.url && /^https?:\/\//.test(c.url) && (
          <span><a href={c.url} target="_blank" rel="noreferrer">{c.screen ?? '출처'}</a> <span className="adm-muted">· 확인일 {c.checkedOn ?? '—'}</span></span>
        )}
      </div>
    </div>
  )
}
