// 서버 없이 화면을 만들 때 쓰는 예시 데이터. 시안(design/mockup.html)의 내용과 같다. 모든 데이터는 가상.
import type { Inquiry, InquiryDetail, KnowledgeDoc, Me, Page, InquiryRow, Part, Product, Repair, Stats } from '../api'

export const me = (username: string): Me =>
  ({ username, role: username.startsWith('admin') ? 'ADMIN' : username.startsWith('agent') ? 'AGENT' : username.startsWith('tech') ? 'TECH' : 'CUSTOMER' })

export const products: Product[] = [
  { id: 1, storeId: 1, storeName: '루메나', model: 'FAN STAND 3Z', kind: '탁상용 무선 선풍기', url: 'https://brand.naver.com/lumena/products/8472530106' },
  { id: 2, storeId: 1, storeName: '루메나', model: 'FAN STAND 4', kind: '탁상용 무선 선풍기' },
  { id: 3, storeId: 2, storeName: '쿠쿠전자', model: 'CRP-JHP0610FG', kind: '6인용 IH 밥솥' },
]

export const parts: Part[] = [
  { id: 1, storeId: 1, storeName: '루메나', name: 'FAN STAND 3Z 날개 (가상)', qty: 10 },
  { id: 2, storeId: 2, storeName: '쿠쿠전자', name: '6인용 내솥 (가상)', qty: 0 },
]
export const repairs: Repair[] = [
  { id: 1, inquiryId: 101, storeName: '루메나', model: 'FAN STAND 3Z', partId: 1, partName: 'FAN STAND 3Z 날개 (가상)', status: 'RECEIVED', completedBy: null, completedAt: null, createdAt: '2026-12-01T01:00:00Z' },
  { id: 2, inquiryId: 103, storeName: '쿠쿠전자', model: 'CRP-JHP0610FG', partId: 2, partName: '6인용 내솥 (가상)', status: 'WAITING_PART', completedBy: null, completedAt: null, createdAt: '2026-12-01T02:00:00Z' },
]

export const inquiries: Inquiry[] = [
  { id: 101, storeName: '루메나', model: 'FAN STAND 3Z', orderNo: '20261126-004821', status: 'ANSWERED',
    content: '지난주에 받은 니트가 사이즈가 안 맞아서 반품하고 싶어요. 택은 안 뗐고 포장도 그대로입니다. 반품 배송비는 얼마인가요? 연락은 [전화번호]로 주세요.',
    answer: "안녕하세요, 고객님. 택과 포장이 그대로라면 수령 후 7일 이내 반품이 가능합니다. 단순 변심 반품은 왕복 배송비 6,000원이 환불 금액에서 차감됩니다. 마이페이지 > 주문내역에서 '반품 신청'을 눌러 주세요.",
    answeredAt: '2026-11-26T05:20:00Z', createdAt: '2026-11-26T05:02:00Z' },
  { id: 102, storeName: '루메나', model: 'FAN STAND 3Z', orderNo: null, status: 'NEEDS_REVIEW', answer: null, answeredAt: null,
    content: '출고됐다는데 송장 조회가 안 돼요', createdAt: '2026-11-26T06:40:00Z' },
  { id: 103, storeName: '루메나', model: 'FAN STAND 3Z', orderNo: null, status: 'ANSWERED', answeredAt: '2026-11-20T01:00:00Z',
    content: '카드 할부가 적용됐는지 궁금해요', answer: '네, 3개월 무이자 할부로 결제되었습니다.', createdAt: '2026-11-20T00:13:00Z' },
]

export const rowsPage: Page<InquiryRow> = {
  page: 0, size: 20, totalElements: 5, content: [
    { id: 101, storeName: '루메나', model: 'FAN STAND 3Z', status: 'NEEDS_REVIEW', contentPreview: '니트 사이즈가 안 맞아 반품하고 싶어요', assignee: null, createdAt: '2026-11-26T05:02:00Z' },
    { id: 102, storeName: '루메나', model: 'FAN STAND 3Z', status: 'NEEDS_REVIEW', contentPreview: '출고됐다는데 송장 조회가 안 돼요', assignee: 'agent1', createdAt: '2026-11-26T04:57:00Z' },
    { id: 104, storeName: '루메나', model: 'FAN STAND 3Z', status: 'NEEDS_MANUAL', contentPreview: '지난번에 말씀드린 건 어떻게 됐나요?', assignee: null, createdAt: '2026-11-26T04:41:00Z' },
    { id: 105, storeName: '루메나', model: 'FAN STAND 3Z', status: 'NEEDS_MANUAL', contentPreview: '쿠폰이 적용이 안 됩니다', assignee: null, createdAt: '2026-11-26T04:30:00Z' },
    { id: 103, storeName: '루메나', model: 'FAN STAND 3Z', status: 'ANSWERED', contentPreview: '카드 할부가 적용됐는지 궁금해요', assignee: 'agent1', createdAt: '2026-11-26T04:12:00Z' },
  ],
}

export const stats: Stats = { receivedToday: 142, open: 18, answeredToday: 97, avgFirstResponseMinutes: 12 }

export const detail: InquiryDetail = {
  ...inquiries[0], status: 'NEEDS_REVIEW', answer: null, answeredAt: null, answeredBy: null,
  storeId: 1, repair: null, askItems: '날개 파손·반품 기한', customer: 'customer1', maskedCount: 1, aiModel: 'gpt-6-luna', aiLatencyMs: 1800,
  draft: "안녕하세요, 고객님. 택과 포장이 그대로라면 수령 후 7일 이내 반품이 가능합니다[1]. 단순 변심 반품은 왕복 배송비 6,000원이 환불 금액에서 차감됩니다[2]. 마이페이지 > 주문내역에서 '반품 신청'을 눌러 주세요.",
  citations: [
    { no: 1, code: 'P7', title: '상품별 정책', section: null, snippet: '단순 변심은 상품 수령 후 7일 이내에 요청할 수 있다',
      url: 'https://brand.naver.com/lumena/products/8472530106', screen: '반품/교환안내', checkedOn: '2026-12-01' },
    { no: 2, code: null, title: '전자상거래법', section: '제17조(청약철회등)', snippet: '재화등을 공급받은 날부터 7일 이내 청약철회 가능',
      url: 'https://www.law.go.kr', screen: '전자상거래법', checkedOn: '2026-11-27' },
  ],
}

export const docs: KnowledgeDoc[] = [
  { id: 1, title: '전자상거래법 청약철회', category: 'RETURN', sourceUrl: 'https://www.law.go.kr', chunkCount: 12, createdAt: '2026-11-20T00:00:00Z' },
  { id: 2, title: '소비자분쟁해결기준', category: null, sourceUrl: 'https://www.law.go.kr', chunkCount: 30, createdAt: '2026-11-20T00:00:00Z' },
  { id: 4, title: '다답몰 운영정책 (가상)', category: null, sourceUrl: null, chunkCount: 9, createdAt: '2026-11-26T00:00:00Z' },
]
