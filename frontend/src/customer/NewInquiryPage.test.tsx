import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { api, ApiError } from '../api'
import { inquiries } from '../fixtures'
import { renderAt } from '../test-utils'

beforeEach(() => {
  vi.spyOn(api, 'me').mockResolvedValue({ username: 'customer1', role: 'CUSTOMER' })
  vi.spyOn(api, 'myInquiries').mockReturnValue(new Promise(() => {}))
})

const submitBtn = () => screen.getByRole('button', { name: /문의 남기기|AI가 문의를 확인하고 있어요/ }) as HTMLButtonElement

describe('문의 작성', () => {
  it('내용이 비어 있으면 제출 버튼이 비활성이다', async () => {
    renderAt('/inquiries/new')
    await screen.findByLabelText('문의 내용')
    expect(submitBtn().disabled).toBe(true)
    await userEvent.type(screen.getByLabelText('문의 내용'), '   ')
    expect(submitBtn().disabled).toBe(true)
    await userEvent.type(screen.getByLabelText('문의 내용'), '배송이 안 와요')
    expect(submitBtn().disabled).toBe(false)
  })

  it('유형 칩은 누르면 선택되고 다시 누르면 해제된다', async () => {
    renderAt('/inquiries/new')
    const chip = await screen.findByRole('button', { name: '배송' })
    expect(chip.getAttribute('aria-pressed')).toBe('false')
    await userEvent.click(chip)
    expect(chip.getAttribute('aria-pressed')).toBe('true')
    await userEvent.click(chip)
    expect(chip.getAttribute('aria-pressed')).toBe('false')
  })

  it('제출 중에는 AI 확인 문구를 보여 주고, 성공하면 /inquiries로 이동한다', async () => {
    let resolve!: (v: typeof inquiries[0]) => void
    const create = vi.spyOn(api, 'createInquiry').mockReturnValue(new Promise(r => { resolve = r }))
    const { where } = renderAt('/inquiries/new')
    await userEvent.click(await screen.findByRole('button', { name: '환불·반품' }))
    await userEvent.type(screen.getByLabelText(/주문번호/), ' 20261126-000123 ')
    await userEvent.type(screen.getByLabelText('문의 내용'), ' 반품하고 싶어요 ')
    await userEvent.click(submitBtn())

    expect(submitBtn().textContent).toContain('AI가 문의를 확인하고 있어요')
    expect(create).toHaveBeenCalledWith({ category: 'RETURN', orderNo: '20261126-000123', content: '반품하고 싶어요' })
    resolve(inquiries[0])
    await waitFor(() => expect(where()).toBe('/inquiries'))
  })

  it('서버 에러는 폼 안에 인라인으로 보여 준다', async () => {
    vi.spyOn(api, 'createInquiry').mockRejectedValue(new ApiError(400, '내용은 2000자 이하로 써 주세요'))
    const { where } = renderAt('/inquiries/new')
    await userEvent.type(await screen.findByLabelText('문의 내용'), '문의')
    await userEvent.click(submitBtn())
    expect((await screen.findByRole('alert')).textContent).toBe('내용은 2000자 이하로 써 주세요')
    expect(where()).toBe('/inquiries/new')
  })
})
