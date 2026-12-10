// Grafana 다답 대시보드를 시간 구간으로 캡처한다 (포트폴리오 자료, loadtest/screenshots/ 는 로컬 전용)
// 실행: node loadtest/grafana-shots.mjs <이름> <시작 epoch초> <끝 epoch초>
import { createRequire } from 'node:module';
const { chromium } = createRequire(new URL('../e2e/package.json', import.meta.url))('playwright');

const [name, from, to] = process.argv.slice(2);
const GRAFANA = 'http://127.0.0.1:3011';
const range = `from=${from}000&to=${to}000&timezone=browser`;
const PANELS = { 1: 'p95', 2: 'rps', 3: 'errors', 4: 'cpu', 5: 'threads', 6: 'db-conn', 7: 'up', 12: 'heap', 13: 'k6-vus', 14: 'k6-p95' };
const dir = new URL('./screenshots/', import.meta.url).pathname;

const browser = await chromium.launch();
const page = await browser.newPage({ viewport: { width: 1600, height: 2050 }, locale: 'ko-KR' });
// 로그인 API로 세션 쿠키만 받는다 (폼 로그인은 첫 로그인 때 비밀번호 변경 화면이 끼어든다)
const login = await page.request.post(`${GRAFANA}/login`, { data: { user: 'admin', password: process.env.GRAFANA_PASSWORD || 'admin' } });
if (!login.ok()) throw new Error(`Grafana 로그인 실패 ${login.status()}`);

await page.goto(`${GRAFANA}/d/dadap/?${range}&kiosk&refresh=`);
await page.waitForFunction(() => document.querySelectorAll('.u-over').length >= 8, null, { timeout: 30000 });
await page.waitForTimeout(2000);
await page.screenshot({ path: `${dir}${name}-dashboard.png` });
for (const [id, label] of Object.entries(PANELS)) {
  await page.setViewportSize({ width: 1000, height: 450 });
  await page.goto(`${GRAFANA}/d-solo/dadap/?${range}&panelId=${id}`);
  await page.waitForTimeout(2500);
  await page.screenshot({ path: `${dir}${name}-${id}-${label}.png` });
}
if (process.env.ALERTS) {   // 경보 목록은 지금 상태만 보인다 — 측정 직후에 찍는다
  await page.setViewportSize({ width: 1400, height: 1000 });
  await page.goto(`${GRAFANA}/alerting/list?view=list`);
  await page.getByText('다답', { exact: true }).first().click();   // 폴더를 펼친다
  await page.waitForTimeout(3000);
  await page.screenshot({ path: `${dir}${name}-alerts.png` });
}
await browser.close();
console.log(`saved ${name}-*.png to ${dir}`);
