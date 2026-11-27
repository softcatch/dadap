import type { Inquiry } from '../api'

// 미완료 문의가 하나라도 있으면 30초마다 다시 받고, 모두 답변 완료면 폴링을 멈춘다(overview §5 F2).
export const pollInterval = (list?: Inquiry[]) => (list?.some(q => q.status !== 'ANSWERED') ? 30000 : false)
