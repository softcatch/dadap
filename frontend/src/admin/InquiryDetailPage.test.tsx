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
    expect(await screen.findByText('AI 초안을 만들지 못했습니다. 직접 작성하거나 다시 생성하세요.')).toBeTruthy()
  })

  it('근거마다 출처 화면 링크와 확인일을 보여 준다', async () => {
    open({})
    const link = await screen.findByRole('link', { name: '반품/교환안내' })
    expect(link.getAttribute('href')).toBe('https://brand.naver.com/lumena/products/8472530106')
    expect(screen.getByText('· 확인일 2026-12-01')).toBeTruthy()
  })

  it('잘린 근거는 그 자리에서 펼쳐 청크 전체를 보고 다시 접는다', async () => {
    const text = '단순 변심은 수령 후 14일 이내. ' + '가'.repeat(200) + ' 포장을 개봉했거나 사용한 경우는 제외한다.'
    open({ citations: [{ ...detail.citations[0], snippet: text.slice(0, 200) + '…', text }] })
    const more = await screen.findByRole('button', { name: '펼치기' })
    expect(screen.queryByText(/사용한 경우는 제외한다/)).toBeNull()
    await userEvent.click(more)
    expect(screen.getByText(/사용한 경우는 제외한다/)).toBeTruthy()
    await userEvent.click(screen.getByRole('button', { name: '접기' }))
    expect(screen.queryByText(/사용한 경우는 제외한다/)).toBeNull()
  })

  it('짧은 근거와 옛 근거에는 펼치기가 없다', async () => {
    open({})
    await screen.findByRole('link', { name: '반품/교환안내' })
    expect(screen.queryByRole('button', { name: '펼치기' })).toBeNull()
  })

  it('출처가 없는 옛 근거도 화면이 깨지지 않는다', async () => {
    open({ citations: [{ no: 1, code: null, title: '옛 문서', section: '옛 절', snippet: '내용', url: null, screen: null, checkedOn: null }] })
    expect(await screen.findByText(/옛 문서/)).toBeTruthy()
    expect(screen.queryByText(/확인일/)).toBeNull()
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

  it('구매 후 문의는 주문번호와 수령 후 경과일을, 구매 전 문의는 그렇다고 보여 준다', async () => {
    open({ orderNo: '20261120-101', orderedOn: '2026-11-20', deliveredOn: '2026-11-22', daysSinceDelivery: 10 })
    expect(await screen.findByText('수령 후 10일')).toBeTruthy()
    expect(screen.getByText(/구매 후 · 주문 20261120-101/)).toBeTruthy()
  })

  it('답변 완료 문의는 보낸 답변만 읽기 전용으로 보여 준다', async () => {
    open({ status: 'ANSWERED', answer: '보낸 답변 본문입니다', answeredAt: '2026-11-26T05:20:00Z', answeredBy: 'agent1' })
    expect(await screen.findByText('보낸 답변 본문입니다')).toBeTruthy()
    expect(screen.queryByText('답변 초안')).toBeNull()
    expect(screen.queryByRole('button', { name: '발송' })).toBeNull()
  })

})
