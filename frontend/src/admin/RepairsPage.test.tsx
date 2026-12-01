import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { api, ApiError } from '../api'
import { parts, repairs } from '../fixtures'
import { renderAt } from '../test-utils'

beforeEach(() => {
  vi.spyOn(api, 'me').mockResolvedValue({ username: 'tech1', role: 'TECH' })
  vi.spyOn(api, 'repairs').mockResolvedValue(repairs)
  vi.spyOn(api, 'parts').mockResolvedValue(parts)
})

describe('수리 · 재고', () => {
  it('수리 담당자는 문의함 대신 수리 화면으로 들어간다', async () => {
    const stats = vi.spyOn(api, 'stats')
    const { where } = renderAt('/admin/inbox')
    await waitFor(() => expect(where()).toBe('/admin/repairs'))
    expect(screen.queryByRole('link', { name: /문의함/ })).toBeNull()
    expect(stats).not.toHaveBeenCalled()
  })

  it('확인을 눌러야 교체 완료를 호출한다', async () => {
    const complete = vi.spyOn(api, 'completeRepair').mockResolvedValue({ ...repairs[0], status: 'COMPLETED' })
    renderAt('/admin/repairs')
    await userEvent.click((await screen.findAllByRole('button', { name: '교체 완료' }))[0])
    expect(complete).not.toHaveBeenCalled()
    await userEvent.click(await screen.findByRole('button', { name: '확인' }))
    await waitFor(() => expect(complete.mock.calls[0][0]).toBe(1))
  })

  it('재고가 없으면 서버 안내를 보여 주고 목록을 다시 읽는다', async () => {
    vi.spyOn(api, 'completeRepair').mockRejectedValue(new ApiError(409, '재고가 없어 완료를 보류했습니다'))
    renderAt('/admin/repairs')
    await userEvent.click((await screen.findAllByRole('button', { name: '교체 완료' }))[1])
    await userEvent.click(await screen.findByRole('button', { name: '확인' }))
    expect(await screen.findByText('재고가 없어 완료를 보류했습니다')).toBeTruthy()
    await waitFor(() => expect(api.repairs).toHaveBeenCalledTimes(2))
  })
})
