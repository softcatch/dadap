import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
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

  it('👍를 누르면 rate를 호출하고 감사 문구로 바뀐다', async () => {
    const rate = vi.spyOn(api, 'rate').mockResolvedValue(undefined)
    renderAt('/inquiries')
    expect(await screen.findAllByText('평가해 주셔서 감사합니다')).toHaveLength(1) // 103은 이미 평가함
    await userEvent.click(screen.getByRole('button', { name: '👍 네' }))
    expect(rate).toHaveBeenCalledWith(101, true)
    await waitFor(() => expect(screen.getAllByText('평가해 주셔서 감사합니다')).toHaveLength(2))
    expect(screen.queryByRole('button', { name: '👍 네' })).toBeNull()
  })
})
