import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { api } from '../api'
import { inquiries, orders } from '../fixtures'
import { renderAt } from '../test-utils'

beforeEach(() => {
  vi.spyOn(api, 'me').mockResolvedValue({ username: 'customer1', role: 'CUSTOMER' })
  vi.spyOn(api, 'orders').mockResolvedValue(orders)
  vi.spyOn(api, 'myInquiries').mockReturnValue(new Promise(() => {}))
})

describe('주문 문의 (구매 후)', () => {
  it('내 주문을 수령 경과일·배송 중과 함께 보여 준다', async () => {
    renderAt('/orders')
    expect(await screen.findByText(/2026-11-22 수령 · 10일 지남/)).toBeTruthy()
    expect(screen.getByText(/배송 중/)).toBeTruthy()
  })

  it('주문에서 문의하면 orderId만 보내고, 화면에 주문번호와 경과일이 보인다', async () => {
    const create = vi.spyOn(api, 'createInquiry').mockResolvedValue(inquiries[0])
    const { where } = renderAt('/orders')
    await userEvent.click(await screen.findByRole('link', { name: 'FAN STAND 3Z 주문 문의하기' }))
    expect(await screen.findByText(/주문 20261120-101 · 2026-11-22 수령 · 10일 지남/)).toBeTruthy()
    await userEvent.type(screen.getByLabelText('문의 내용'), '단순 변심 반품 되나요?')
    await userEvent.click(screen.getByRole('button', { name: '문의 남기기' }))
    await waitFor(() => expect(create).toHaveBeenCalledWith({ orderId: 11, content: '단순 변심 반품 되나요?' }))
    await waitFor(() => expect(where()).toBe('/inquiries'))
  })

  it('남의 주문 번호로 들어오면 주문 목록으로 돌려보낸다', async () => {
    const { where } = renderAt('/inquiries/new?orderId=999')
    await waitFor(() => expect(where()).toBe('/orders'))
  })
})
