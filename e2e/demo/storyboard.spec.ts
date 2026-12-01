import { expect, test, type Locator, type Page } from '@playwright/test'
import { mkdirSync } from 'node:fs'
import { confirmPopup, loginAs } from '../tests/login'

const OUT = '../demo/screenshots'
const TOTAL = 15
const PART = 'FAN STAND 3Z 안전망 (가상)' // 재고 0 → 보류 → 입고 → 완료를 보여 주는 부품
const Q1 = '날개가 부러졌어요. 수리 방법과 비용이 궁금해요. 연락은 010-2345-6789나 02-345-6789로 주세요. 주문번호 20261126-004821'
const Q2 = '받은 지 10일 됐는데 단순 변심 반품 되나요? 포장은 안 뜯었어요'
const Q3 = '다른 6인용 모델의 내솥을 같이 써도 되나요?'
let n = 0

/** 강조할 곳에 빨간 테두리, 아래에 번호와 한 줄 설명을 얹어 찍는다. 화면 내용은 바꾸지 않는다. */
async function shot(page: Page, name: string, role: string, caption: string, ...focus: Locator[]) {
  const no = String(++n).padStart(2, '0')
  for (const f of focus) await expect(f.first()).toBeVisible()
  if (focus[0]) await focus[0].first().evaluate(e => e.scrollIntoView({ block: 'center' }))
  await page.waitForTimeout(300)
  // 요소의 style을 건드리면 다시 그려질 때 사라져서, 위치만 재어 상자를 따로 얹는다
  const boxes = []
  for (const f of focus) boxes.push(await f.first().boundingBox())
  await page.evaluate(list => {
    for (const b of list) if (b) {
      const d = document.createElement('div')
      d.className = 'demo-box'
      d.style.cssText = `position:fixed;z-index:99998;pointer-events:none;border:3px solid #f04452;border-radius:8px;left:${b.x - 5}px;top:${b.y - 5}px;width:${b.width + 10}px;height:${b.height + 10}px;box-sizing:border-box`
      document.body.append(d)
    }
  }, boxes)
  await page.evaluate(([no, total, role, caption]) => {
    const bar = document.createElement('div')
    bar.id = 'demo-bar'
    bar.style.cssText = 'position:fixed;left:0;right:0;bottom:0;z-index:99999;background:#191f28;color:#fff;padding:16px 28px;font:600 20px Pretendard,-apple-system,sans-serif;display:flex;gap:16px;align-items:center'
    for (const [text, css] of [[`${no} / ${total}`, 'color:#8b95a1'], [role, 'background:#3182f6;border-radius:999px;padding:4px 14px;font-size:16px;white-space:nowrap'], [caption, '']]) {
      const s = document.createElement('span')
      s.textContent = text
      s.style.cssText = css
      bar.append(s)
    }
    document.body.append(bar)
  }, [no, String(TOTAL), role, caption])
  await page.screenshot({ path: `${OUT}/${no}-${name}.png` })
  await page.evaluate(() => {
    document.getElementById('demo-bar')?.remove()
    document.querySelectorAll('.demo-box').forEach(e => e.remove())
  })
}

/** 앞 동작의 알림이 겹쳐 찍히지 않게 기다린다. */
const quiet = (page: Page) => expect(page.locator('.ant-message-notice')).toHaveCount(0, { timeout: 15_000 })

async function ask(page: Page, text: string, store = '루메나', model = 'FAN STAND 3Z') {
  await page.goto('/products')
  await page.getByLabel('스토어').selectOption(store)
  await page.getByRole('link', { name: `${model} 문의하기` }).click()
  await page.getByLabel('문의 내용').fill(text)
}
const send = async (page: Page) => {
  await page.getByRole('button', { name: '문의 남기기' }).click()
  await expect(page).toHaveURL(/\/inquiries$/, { timeout: 60_000 })
}

test('시연 순서', async ({ browser }) => {
  mkdirSync(OUT, { recursive: true })

  // ── 1막. 고객: 상품에서 바로 묻는다
  const customer = await loginAs(browser, 'customer1')
  await customer.goto('/products')
  await customer.getByLabel('스토어').selectOption('루메나')
  await shot(customer, 'products', '고객', '스토어 20곳의 상품 200개 중에서 고릅니다', customer.getByLabel('스토어'), customer.getByRole('link', { name: 'FAN STAND 3Z 문의하기' }))
  await ask(customer, Q1)
  await shot(customer, 'ask', '고객', '스토어와 모델은 자동, 고객은 하고 싶은 말만 씁니다', customer.getByTestId('product'), customer.getByLabel('문의 내용'))
  await send(customer)
  const mine = customer.locator('article').filter({ hasText: '날개가 부러졌어요' })
  await expect(mine).toContainText('[전화번호]')
  await expect(customer.locator('body')).not.toContainText('010-2345-6789')
  await shot(customer, 'masked', '고객', '전화번호 2개는 저장 전에 가려지고, 주문번호는 남습니다', mine)
  await ask(customer, Q2)
  await send(customer)
  await ask(customer, Q3, '쿠쿠전자', 'CRP-JHP0610FG')
  await send(customer)

  // ── 2막. 상담원: 근거를 보고 확정한다
  const agent = await loginAs(browser, 'agent1')
  await expect(agent.getByRole('row').filter({ hasText: '10일 됐는데' })).toBeVisible()
  await shot(agent, 'inbox', '상담원', '여러 스토어의 문의를 문의함 한 곳에서 봅니다', agent.getByRole('row').filter({ hasText: '루메나' }), agent.getByRole('row').filter({ hasText: '쿠쿠전자' }))
  await agent.getByRole('row').filter({ hasText: '10일 됐는데' }).click()
  await expect(agent.getByRole('heading', { name: '근거 문서' })).toBeVisible()
  const src = (t: string) => agent.locator('.adm-src').filter({ hasText: t })
  await shot(agent, 'conflict', '상담원', '스토어 정책이 7일과 14일로 다르면 AI가 고르지 않고 둘 다 보여 줍니다', src('7일 이내'), src('14일 이내'))
  await agent.goBack()
  await agent.getByRole('row').filter({ hasText: '날개가 부러졌어요' }).click()
  await expect(agent.getByRole('heading', { name: '근거 문서' })).toBeVisible()
  const draft = agent.getByRole('textbox')
  await shot(agent, 'draft', '상담원', '유·무상과 수리비처럼 근거에 없는 것은 단정하지 않습니다', draft)
  await shot(agent, 'source', '상담원', '근거 번호마다 출처 화면과 확인한 날짜가 붙습니다', agent.locator('.adm-src').first())

  // 확정 전에는 고객에게 아무것도 보이지 않는다
  await customer.goto('/inquiries')
  await expect(mine).toContainText('확인 중')
  await expect(mine.locator('details')).toHaveCount(0)
  await shot(customer, 'hidden', '고객', '상담원이 확정하기 전에는 AI 초안이 보이지 않습니다', mine)

  await draft.fill((await draft.inputValue()) + ' 접수 후 점검 결과와 예상 비용을 먼저 안내드리겠습니다.')
  await agent.getByRole('button', { name: /발\s*송/ }).click()
  await expect(agent.locator('.ant-popconfirm:visible')).toBeVisible()
  await agent.waitForTimeout(400)
  await shot(agent, 'confirm', '상담원', '사람이 고치고 확정해야 나갑니다', agent.locator('.ant-popconfirm:visible .ant-popconfirm-inner-content, .ant-popconfirm:visible .ant-popover-inner').first())
  await confirmPopup(agent)
  await expect(agent.getByText('답변을 발송했습니다')).toBeVisible({ timeout: 30_000 })
  await customer.reload()
  await expect(mine).toContainText('답변 완료')
  await expect(mine.locator('details')).not.toContainText(/\[\d+\]/)
  await shot(customer, 'answered', '고객', '확정된 답변만, 근거 번호 없이 깔끔하게 보입니다', mine.locator('details'))

  // ── 3막. 수리와 재고: 답변에서 끝나지 않는다
  await agent.goto('/admin/inbox?status=ANSWERED')
  await agent.getByRole('row').filter({ hasText: '날개가 부러졌어요' }).click()
  const inquiryId = agent.url().match(/\/(\d+)$/)![1]
  await agent.getByRole('combobox', { name: '교체할 부품' }).click()
  await agent.getByText(`${PART} · 재고 0`).click()
  const receive = agent.getByRole('button', { name: '수리 접수' })
  await shot(agent, 'repair', '상담원', '확정한 문의를 그대로 수리로 접수합니다', agent.locator('.ant-card').filter({ has: receive }))
  await receive.click()
  await expect(agent.getByText('수리로 접수했습니다')).toBeVisible()

  const tech = await loginAs(browser, 'tech1')
  const repair = tech.getByRole('row').filter({ hasText: new RegExp(`#${inquiryId}(?!\\d)`) })
  const stock = tech.getByRole('row').filter({ hasText: PART }).filter({ has: tech.getByRole('spinbutton') })
  await repair.getByRole('button', { name: '교체 완료' }).click()
  await confirmPopup(tech)
  await expect(tech.getByText('재고가 없어 완료를 보류했습니다')).toBeVisible()
  await expect(repair).toContainText('부품 대기')
  await shot(tech, 'no-stock', '담당자', '재고가 없으면 완료되지 않고 보류됩니다', repair, stock)
  await quiet(tech)
  await tech.getByLabel(`${PART} 입고 수량`).fill('1')
  await stock.getByRole('button', { name: /입\s*고/ }).click()
  await expect(stock.getByRole('cell').nth(2)).toHaveText('1')
  await shot(tech, 'receipt', '담당자', '입고하면 수량과 이력이 함께 남습니다', stock)
  await quiet(tech)
  await repair.getByRole('button', { name: '교체 완료' }).click()
  await confirmPopup(tech)
  await expect(repair).toContainText('tech1')
  await expect(stock.getByRole('cell').nth(2)).toHaveText('없음')
  await shot(tech, 'completed', '담당자', '완료·재고 차감·사용 이력이 한 번에 반영됩니다', repair, stock)

  // 다른 고객은 볼 수 없다 (화면이 비어 있어 영상에서는 확인만)
  const other = await loginAs(browser, 'customer2')
  await expect(other.getByText('아직 남긴 문의가 없어요.')).toBeVisible()

  // ── 4막. 운영: 숫자로 확인한다
  const ops = await (await browser.newContext({ viewport: { width: 1440, height: 900 } })).newPage()
  const login = await ops.request.post('http://127.0.0.1:3011/login', { data: { user: 'admin', password: process.env.GRAFANA_PASSWORD ?? 'admin' } })
  expect(login.ok()).toBe(true)
  await ops.goto('http://127.0.0.1:3011/d/dadap?kiosk&from=now-5m&to=now')
  await expect(ops.getByText('KPI · 초안 성공률')).toBeVisible({ timeout: 30_000 })
  await ops.waitForTimeout(8_000)
  await shot(ops, 'ops', '운영', '지연·오류·포화도와 AI 초안 성공률을 한 화면에서 봅니다', ops.getByText('KPI · 초안 성공률'))
  expect(n).toBe(TOTAL)
})
