import { expect, test } from '@playwright/test'
import { loginAs } from './login'

test.describe('역할별 접근', () => {
  test('비로그인으로 /inquiries → /login', async ({ page }) => {
    await page.goto('/inquiries')
    await expect(page).toHaveURL(/\/login$/)
  })

  test('customer1이 /admin/inbox → /inquiries', async ({ browser }) => {
    const page = await loginAs(browser, 'customer1')
    await page.goto('/admin/inbox')
    await expect(page).toHaveURL(/\/inquiries$/)
  })

  test('agent1 사이드바에는 지식창고가 없다', async ({ browser }) => {
    const page = await loginAs(browser, 'agent1')
    await expect(page).toHaveURL(/\/admin\/inbox/)
    await expect(page.getByRole('link', { name: /문의함/ })).toBeVisible()
    await expect(page.getByRole('link', { name: '지식창고' })).toHaveCount(0)
  })

  test('tech1은 수리 화면만 쓴다', async ({ browser }) => {
    const page = await loginAs(browser, 'tech1')
    await page.goto('/admin/inbox')
    await expect(page).toHaveURL(/\/admin\/repairs$/)
    await expect(page.getByRole('link', { name: /문의함/ })).toHaveCount(0)
  })

  test('admin1 사이드바에는 지식창고가 있다', async ({ browser }) => {
    const page = await loginAs(browser, 'admin1')
    await expect(page.getByRole('link', { name: '지식창고' })).toBeVisible()
  })
})

test('로그인 실패: 틀린 비밀번호 → 에러 문구, 페이지 유지', async ({ page }) => {
  await page.goto('/login')
  await page.getByLabel('아이디').fill('customer1')
  await page.getByLabel('비밀번호').fill('wrong-password')
  await page.getByRole('button', { name: '로그인' }).click()
  await expect(page.getByRole('alert')).toHaveText('아이디 또는 비밀번호가 맞지 않아요.')
  await expect(page).toHaveURL(/\/login$/)
})
