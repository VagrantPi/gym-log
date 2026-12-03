// 匯出／匯入備份來回測試。用法：先 `npm run build && npx vite preview --port 4173`，再 `node e2e/backup.mjs`
import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { chromium, devices } from 'playwright'

const BASE = process.env.BASE_URL ?? 'http://localhost:4173/'
const PHOTO = new URL('../public/pwa-512x512.png', import.meta.url).pathname
const headersFile = await readFile(new URL('../public/_headers', import.meta.url), 'utf8')
const CSP = headersFile.match(/Content-Security-Policy: (.+)/)[1]
const browser = await chromium.launch()
const ctx = await browser.newContext({ ...devices['Pixel 7'], acceptDownloads: true, serviceWorkers: 'block' })
// 套上正式的 CSP，確認照片匯出／匯入不會被擋
await ctx.addInitScript(() => {
  window.__csp = []
  document.addEventListener('securitypolicyviolation', (e) => window.__csp.push(`${e.violatedDirective} ${e.blockedURI}`))
})
await ctx.route(`${BASE}**`, async (route) => {
  const res = await route.fetch()
  await route.fulfill({ response: res, headers: { ...res.headers(), 'content-security-policy': CSP } })
})
const page = await ctx.newPage()
const step = (s) => console.log('✓', s)
const status = page.locator('main p.text-center')

// 準備資料：帶照片的器材＋一組紀錄
await page.goto(BASE)
await page.getByRole('button', { name: '上肢', exact: true }).waitFor()
await page.goto(BASE + '#/menu/1/edit')
await page.getByRole('button', { name: '＋ 新增器材' }).click()
const ed = page.getByTestId('exercise-editor').first()
await ed.getByPlaceholder(/名稱/).fill('胸推機')
await ed.getByPlaceholder(/名稱/).blur()
await ed.locator('input[type=file]').setInputFiles(PHOTO)
await page.getByText('換照片').waitFor()
await page.goto(BASE + '#/')
await page.getByRole('button', { name: '上肢', exact: true }).click()
const open = page.locator('[data-testid="set-row"][data-done="false"]')
await open.getByLabel('重量', { exact: true }).fill('40')
await open.getByLabel('完成這組').click()
await page.getByRole('button', { name: '＋ 加一組' }).waitFor()
step('準備資料：胸推機（含照片）記一組 40 kg')

// 匯出：準備 → 卡片 → 下載
await page.goto(BASE + '#/settings')
await page.getByRole('button', { name: '匯出備份' }).click()
const ready = page.getByTestId('export-ready')
await ready.waitFor()
assert.match(await ready.textContent(), /gym-log-\d{4}-\d{2}-\d{2}\.json · [\d.]+ (KB|MB)/)
const [download] = await Promise.all([page.waitForEvent('download'), page.getByRole('button', { name: '下載檔案' }).click()])
await status.filter({ hasText: '已開始下載' }).waitFor()
const path = await download.path()
const data = JSON.parse(await readFile(path, 'utf8'))
assert.equal(data.exercises.length, 1)
assert.match(data.exercises[0].photo, /^data:image\/jpeg;base64,/)
assert.equal(data.setLogs.filter((l) => l.done).length, 1)
step(`匯出：出現檔名與大小，下載成功，JSON 含照片與紀錄（${download.suggestedFilename()}）`)

// 清除 → 匯入
page.once('dialog', (d) => d.accept())
await page.getByRole('button', { name: '清除所有資料' }).click()
await status.filter({ hasText: '已清除' }).waitFor()
await page.getByRole('link', { name: '器材', exact: true }).click()
await page.getByRole('heading', { name: '器材' }).waitFor()
assert.equal(await page.getByTestId('library-item').count(), 0)
await page.getByRole('link', { name: '設定', exact: true }).click()
page.once('dialog', (d) => d.accept())
await page.locator('input[type=file]').setInputFiles(path)
await status.filter({ hasText: '匯入完成：2 份菜單、1 個器材、1 天紀錄' }).waitFor()
await page.getByRole('link', { name: '器材', exact: true }).click()
const item = page.getByTestId('library-item').filter({ hasText: '胸推機' }).filter({ hasText: '上次 40 kg' })
await item.waitFor()
assert.match(await item.getByRole('img').getAttribute('src'), /^blob:/)
step('清除後匯入：菜單、器材、照片、紀錄都回來')

// 錯誤情境：照片轉檔失敗時要顯示原因，不能沒反應
await page.getByRole('link', { name: '設定', exact: true }).click()
await page.evaluate(() => {
  FileReader.prototype.readAsDataURL = function () {
    throw new Error('模擬照片讀取失敗')
  }
})
await page.getByRole('button', { name: '匯出備份' }).click()
await status.filter({ hasText: '匯出失敗：模擬照片讀取失敗' }).waitFor()
assert.equal(await page.getByRole('button', { name: '匯出備份' }).isEnabled(), true)
step('匯出出錯時顯示「匯出失敗：原因」，按鈕可以再按')

assert.deepEqual(await page.evaluate(() => window.__csp), [])
step('全程（含照片匯出、匯入）沒有 CSP 違規')

await browser.close()
console.log('備份 E2E 全部通過')
