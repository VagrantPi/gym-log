// 組間休息倒數（手動按「⏱ 休息」開始）。用法：先 `npm run build && npx vite preview --port 4173`，再 `node e2e/rest-timer.mjs [截圖資料夾]`
import assert from 'node:assert/strict'
import { chromium, devices } from 'playwright'

const BASE = process.env.BASE_URL ?? 'http://localhost:4173/'
const SHOTS = process.argv[2]
const browser = await chromium.launch()
const ctx = await browser.newContext({ ...devices['Pixel 7'] })
// 記錄震動與螢幕常亮的呼叫
await ctx.addInitScript(() => {
  window.__vib = JSON.parse(sessionStorage.getItem('__vib') ?? '[]')
  navigator.vibrate = (p) => {
    window.__vib.push(p)
    sessionStorage.setItem('__vib', JSON.stringify(window.__vib))
    return true
  }
  window.__wl = []
  Object.defineProperty(navigator, 'wakeLock', {
    value: {
      request: async () => {
        window.__wl.push('request')
        const s = { released: false, release: async () => ((s.released = true), window.__wl.push('release')) }
        return s
      },
    },
  })
})
const page = await ctx.newPage()
await page.clock.install({ time: new Date('2026-12-01T10:00:00') })
const shot = async (name) => SHOTS && page.screenshot({ path: `${SHOTS}/${name}.png` })
const step = (s) => console.log('✓', s)
const vib = () => page.evaluate(() => window.__vib.length)
const remaining = page.getByTestId('rest-remaining')
const timerBar = page.getByTestId('rest-timer')
const openRow = page.locator('[data-testid="set-row"][data-done="false"]')
const addBtn = page.getByRole('button', { name: '＋ 加一組' })
const tick = (ms) => page.clock.runFor(ms)
const restBtn = (clock) => page.getByRole('button', { name: `⏱ 休息 ${clock}` })
const setVisible = (visible) =>
  page.evaluate((v) => {
    Object.defineProperty(document, 'visibilityState', { configurable: true, get: () => (v ? 'visible' : 'hidden') })
    document.dispatchEvent(new Event('visibilitychange'))
  }, visible)

await page.goto(BASE)
await page.getByRole('button', { name: '上肢', exact: true }).waitFor()
await page.goto(BASE + '#/menu/1/edit')
for (const [i, name] of ['胸推機', '划船機'].entries()) {
  await page.getByRole('button', { name: '＋ 新增器材' }).click()
  const ed = page.getByTestId('exercise-editor').nth(i)
  await ed.waitFor()
  await ed.getByPlaceholder(/名稱/).fill(name)
  await ed.getByPlaceholder(/名稱/).blur()
}
await page.goto(BASE + '#/')
await page.getByRole('button', { name: '上肢', exact: true }).click()
await page.getByTestId('exercise-name').filter({ hasText: '胸推機' }).waitFor()
await page.getByText('休息 60 秒').waitFor()

// 完成一組不會自動倒數；按「⏱ 休息 1:00」才開始
await openRow.getByLabel('完成這組').click()
await addBtn.waitFor()
await tick(1_000)
assert.equal(await timerBar.count(), 0)
await restBtn('1:00').click()
await remaining.filter({ hasText: '1:00' }).waitFor()
assert.equal(await restBtn('1:00').count(), 0)
assert.ok((await page.evaluate(() => window.__wl)).includes('request'))
step('按 ✓ 不會自動倒數；按「⏱ 休息 1:00」才開始，並要求螢幕常亮')

// +15 秒 → 1:15，再過 30 秒 → 0:45
await page.getByRole('button', { name: '+15 秒' }).click()
await remaining.filter({ hasText: '1:15' }).waitFor()
await tick(30_000)
await remaining.filter({ hasText: '0:45' }).waitFor()
// 倒數條不會蓋住「加一組」
const bar = await timerBar.boundingBox()
await addBtn.scrollIntoViewIfNeeded()
const btn = await addBtn.boundingBox()
assert.ok(btn.y + btn.height <= bar.y, '加一組被倒數條蓋住')
await shot('r1-running')
step('+15 秒變 1:15，經過 30 秒剩 0:45；倒數條沒蓋住內容')

// 重新載入：剩餘時間正確
await page.reload()
await remaining.filter({ hasText: '0:45' }).waitFor()
step('倒數中重新載入，剩餘時間仍是 0:45')

// 時間到：震一次，不重複
await tick(46_000)
await page.locator('[data-testid="rest-timer"][data-state="ended"]').waitFor()
assert.equal(await vib(), 1)
assert.deepEqual(await page.evaluate(() => window.__vib[0]), [400, 200, 400, 200, 400])
await tick(5_000)
assert.equal(await vib(), 1)
assert.ok((await page.evaluate(() => window.__wl)).includes('release'))
await shot('r2-ended')
await timerBar.click()
await timerBar.waitFor({ state: 'detached' })
step('時間到震動一次、顯示「休息結束」、釋放螢幕常亮；點一下關閉')

// 同器材記住 1:15；其他器材仍是 1:00
await addBtn.click()
await openRow.getByLabel('完成這組').click()
await restBtn('1:15').click()
await remaining.filter({ hasText: '1:15' }).waitFor()
await page.getByRole('button', { name: '跳過' }).click()
await timerBar.waitFor({ state: 'detached' })
await page.getByRole('button', { name: '下一個 ›' }).click()
await page.getByTestId('exercise-name').filter({ hasText: '划船機' }).waitFor()
await openRow.getByLabel('完成這組').click()
await restBtn('1:00').click()
await remaining.filter({ hasText: '1:00' }).waitFor()
step('胸推機記住 1:15；划船機仍是 1:00；跳過可結束倒數')

// 背景中時間到不震，回到前景補震一次
await setVisible(false)
await tick(65_000)
assert.equal(await vib(), 1)
await setVisible(true)
await page.locator('[data-testid="rest-timer"][data-state="ended"]').waitFor()
for (let i = 0; i < 20 && (await vib()) < 2; i++) await tick(250)
await tick(5_000)
assert.equal(await vib(), 2)
step('在背景時間到不震；回到前景補震一次，不重複')

// 其他頁面：倒數浮在分頁列上方，不蓋住內容；器材編輯頁顯示記住的秒數
await timerBar.click()
await addBtn.click()
await openRow.getByLabel('完成這組').click()
await restBtn('1:00').click()
await remaining.filter({ hasText: '1:00' }).waitFor()
await page.getByRole('link', { name: '離開' }).click()
await page.getByRole('link', { name: '器材', exact: true }).click()
const newBtn = page.getByRole('button', { name: '＋ 新增器材' })
await newBtn.scrollIntoViewIfNeeded()
const floatBar = await timerBar.boundingBox()
const newBox = await newBtn.boundingBox()
assert.ok(newBox.y + newBox.height <= floatBar.y, '器材頁內容被倒數條蓋住')
const tabs = await page.getByRole('link', { name: '日曆', exact: true }).boundingBox()
assert.ok(floatBar.y + floatBar.height <= tabs.y, '倒數條蓋住分頁列')
await shot('r3-floating')
await page.getByTestId('library-item').filter({ hasText: '胸推機' }).click()
await page.getByLabel('休息秒').waitFor()
assert.equal(await page.getByLabel('休息秒').inputValue(), '75')
step('其他頁面倒數浮在分頁列上方、不蓋內容；胸推機的休息秒記成 75')

await browser.close()
console.log('組間倒數 E2E 全部通過')
