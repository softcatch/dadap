import { afterEach, describe, expect, it, vi } from 'vitest'
import { api, ApiError } from './api'

const res = (status: number, body?: unknown, statusText = '') =>
  new Response(body === undefined ? null : JSON.stringify(body), { status, statusText })
const mockFetch = (r: Response) => {
  const f = vi.fn().mockResolvedValue(r)
  vi.stubGlobal('fetch', f)
  return f
}

afterEach(() => { vi.unstubAllGlobals() })

describe('api', () => {
  it('4xx 응답이면 상태 코드와 서버 message를 담은 ApiError를 던진다', async () => {
    mockFetch(res(400, { message: '내용을 입력하세요' }))
    const e = await api.myInquiries().catch(x => x)
    expect(e).toBeInstanceOf(ApiError)
    expect(e.status).toBe(400)
    expect(e.message).toBe('내용을 입력하세요')
  })

  it('본문에 message가 없으면 statusText를 메시지로 쓴다', async () => {
    mockFetch(res(403, undefined, 'Forbidden'))
    await expect(api.me()).rejects.toMatchObject({ status: 403, message: 'Forbidden' })
  })

  it('204 응답이면 undefined를 돌려준다', async () => {
    mockFetch(res(204))
    await expect(api.rate(1, true)).resolves.toBeUndefined()
  })

  it('adminInquiries는 빈 값을 쿼리스트링에서 뺀다', async () => {
    const f = mockFetch(res(200, { content: [], totalElements: 0, page: 0, size: 20 }))
    await api.adminInquiries({ status: 'NEEDS_REVIEW', category: undefined, q: '', page: 0 })
    expect(f.mock.calls[0][0]).toBe('/api/admin/inquiries?status=NEEDS_REVIEW&page=0')
  })

  it('login은 form-urlencoded 본문으로 보낸다', async () => {
    const f = mockFetch(res(200, { username: 'customer1', role: 'CUSTOMER' }))
    await api.login('customer1', 'pass1234')
    const [url, init] = f.mock.calls[0]
    expect(url).toBe('/api/login')
    expect(init.method).toBe('POST')
    expect(init.body).toBeInstanceOf(URLSearchParams)
    expect(String(init.body)).toBe('username=customer1&password=pass1234')
  })
})
