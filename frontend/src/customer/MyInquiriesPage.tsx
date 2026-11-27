// ② /inquiries — 내 문의. 미완료가 있으면 30초 폴링(overview §5 F2).
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { api, CATEGORY_LABEL, customerStatusLabel, type Inquiry } from '../api'
import CustomerShell from './CustomerShell'
import { pollInterval } from './poll'

const fmt = new Intl.DateTimeFormat('ko-KR', {
  timeZone: 'Asia/Seoul', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', hourCycle: 'h23',
})
const formatDate = (iso: string) => {
  const p = Object.fromEntries(fmt.formatToParts(new Date(iso)).map(x => [x.type, x.value]))
  return `${p.month}.${p.day} ${p.hour}:${p.minute}`
}

function Rating({ q }: { q: Inquiry }) {
  const qc = useQueryClient()
  const rate = useMutation({
    mutationFn: (helpful: boolean) => api.rate(q.id, helpful),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['myInquiries'] }),
  })
  // ponytail: 예시 데이터 모드는 rate가 저장되지 않아 무효화 후에도 질문이 다시 보인다. isSuccess로 감사 문구를 먼저 띄운다.
  if (q.helpful !== null || rate.isSuccess) return <p className="hint" style={{ marginTop: 12 }}>평가해 주셔서 감사합니다</p>
  return (
    <div style={{ marginTop: 12 }}>
      <div className="row" style={{ gap: 6, flexWrap: 'wrap' }}>
        <span className="muted" style={{ fontSize: 13 }}>답변이 도움이 되었나요?</span>
        <button type="button" className="btn ghost sm" disabled={rate.isPending} onClick={() => rate.mutate(true)}>👍 네</button>
        <button type="button" className="btn ghost sm" disabled={rate.isPending} onClick={() => rate.mutate(false)}>👎 아니요</button>
      </div>
      {rate.isError && <p className="error" role="alert" style={{ marginTop: 8 }}>{rate.error.message}</p>}
    </div>
  )
}

function InquiryList() {
  const list = useQuery({
    queryKey: ['myInquiries'],
    queryFn: api.myInquiries,
    refetchInterval: query => pollInterval(query.state.data),
  })
  if (list.isPending) return <p className="muted">불러오는 중…</p>
  if (list.isError) return <p className="error" role="alert">{list.error.message}</p>

  const latestAnswered = list.data.find(q => q.status === 'ANSWERED')?.id // 목록은 최신순
  return (
    <>
      <h1 style={{ marginBottom: 16 }}>내 문의 내역</h1>
      <div className="card">
        {list.data.length === 0 ? (
          <p className="muted">아직 남긴 문의가 없어요. <Link to="/inquiries/new" style={{ color: 'var(--blue)' }}>새 문의 남기기</Link></p>
        ) : list.data.map(q => (
          <article key={q.id} className="list-item">
            <div className="row between">
              <div className="row">
                <span className={`badge ${q.status === 'ANSWERED' ? 'b-green' : 'b-blue'}`}>{customerStatusLabel(q.status)}</span>
                {q.category && <span className="muted">{CATEGORY_LABEL[q.category]}</span>}
              </div>
              <time className="muted" dateTime={q.createdAt}>{formatDate(q.createdAt)}</time>
            </div>
            <p>{q.content}</p>
            {q.status === 'ANSWERED' && q.answer && (
              <details className="answer" open={q.id === latestAnswered}>
                <summary>답변 보기</summary>
                <div>{q.answer}</div>
                <Rating q={q} />
              </details>
            )}
          </article>
        ))}
      </div>
    </>
  )
}

export default function MyInquiriesPage() {
  return <CustomerShell><InquiryList /></CustomerShell>
}
