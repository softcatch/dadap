import { expect, test } from '@playwright/test'
import { confirmPopup, loginAs } from './login'

// 업로드 시 임베딩 API를 1회 호출한다.
test('근거 문서: admin1이 .md 업로드 → 목록 확인 → 삭제', async ({ browser }) => {
  const title = `E2E 테스트 문서 ${Date.now()}`
  const page = await loginAs(browser, 'admin1')
  await page.getByRole('link', { name: '근거 문서' }).click()
  await expect(page.getByRole('heading', { name: '근거 문서' })).toBeVisible()

  await page.getByRole('button', { name: '+ 문서 올리기' }).click()
  const modal = page.getByRole('dialog', { name: '문서 올리기' })
  await modal.locator('input[type=file]').setInputFiles({
    name: 'e2e.md',
    mimeType: 'text/markdown',
    buffer: Buffer.from(`# ${title}\n\n## 제1조 (목적)\nE2E 테스트용 문서입니다. 실행 후 삭제됩니다.\n`),
  })
  await modal.getByLabel('제목').fill(title)
  await modal.getByRole('button', { name: /올\s*리\s*기/ }).click()
  await expect(modal).toBeHidden({ timeout: 60_000 })

  const row = page.getByRole('row').filter({ hasText: title })
  await expect(row).toHaveCount(1)
  const chunks = Number(await row.getByRole('cell').nth(2).innerText())
  expect(chunks).toBeGreaterThanOrEqual(1)

  await row.getByRole('button', { name: /삭\s*제/ }).click()
  await confirmPopup(page)
  await expect(row).toHaveCount(0)
  await page.reload()
  await expect(page.getByRole('heading', { name: '근거 문서' })).toBeVisible()
  await expect(page.getByRole('row').filter({ hasText: title })).toHaveCount(0)
})
