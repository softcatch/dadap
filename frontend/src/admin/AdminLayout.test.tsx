import { screen, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { api, type Role } from '../api'
import { rowsPage, stats } from '../fixtures'
import { renderAt } from '../test-utils'

const as = (role: Role) => vi.spyOn(api, 'me').mockResolvedValue({ username: 'u', role })

beforeEach(() => {
  vi.spyOn(api, 'stats').mockResolvedValue(stats)
  vi.spyOn(api, 'adminInquiries').mockResolvedValue(rowsPage)
})

describe('관리 화면 가드·사이드바', () => {
  it('CUSTOMER면 /inquiries/new로 보낸다', async () => {
    as('CUSTOMER')
    vi.spyOn(api, 'myInquiries').mockReturnValue(new Promise(() => {}))
    const { where } = renderAt('/admin/inbox')
    await waitFor(() => expect(where()).toBe('/inquiries/new'))
  })

  it('ADMIN에게는 지식창고 메뉴가 보인다', async () => {
    as('ADMIN')
    renderAt('/admin/inbox')
    expect(await screen.findByRole('link', { name: '지식창고' })).toBeTruthy()
  })

  it('AGENT에게는 지식창고 메뉴가 보이지 않는다', async () => {
    as('AGENT')
    renderAt('/admin/inbox')
    await screen.findByText('문의함', { selector: 'h1' })
    expect(screen.queryByRole('link', { name: '지식창고' })).toBeNull()
  })
})
