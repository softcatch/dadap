import { waitFor } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import { api, ApiError } from '../api'
import { renderAt } from '../test-utils'

describe('고객 화면 가드', () => {
  it('401이면 /login으로 보낸다', async () => {
    vi.spyOn(api, 'me').mockRejectedValue(new ApiError(401, 'Unauthorized'))
    const { where } = renderAt('/inquiries/new')
    await waitFor(() => expect(where()).toBe('/login'))
  })

  it('CUSTOMER가 아니면 /admin/inbox로 보낸다', async () => {
    const me = vi.spyOn(api, 'me').mockResolvedValue({ username: 'agent1', role: 'AGENT' })
    vi.spyOn(api, 'stats').mockReturnValue(new Promise(() => {}))
    vi.spyOn(api, 'adminInquiries').mockReturnValue(new Promise(() => {}))
    const { where } = renderAt('/inquiries')
    await waitFor(() => expect(where()).toBe('/admin/inbox'))
    expect(me).toHaveBeenCalled()
  })
})
