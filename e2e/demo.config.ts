import { defineConfig } from '@playwright/test'
import base from './playwright.config'

// 시연 순서를 화면으로 남긴다. demo/shots.sh가 부른다.
export default defineConfig({ ...base, testDir: 'demo', timeout: 240_000, reporter: 'list', use: { ...base.use, viewport: { width: 1440, height: 900 } } })
