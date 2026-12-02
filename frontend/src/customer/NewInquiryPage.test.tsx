import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { api, ApiError } from '../api'
import { inquiries, products } from '../fixtures'
import { renderAt } from '../test-utils'

beforeEach(() => {
  vi.spyOn(api, 'me').mockResolvedValue({ username: 'customer1', role: 'CUSTOMER' })
  vi.spyOn(api, 'products').mockResolvedValue(products)
  vi.spyOn(api, 'myInquiries').mockReturnValue(new Promise(() => {}))
})

const submitBtn = () => screen.getByRole('button', { name: /문의 남기기|AI가 문의를 확인하고 있어요/ }) as HTMLButtonElement

describe('문의 작성', () => {
  it('내용이 비어 있으면 제출 버튼이 비활성이다', async () => {
    renderAt('/inquiries/new?productId=1')
    await screen.findByLabelText('문의 내용')
    expect(submitBtn().disabled).toBe(true)
    await userEvent.type(screen.getByLabelText('문의 내용'), '   ')
    expect(submitBtn().disabled).toBe(true)
    await userEvent.type(screen.getByLabelText('문의 내용'), '배송이 안 와요')
    expect(submitBtn().disabled).toBe(false)
  })

  it('상품의 스토어와 모델을 보여 준다', async () => {
    renderAt('/inquiries/new?productId=1')
    expect(await screen.findByText('FAN STAND 3Z')).toBeTruthy()
    expect(screen.getByText('루메나')).toBeTruthy()
    const link = screen.getByRole('link', { name: 'FAN STAND 3Z' }) as HTMLAnchorElement
    expect(link.href).toBe('https://brand.naver.com/lumena/products/8472530106')
    expect(link.target).toBe('_blank')
    expect(screen.queryByText(/자동으로 가려/)).toBeNull()
  })

  it('상품이 없으면 상품 목록으로 보내고, 목록에서 고르면 문의로 간다', async () => {
    const { where } = renderAt('/inquiries/new')
    await waitFor(() => expect(where()).toBe('/products'))
    await userEvent.selectOptions(await screen.findByLabelText('스토어'), '쿠쿠전자')
    await userEvent.click(screen.getByRole('link', { name: 'CRP-JHP0610FG 문의하기' }))
    expect(await screen.findByLabelText('문의 내용')).toBeTruthy()
  })

  it('제출 중에는 AI 확인 문구를 보여 주고, 성공하면 /inquiries로 이동한다', async () => {
    let resolve!: (v: typeof inquiries[0]) => void
    const create = vi.spyOn(api, 'createInquiry').mockReturnValue(new Promise(r => { resolve = r }))
    const { where } = renderAt('/inquiries/new?productId=1')
    await userEvent.type(await screen.findByLabelText('문의 내용'), ' 반품하고 싶어요 ')
    await userEvent.click(submitBtn())

    expect(submitBtn().textContent).toContain('AI가 문의를 확인하고 있어요')
    expect(create).toHaveBeenCalledWith({ productId: 1, content: '반품하고 싶어요' })
    resolve(inquiries[0])
    await waitFor(() => expect(where()).toBe('/inquiries'))
  })

  it('서버 에러는 폼 안에 인라인으로 보여 준다', async () => {
    vi.spyOn(api, 'createInquiry').mockRejectedValue(new ApiError(400, '내용은 2000자 이하로 써 주세요'))
    const { where } = renderAt('/inquiries/new?productId=1')
    await userEvent.type(await screen.findByLabelText('문의 내용'), '문의')
    await userEvent.click(submitBtn())
    expect((await screen.findByRole('alert')).textContent).toBe('내용은 2000자 이하로 써 주세요')
    expect(where()).toBe('/inquiries/new')
  })
})
