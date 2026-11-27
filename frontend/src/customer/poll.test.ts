import { expect, it } from 'vitest'
import { inquiries } from '../fixtures'
import { pollInterval } from './poll'

it('미완료 문의가 있으면 30초마다 폴링한다', () => {
  expect(pollInterval(inquiries)).toBe(30000)
})

it('모두 답변 완료면 폴링하지 않는다', () => {
  expect(pollInterval(inquiries.filter(q => q.status === 'ANSWERED'))).toBe(false)
  expect(pollInterval([])).toBe(false)
})

it('아직 데이터가 없으면 폴링하지 않는다', () => {
  expect(pollInterval(undefined)).toBe(false)
})
