import { expect, test } from '@playwright/test'
import { confirmPopup, loginAs } from './login'

// 실행마다 고유한 값으로 문의를 만들고, 그 값으로만 찾는다(기존 데이터·순서에 의존하지 않음).
const now = Date.now()
const tag = `run${now.toString(36)}`
const orderNo = `20261127-${String(now).slice(-6)}`
const PHONE = '010-2345-6789'
const EMAIL = 'e2e.tester@example.com'
const content = `${tag} 어제 출고됐다고 문자 받았는데 송장 조회가 안 돼요. 언제 받을 수 있을까요? 연락은 ${PHONE} 이나 ${EMAIL} 로 주세요.`
const edit = ` 추가 안내 ${tag}.`

test.describe.serial('핵심 흐름: 고객 문의 → 상담원 발송 → 고객 확인', () => {
  test('고객 문의 → 상담원 검토·발송 → 고객 답변 확인·평가', async ({ browser }) => {
    // 1) 고객: 문의 작성 (AI 처리가 요청 안에서 동기로 돈다)
    const customer = await loginAs(browser, 'customer1')
    await expect(customer).toHaveURL(/\/inquiries$/)
    await customer.getByRole('link', { name: '새 문의', exact: true }).click()
    await customer.getByRole('button', { name: '배송', exact: true }).click()
    await customer.getByLabel(/주문번호/).fill(orderNo)
    await customer.getByLabel('문의 내용').fill(content)
    await customer.getByRole('button', { name: '문의 남기기' }).click()
    await expect(customer).toHaveURL(/\/inquiries$/, { timeout: 60_000 })

    const mine = customer.locator('article').filter({ hasText: tag })
    await expect(mine).toHaveCount(1)
    await expect(mine).toContainText('확인 중')
    await expect(customer.locator('body')).not.toContainText(PHONE)

    // 2) 상담원: 문의함에서 고유 값으로 검색 → 상세
    const agent = await loginAs(browser, 'agent1')
    await agent.goto('/admin/inbox?status=ALL')
    await agent.getByPlaceholder('주문번호·내용 검색').fill(tag)
    await agent.getByPlaceholder('주문번호·내용 검색').press('Enter')
    await expect(agent).toHaveURL(new RegExp(`q=${tag}`))
    const row = agent.getByRole('row').filter({ hasText: tag })
    await expect(row).toHaveCount(1)
    await expect(row).toContainText(/배송|환불·반품|결제|상품|회원|기타/) // 유형 배지
    await row.click()
    await expect(agent).toHaveURL(/\/admin\/inquiries\/\d+$/)

    // 3) 상세: 마스킹·분류·근거·초안 구조 검증 (LLM 문장은 매번 달라 내용은 보지 않는다)
    await expect(agent.getByText(`주문 ${orderNo}`)).toBeVisible()
    await expect(agent.locator('code', { hasText: '[전화번호]' })).toBeVisible()
    await expect(agent.locator('code', { hasText: '[이메일]' })).toBeVisible()
    await expect(agent.getByText(/개인정보 \d+건 마스킹됨/)).toBeVisible()
    await expect(agent.locator('body')).not.toContainText(PHONE)
    await expect(agent.locator('body')).not.toContainText(EMAIL)
    await expect(agent.getByText(/^모델 (?!—)/)).toBeVisible() // AI가 실제로 돌았음
    await expect(agent.getByRole('heading', { name: '근거 문서' })).toBeVisible()
    expect(await agent.locator('.adm-src').count()).toBeGreaterThanOrEqual(1)
    const draft = agent.getByRole('textbox') // antd autoSize가 숨은 textarea를 하나 더 만든다
    const original = await draft.inputValue()
    expect(original.trim().length).toBeGreaterThan(0)

    // 4) 초안을 조금 고쳐 발송
    await draft.fill(original + edit)
    await agent.getByRole('button', { name: /발\s*송/ }).click()
    await confirmPopup(agent)
    // 발송 성공 → 들어올 때의 필터(status=ALL&q=tag) 그대로 문의함으로 돌아온다
    await expect(agent.getByText('답변을 발송했습니다')).toBeVisible({ timeout: 30_000 })
    await expect(agent).toHaveURL(new RegExp(`/admin/inbox\\?status=ALL&q=${tag}$`))
    await expect(agent.getByRole('row').filter({ hasText: tag })).toContainText('답변 완료')

    // 5) 고객: 답변 완료 + 수정 문구 + 인용 번호 없음 → 👍
    await customer.reload()
    await expect(mine).toContainText('답변 완료')
    const details = mine.locator('details')
    if ((await details.getAttribute('open')) === null) await details.locator('summary').click()
    const answer = details.locator('> div').first()
    await expect(answer).toContainText(edit.trim())
    expect(await answer.innerText()).not.toMatch(/\[\d+\]/)
    await expect(customer.locator('body')).not.toContainText(PHONE)
    await mine.getByRole('button', { name: '👍 네' }).click()
    await expect(mine.getByText('평가해 주셔서 감사합니다')).toBeVisible()
  })

  // 회귀 방지: 검색창은 "주문번호·내용 검색" — 주문번호로도 찾아야 한다.
  test('문의함: 주문번호로 검색', async ({ browser }) => {
    const agent = await loginAs(browser, 'agent1')
    await agent.goto(`/admin/inbox?status=ALL&q=${orderNo}`)
    await expect(agent.getByRole('row').filter({ hasText: tag })).toHaveCount(1, { timeout: 5_000 })
  })
})
