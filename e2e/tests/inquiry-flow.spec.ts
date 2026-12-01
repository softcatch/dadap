import { expect, test } from '@playwright/test'
import { confirmPopup, loginAs } from './login'

// 실행마다 고유한 값으로 문의를 만들고, 그 값으로만 찾는다(기존 데이터·순서에 의존하지 않음).
const tag = `run${Date.now().toString(36)}`
const PHONE = '010-2345-6789'
const LANDLINE = '02-345-6789'
const EMAIL = 'e2e.tester@example.com'
const content = `${tag} 선풍기 날개가 부러졌어요. 수리는 어떻게 하나요? 연락은 ${PHONE}, ${LANDLINE} 이나 ${EMAIL} 로 주세요.`
const edit = ` 추가 안내 ${tag}.`
const PART = 'FAN STAND 3Z 날개 (가상)'

test.setTimeout(120_000)

// 시연 흐름 전체: 상품 문의 → 초안·근거 → 확정 → 수리 접수 → 입고·교체 완료
test('문의 1건이 접수부터 부품 교체까지 끝난다', async ({ browser }) => {
  // 1) 고객: 상품에서 문의 (스토어·모델 자동 입력)
  const customer = await loginAs(browser, 'customer1')
  await customer.getByRole('link', { name: '새 문의', exact: true }).click()
  await customer.getByLabel('스토어').selectOption('루메나')
  await customer.getByRole('link', { name: 'FAN STAND 3Z 문의하기' }).click()
  await expect(customer.getByText('FAN STAND 3Z', { exact: true })).toBeVisible()
  await customer.getByLabel('문의 내용').fill(content)
  await customer.getByRole('button', { name: '문의 남기기' }).click()
  await expect(customer).toHaveURL(/\/inquiries$/, { timeout: 60_000 })
  const mine = customer.locator('article').filter({ hasText: tag })
  await expect(mine).toContainText('확인 중')
  await expect(mine).toContainText('루메나 · FAN STAND 3Z')
  for (const pii of [PHONE, LANDLINE, EMAIL]) await expect(customer.locator('body')).not.toContainText(pii)

  // 2) 상담원: 근거·출처·확인일을 보고 고쳐서 확정 (LLM 문장은 매번 달라 내용은 보지 않는다)
  const agent = await loginAs(browser, 'agent1')
  await agent.goto(`/admin/inbox?status=ALL&q=${tag}`)
  await agent.getByRole('row').filter({ hasText: tag }).click()
  await expect(agent.getByText('루메나 · FAN STAND 3Z')).toBeVisible()
  await expect(agent.getByText('개인정보 3건 마스킹됨')).toBeVisible()
  await expect(agent.locator('body')).not.toContainText(PHONE)
  await expect(agent.getByRole('heading', { name: '근거 문서' })).toBeVisible()
  await expect(agent.getByText(/확인일 \d{4}-\d{2}-\d{2}/).first()).toBeVisible()
  const draft = agent.getByRole('textbox')
  await draft.fill((await draft.inputValue()) + edit)
  await agent.getByRole('button', { name: /발\s*송/ }).click()
  await confirmPopup(agent)
  await expect(agent.getByText('답변을 발송했습니다')).toBeVisible({ timeout: 30_000 })

  // 3) 고객: 확정된 답변만, 인용 번호 없이
  await customer.reload()
  await expect(mine).toContainText('답변 완료')
  const details = mine.locator('details')
  if ((await details.getAttribute('open')) === null) await details.locator('summary').click()
  await expect(details).toContainText(edit.trim())
  expect(await details.innerText()).not.toMatch(/\[\d+\]/)

  // 4) 상담원: 그 스토어의 부품으로 수리 접수
  await agent.getByRole('row').filter({ hasText: tag }).click()
  await agent.getByRole('combobox', { name: '교체할 부품' }).click()
  await agent.getByText(new RegExp(`^${PART.replace(/[()]/g, '\\$&')} · 재고`)).click()
  await agent.getByRole('button', { name: '수리 접수' }).click()
  await expect(agent.getByText('수리로 접수했습니다')).toBeVisible()
  const inquiryId = agent.url().match(/\/(\d+)$/)![1]

  // 5) 담당자: 1개 입고 후 교체 완료 → 재고는 처음과 같다
  const tech = await loginAs(browser, 'tech1')
  await expect(tech).toHaveURL(/\/admin\/repairs$/)
  const stock = tech.getByRole('row').filter({ hasText: PART }).filter({ has: tech.getByRole('spinbutton') })
  const qty = async () => Number((await stock.getByRole('cell').nth(2).innerText()).replace('없음', '0'))
  await expect(stock).toHaveCount(1)
  const before = await qty()
  await tech.getByLabel(`${PART} 입고 수량`).fill('1')
  await stock.getByRole('button', { name: /입\s*고/ }).click()
  await expect.poll(qty).toBe(before + 1)
  const repair = tech.getByRole('row').filter({ hasText: new RegExp(`#${inquiryId}(?!\\d)`) })
  await repair.getByRole('button', { name: '교체 완료' }).click()
  await confirmPopup(tech)
  await expect(repair).toContainText('완료')
  await expect(repair).toContainText('tech1')
  await expect.poll(qty).toBe(before)
})

test('다른 고객에게는 보이지 않는다', async ({ browser }) => {
  const other = await loginAs(browser, 'customer2')
  await expect(other.getByRole('heading', { name: '내 문의 내역' })).toBeVisible()
  await expect(other.locator('body')).not.toContainText(tag)
})
