import { screen } from '@testing-library/react'
import { expect, it, vi } from 'vitest'
import { api } from '../api'
import { docs, stats } from '../fixtures'
import { renderAt } from '../test-utils'

it('출처가 http로 시작할 때만 링크로 보여 준다', async () => {
  vi.spyOn(api, 'me').mockResolvedValue({ username: 'admin1', role: 'ADMIN' })
  vi.spyOn(api, 'stats').mockResolvedValue(stats)
  vi.spyOn(api, 'knowledge').mockResolvedValue([...docs, { ...docs[2], id: 5, title: '내부 메모', sourceUrl: 'wiki/정책' }])
  renderAt('/admin/knowledge')

  const links = await screen.findAllByRole('link', { name: 'https://www.law.go.kr' })
  expect(links).toHaveLength(2)
  expect(links[0].getAttribute('href')).toBe('https://www.law.go.kr')
  expect(screen.getByText('wiki/정책').closest('a')).toBeNull()
})
