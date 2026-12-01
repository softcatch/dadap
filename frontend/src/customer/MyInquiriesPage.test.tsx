import { screen } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { api } from '../api'
import { inquiries } from '../fixtures'
import { renderAt } from '../test-utils'

beforeEach(() => {
  vi.spyOn(api, 'me').mockResolvedValue({ username: 'customer1', role: 'CUSTOMER' })
  vi.spyOn(api, 'myInquiries').mockResolvedValue(structuredClone(inquiries))
})

describe('내 문의 내역', () => {
  it('상태를 고객용 라벨(확인 중/답변 완료)로 보여 준다', async () => {
    renderAt('/inquiries')
    await screen.findByText('내 문의 내역', { selector: 'h1' })
    expect(screen.getAllByText('답변 완료')).toHaveLength(2)
    expect(screen.getAllByText('확인 중')).toHaveLength(1)
  })

  it('확정 전 문의는 답변 칸 없이 보여 준다', async () => {
    vi.spyOn(api, 'myInquiries').mockResolvedValue([{ id: 1, storeName: '루메나', model: 'FAN STAND 3Z', orderNo: null, content: '날개가 부러졌어요', status: 'NEEDS_REVIEW', createdAt: '2026-12-01T00:00:00Z' }])
    renderAt('/inquiries')
    await screen.findByText('날개가 부러졌어요')
    expect(screen.queryByText('답변 보기')).toBeNull()
  })
})
