// API 타입과 호출. 필드명은 백엔드 *Views.java와 같다.
// VITE_FIXTURES=true 이면 서버 없이 src/fixtures 데이터로 동작한다.
import * as fx from './fixtures'

export type Category = 'DELIVERY' | 'RETURN' | 'PAYMENT' | 'PRODUCT' | 'ACCOUNT' | 'ETC'
export type Status = 'NEEDS_REVIEW' | 'NEEDS_MANUAL' | 'ANSWERED'
export type Role = 'CUSTOMER' | 'AGENT' | 'ADMIN'
export type Me = { username: string; role: Role }
export type Product = { id: number; storeId: number; storeName: string; model: string; kind: string | null; url?: string | null }
export type Order = {
  id: number; orderNo: string; productId: number; storeName: string; model: string; url: string | null
  orderedOn: string; deliveredOn: string | null; daysSinceDelivery: number | null
}
export type Inquiry = {
  id: number; storeName: string | null; model: string | null; orderNo: string | null; content: string
  status: Status; createdAt: string
  answer?: string | null; answeredAt?: string | null // 확정 전에는 고객 응답에 없다
}
export type InquiryRow = {
  id: number; storeName: string | null; model: string | null; orderNo: string | null; status: Status
  contentPreview: string; assignee: string | null; createdAt: string
}
export type Citation = { no: number; code: string | null; title: string; section: string | null; snippet: string
  text?: string | null // 청크 전체. 옛 근거에는 없다
  url: string | null; screen: string | null; checkedOn: string | null }
export type InquiryDetail = Inquiry & {
  askItems: string | null; customer: string; maskedCount: number
  draft: string | null; citations: Citation[]; aiModel: string | null; aiLatencyMs: number | null; answeredBy: string | null
  storeId: number | null
  orderedOn?: string | null; deliveredOn?: string | null; daysSinceDelivery?: number | null
}
export type Stats = { receivedToday: number; open: number; answeredToday: number; avgFirstResponseMinutes: number | null }
export type KnowledgeDoc = {
  id: number; title: string; category: Category | null; sourceUrl: string | null; chunkCount: number; createdAt: string
}
export type Page<T> = { content: T[]; totalElements: number; page: number; size: number }
export type InquiryFilter = { status?: Status | 'OPEN'; q?: string; page?: number; size?: number }

export const CATEGORY_LABEL: Record<Category, string> = {
  DELIVERY: '배송', RETURN: '환불·반품', PAYMENT: '결제', PRODUCT: '상품', ACCOUNT: '회원', ETC: '기타',
}
export const STATUS_LABEL: Record<Status, string> = { NEEDS_REVIEW: '검토 대기', NEEDS_MANUAL: '직접 작성 대기', ANSWERED: '답변 완료' }
export const customerStatusLabel = (s: Status) => (s === 'ANSWERED' ? '답변 완료' : '확인 중')

const FIXTURES = import.meta.env.VITE_FIXTURES === 'true'

export class ApiError extends Error {
  status: number
  constructor(status: number, message: string) { super(message); this.status = status }
}

async function http<T>(path: string, init?: RequestInit): Promise<T> {
  const res = await fetch(path, { credentials: 'include', ...init })
  if (!res.ok) {
    const body = await res.json().catch(() => ({}))
    throw new ApiError(res.status, body.message ?? res.statusText)
  }
  return res.status === 204 ? (undefined as T) : res.json()
}
const json = (method: string, body: unknown): RequestInit =>
  ({ method, headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) })
const fake = <T>(v: T) => new Promise<T>(r => setTimeout(() => r(structuredClone(v)), 200))

export const api = {
  login: (username: string, password: string) => FIXTURES ? (localStorage.setItem('fx-user', username), fake(fx.me(username))) :
    http<Me>('/api/login', { method: 'POST', body: new URLSearchParams({ username, password }) }),
  logout: () => FIXTURES ? fake(undefined) : http<void>('/api/logout', { method: 'POST' }),
  me: () => FIXTURES ? fake(fx.me(localStorage.getItem('fx-user') ?? 'customer1')) : http<Me>('/api/me'),

  products: () => FIXTURES ? fake(fx.products) : http<Product[]>('/api/products'),
  orders: () => FIXTURES ? fake(fx.orders) : http<Order[]>('/api/orders/mine'),
  createInquiry: (b: { productId?: number; orderId?: number; content: string }) =>
    FIXTURES ? fake(fx.inquiries[0]) : http<Inquiry>('/api/inquiries', json('POST', b)),
  myInquiries: () => FIXTURES ? fake(fx.inquiries) : http<Inquiry[]>('/api/inquiries/mine'),
  myInquiry: (id: number) => FIXTURES ? fake(fx.inquiries.find(i => i.id === id)!) : http<Inquiry>(`/api/inquiries/${id}`),

  adminInquiries: (f: InquiryFilter = {}) => {
    if (FIXTURES) return fake(fx.rowsPage)
    const qs = new URLSearchParams(Object.entries(f).filter(([, v]) => v !== undefined && v !== '').map(([k, v]) => [k, String(v)]))
    return http<Page<InquiryRow>>(`/api/admin/inquiries?${qs}`)
  },
  stats: () => FIXTURES ? fake(fx.stats) : http<Stats>('/api/admin/inquiries/stats'),
  adminInquiry: (id: number) => FIXTURES ? fake(fx.detail) : http<InquiryDetail>(`/api/admin/inquiries/${id}`),
  redraft: (id: number) => FIXTURES ? fake(fx.detail) : http<InquiryDetail>(`/api/admin/inquiries/${id}/redraft`, { method: 'POST' }),
  answer: (id: number, answer: string) =>
    FIXTURES ? fake({ ...fx.detail, status: 'ANSWERED' as Status, answer }) : http<InquiryDetail>(`/api/admin/inquiries/${id}/answer`, json('POST', { answer })),


  knowledge: () => FIXTURES ? fake(fx.docs) : http<KnowledgeDoc[]>('/api/admin/knowledge'),
  uploadKnowledge: (form: FormData) => FIXTURES ? fake(fx.docs[0]) : http<KnowledgeDoc>('/api/admin/knowledge', { method: 'POST', body: form }),
  deleteKnowledge: (id: number) => FIXTURES ? fake(undefined) : http<void>(`/api/admin/knowledge/${id}`, { method: 'DELETE' }),
}
