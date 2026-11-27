import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { api, ApiError, type Role } from '../api'
import { renderAt } from '../test-utils'

async function login(role: Role | Error) {
  const spy = vi.spyOn(api, 'login')
  if (role instanceof Error) spy.mockRejectedValue(role)
  else spy.mockResolvedValue({ username: 'u', role })
  vi.spyOn(api, 'me').mockReturnValue(new Promise(() => {})) // 이동한 화면은 로딩 상태로 둔다
  const app = renderAt('/login')
  await userEvent.type(screen.getByLabelText('아이디'), 'u')
  await userEvent.type(screen.getByLabelText('비밀번호'), 'pass1234')
  await userEvent.click(screen.getByRole('button', { name: '로그인' }))
  expect(spy).toHaveBeenCalledWith('u', 'pass1234')
  return app
}

describe('로그인', () => {
  it.each([
    ['CUSTOMER', '/inquiries/new'],
    ['AGENT', '/admin/inbox'],
    ['ADMIN', '/admin/inbox'],
  ] as const)('%s로 로그인하면 %s로 이동한다', async (role, path) => {
    const { where } = await login(role)
    await waitFor(() => expect(where()).toBe(path))
  })

  it('401이면 아이디·비밀번호 안내를 인라인으로 보여 준다', async () => {
    const { where } = await login(new ApiError(401, 'Unauthorized'))
    expect((await screen.findByRole('alert')).textContent).toBe('아이디 또는 비밀번호가 맞지 않아요.')
    expect(where()).toBe('/login')
  })

  it('그 밖의 실패는 서버 메시지를 보여 준다', async () => {
    await login(new ApiError(500, '잠시 후 다시 시도해 주세요'))
    expect((await screen.findByRole('alert')).textContent).toBe('잠시 후 다시 시도해 주세요')
  })
})
