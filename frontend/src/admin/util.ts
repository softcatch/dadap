import { CATEGORY_LABEL, type Category, type Status } from '../api'

export const STATUS_COLOR: Record<Status, string> = { NEEDS_REVIEW: 'gold', NEEDS_MANUAL: 'red', ANSWERED: 'green' }
export const ROLE_LABEL = { CUSTOMER: '고객', AGENT: '상담원', TECH: '수리 담당자', ADMIN: '관리자' } as const
export const CATEGORY_OPTIONS = (Object.keys(CATEGORY_LABEL) as Category[]).map(value => ({ value, label: CATEGORY_LABEL[value] }))

export const fmt = (iso: string) =>
  new Date(iso).toLocaleString('ko-KR', { month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', hour12: false })
export const fmtDate = (iso: string) => new Date(iso).toLocaleDateString('ko-KR')
// 고객에게는 인용 번호 [1] [2]가 보이지 않게 발송 직전에 뺀다.
export const stripCitations = (s: string) => s.replace(/\[\d+\]/g, '').trim()
