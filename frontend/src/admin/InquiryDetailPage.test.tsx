import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { api, type InquiryDetail } from '../api'
import { detail, rowsPage, stats } from '../fixtures'
import { renderAt } from '../test-utils'

const open = (d: Partial<InquiryDetail>) => {
  vi.spyOn(api, 'adminInquiry').mockResolvedValue({ ...detail, ...d })
  renderAt('/admin/inquiries/101')
}

beforeEach(() => {
  vi.spyOn(api, 'me').mockResolvedValue({ username: 'agent1', role: 'AGENT' })
  vi.spyOn(api, 'stats').mockResolvedValue(stats)
})

describe('문의 상세', () => {
  it('초안이 없으면 안내 문구를 보여 준다', async () => {
    open({ draft: null, citations: [] })
    expect(await screen.findByText('AI 초안이 없습니다. 직접 작성하거나 다시 생성하세요.')).toBeTruthy()
  })

  it('발송하면 인용 번호 [1]·[12]를 뺀 본문으로 answer를 호출한다', async () => {
    const answer = vi.spyOn(api, 'answer').mockResolvedValue({ ...detail, status: 'ANSWERED' })
    open({ draft: '7일 이내 가능합니다[1]. 배송비는 6,000원입니다[12].' })
    await userEvent.click(await screen.findByRole('button', { name: '발송' }))
    await userEvent.click(await screen.findByRole('button', { name: '확인' }))
    await waitFor(() => expect(answer).toHaveBeenCalledWith(101, '7일 이내 가능합니다. 배송비는 6,000원입니다.'))
  })

  it('발송 성공하면 문의함으로 이동한다(필터 유지)', async () => {
    vi.spyOn(api, 'adminInquiries').mockResolvedValue(rowsPage)
    vi.spyOn(api, 'adminInquiry').mockResolvedValue({ ...detail, draft: '초안' })
    vi.spyOn(api, 'answer').mockResolvedValue({ ...detail, status: 'ANSWERED' })
    const { where } = renderAt('/admin/inbox?status=ALL&q=송장')
    await userEvent.click(await screen.findByText('출고됐다는데 송장 조회가 안 돼요'))
    await userEvent.click(await screen.findByRole('button', { name: '발송' }))
    await userEvent.click(await screen.findByRole('button', { name: '확인' }))
    expect(await screen.findByText('답변을 발송했습니다')).toBeTruthy()
    await waitFor(() => expect(where()).toBe('/admin/inbox'))
    expect(api.adminInquiries).toHaveBeenLastCalledWith(expect.objectContaining({ status: undefined, q: '송장' }))
  })

  it('상담원이 유형을 바꿨으면 Select에 확정 유형, 옆에 AI 판단을 보여 준다', async () => {
    open({ aiCategory: 'RETURN', finalCategory: 'DELIVERY' })
    expect(await screen.findByText('AI 판단: 환불·반품')).toBeTruthy()
    expect(screen.getByTitle('배송')).toBeTruthy()
  })

  it('답변 완료 문의는 보낸 답변만 읽기 전용으로 보여 준다', async () => {
    open({ status: 'ANSWERED', answer: '보낸 답변 본문입니다', answeredAt: '2026-11-26T05:20:00Z', answeredBy: 'agent1' })
    expect(await screen.findByText('보낸 답변 본문입니다')).toBeTruthy()
    expect(screen.queryByRole('textbox')).toBeNull()
    expect(screen.queryByRole('button', { name: '발송' })).toBeNull()
  })
})
