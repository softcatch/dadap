import { defineConfig } from '@playwright/test'

// 이미 떠 있는 스택(docker compose)에 붙는다. 실제 OpenAI 호출이라 순차 실행 + 넉넉한 타임아웃.
export default defineConfig({
  testDir: 'tests',
  workers: 1,
  fullyParallel: false,
  timeout: 120_000,
  expect: { timeout: 10_000 },
  reporter: [['list'], ['html', { open: 'never' }]],
  use: {
    baseURL: process.env.E2E_BASE_URL ?? 'http://localhost:3000',
    trace: 'retain-on-failure',
    locale: 'ko-KR',
    timezoneId: 'Asia/Seoul',
  },
})
