// ② /inquiries — 내 문의. 미완료가 있으면 30초 폴링(overview §5 F2).
import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { api, customerStatusLabel } from '../api'
import CustomerShell from './CustomerShell'
import { pollInterval } from './poll'

const fmt = new Intl.DateTimeFormat('ko-KR', {
  timeZone: 'Asia/Seoul', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', hourCycle: 'h23',
})
const formatDate = (iso: string) => {
  const p = Object.fromEntries(fmt.formatToParts(new Date(iso)).map(x => [x.type, x.value]))
  return `${p.month}.${p.day} ${p.hour}:${p.minute}`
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
          <p className="muted">아직 남긴 문의가 없어요. <Link to="/products" style={{ color: 'var(--blue)' }}>새 문의 남기기</Link></p>
        ) : list.data.map(q => (
          <article key={q.id} className="list-item">
            <div className="row between">
              <div className="row">
                <span className={`badge ${q.status === 'ANSWERED' ? 'b-green' : 'b-blue'}`}>{customerStatusLabel(q.status)}</span>
                {q.model && <span className="muted">{q.storeName} · {q.model}</span>}
              </div>
              <time className="muted" dateTime={q.createdAt}>{formatDate(q.createdAt)}</time>
            </div>
            <p>{q.content}</p>
            {q.status === 'ANSWERED' && q.answer && (
              <details className="answer" open={q.id === latestAnswered}>
                <summary>답변 보기</summary>
                <div>{q.answer}</div>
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
