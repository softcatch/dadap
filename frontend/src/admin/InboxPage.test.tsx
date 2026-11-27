import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { api } from '../api'
import { rowsPage, stats } from '../fixtures'
import { renderAt } from '../test-utils'

beforeEach(() => {
  vi.spyOn(api, 'me').mockResolvedValue({ username: 'agent1', role: 'AGENT' })
  vi.spyOn(api, 'stats').mockResolvedValue(stats)
  vi.spyOn(api, 'adminInquiries').mockResolvedValue(rowsPage)
})

describe('문의함', () => {
  it('신뢰도 0.6 미만만 빨간색으로 표시한다', async () => {
    renderAt('/admin/inbox')
    const low = (await screen.findByText('0.42')).closest('span')!
    const high = screen.getByText('0.94').closest('span')!
    expect(low.style.color).toBe('var(--red)')
    expect(high.style.color).toBe('')
  })

  it('행을 누르면 상세 화면으로 이동한다', async () => {
    vi.spyOn(api, 'adminInquiry').mockReturnValue(new Promise(() => {}))
    const { where } = renderAt('/admin/inbox')
    await userEvent.click(await screen.findByText('출고됐다는데 송장 조회가 안 돼요'))
    await waitFor(() => expect(where()).toBe('/admin/inquiries/102'))
  })
})
