import { expect, type Browser, type Page } from '@playwright/test'

export const PASSWORD = 'pass1234'

// 역할마다 쿠키가 섞이지 않도록 새 컨텍스트에서 로그인한다.
export async function loginAs(browser: Browser, username: string): Promise<Page> {
  const page = await (await browser.newContext()).newPage()
  await page.goto('/login')
  await page.getByLabel('아이디').fill(username)
  await page.getByLabel('비밀번호').fill(PASSWORD)
  await page.getByRole('button', { name: '로그인' }).click()
  await expect(page).not.toHaveURL(/\/login/)
  return page
}

// antd Popconfirm의 확인 버튼(ko_KR 로케일).
export const confirmPopup = (page: Page) =>
  page.locator('.ant-popconfirm:visible').getByRole('button', { name: /확\s*인|OK/ }).click()
