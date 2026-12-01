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
})
