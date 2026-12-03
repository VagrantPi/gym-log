// Google Drive 備份／還原（模擬 Google 登入元件與 Drive API，並套上正式的 CSP）。
// 用法：
//   VITE_GOOGLE_CLIENT_ID=test-client.apps.googleusercontent.com VITE_NEW_SITE_URL=https://gym-log.example \
//     npx vite build --outDir /tmp/gymlog-dist-drive
//   npx vite preview --outDir /tmp/gymlog-dist-drive --port 4174 &
//   node e2e/drive.mjs
import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { chromium, devices } from 'playwright'

const BASE = process.env.BASE_URL ?? 'http://localhost:4174/'
const CLIENT_ID = 'test-client.apps.googleusercontent.com'
const headersFile = await readFile(new URL('../public/_headers', import.meta.url), 'utf8')
const CSP = headersFile.match(/Content-Security-Policy: (.+)/)[1]
const step = (s) => console.log('✓', s)

// ── 模擬 Drive（記憶體） ──
const drive = { files: new Map(), pending: new Map(), seq: 0, clock: 0, auth: [], expireNext: false }
const cors = {
  'access-control-allow-origin': '*',
  'access-control-allow-headers': 'authorization, content-type, x-upload-content-type',
  'access-control-allow-methods': 'GET, POST, PUT, DELETE, OPTIONS',
  'access-control-expose-headers': 'Location',
}
async function driveHandler(route) {
  const req = route.request()
  if (req.method() === 'OPTIONS') return route.fulfill({ status: 204, headers: cors })
  const url = new URL(req.url())
  drive.auth.push(req.headers().authorization)
  if (drive.expireNext) {
    drive.expireNext = false
    return route.fulfill({ status: 401, headers: cors, body: '{}' })
  }
  const json = (body, status = 200, extra = {}) =>
    route.fulfill({ status, headers: { ...cors, 'content-type': 'application/json', ...extra }, body: JSON.stringify(body) })
  if (url.pathname === '/upload/drive/v3/files' && req.method() === 'POST') {
    const meta = JSON.parse(req.postData())
    assert.deepEqual(meta.parents, ['appDataFolder'])
    const uploadId = `u${++drive.seq}`
    drive.pending.set(uploadId, meta.name)
    return json({}, 200, { location: `https://www.googleapis.com/upload/drive/v3/files?uploadType=resumable&upload_id=${uploadId}` })
  }
  if (url.pathname === '/upload/drive/v3/files' && req.method() === 'PUT') {
    const name = drive.pending.get(url.searchParams.get('upload_id'))
    const id = `file${++drive.seq}`
    const body = req.postData()
    drive.files.set(id, { id, name, body, modifiedTime: new Date(Date.UTC(2026, 11, 3, 10, ++drive.clock)).toISOString() })
    return json({ id, name })
  }
  if (url.pathname === '/drive/v3/files' && req.method() === 'GET') {
    assert.equal(url.searchParams.get('spaces'), 'appDataFolder')
    const files = [...drive.files.values()]
      .sort((a, b) => b.modifiedTime.localeCompare(a.modifiedTime))
      .map(({ id, name, modifiedTime, body }) => ({ id, name, modifiedTime, size: String(body.length) }))
    return json({ files })
  }
  const m = url.pathname.match(/^\/drive\/v3\/files\/([^/]+)$/)
  if (m && req.method() === 'GET' && url.searchParams.get('alt') === 'media')
    return route.fulfill({ status: 200, headers: { ...cors, 'content-type': 'application/json' }, body: drive.files.get(m[1]).body })
  if (m && req.method() === 'DELETE') {
    drive.files.delete(m[1])
    return route.fulfill({ status: 204, headers: cors })
  }
  return route.fulfill({ status: 404, headers: cors, body: 'unexpected ' + req.method() + ' ' + url })
}

// ── 模擬 Google 登入元件 ──
const GIS_MOCK = `
window.__gis = { requests: [], revoked: [] };
window.google = { accounts: { oauth2: {
  initTokenClient(cfg) {
    return { requestAccessToken(o) {
      window.__gis.requests.push({ prompt: o && o.prompt, scope: cfg.scope, client_id: cfg.client_id });
      const n = window.__gis.requests.length;
      setTimeout(() => cfg.callback({ access_token: 'tok-' + n, expires_in: 3599 }), 20);
    } };
  },
  revoke(t, cb) { window.__gis.revoked.push(t); cb && cb(); },
} } };`

const browser = await chromium.launch()
const ctx = await browser.newContext({ ...devices['Pixel 7'], serviceWorkers: 'block' })
await ctx.addInitScript(() => {
  window.__csp = []
  document.addEventListener('securitypolicyviolation', (e) => window.__csp.push(`${e.violatedDirective} ${e.blockedURI}`))
})
// 每個頁面回應都加上正式的 CSP
await ctx.route(`${BASE}**`, async (route) => {
  const res = await route.fetch()
  await route.fulfill({ response: res, headers: { ...res.headers(), 'content-security-policy': CSP } })
})
await ctx.route('https://accounts.google.com/gsi/client', (route) =>
  route.fulfill({ status: 200, contentType: 'text/javascript', body: GIS_MOCK }),
)
await ctx.route('https://www.googleapis.com/**', driveHandler)

const page = await ctx.newPage()
const toast = page.getByTestId('toast')
const gis = () => page.evaluate(() => window.__gis)
const waitToast = async (text) => {
  await toast.filter({ hasText: text }).waitFor()
  await toast.waitFor({ state: 'detached' })
}

await page.goto(BASE + '#/settings')
await page.getByTestId('drive-section').waitFor()
await page.waitForFunction(() => !!window.google)

// 1. 連結並備份
await page.getByRole('button', { name: '連結並備份到 Drive' }).click()
await waitToast('已備份到 Google Drive')
let g = await gis()
assert.deepEqual(g.requests[0], { prompt: 'consent', scope: 'https://www.googleapis.com/auth/drive.appdata', client_id: CLIENT_ID })
assert.equal(drive.files.size, 1)
assert.equal(JSON.parse([...drive.files.values()][0].body).version, 1)
assert.ok(drive.auth.every((a) => a === 'Bearer tok-1'))
await page.getByTestId('drive-status').filter({ hasText: '成功' }).waitFor()
const stored = await page.evaluate(() => Object.values(localStorage).join('\n'))
assert.ok(!stored.includes('tok-'), '授權不應該寫進 localStorage')
step('連結並備份：只要 drive.appdata 權限、上傳到 appDataFolder、帶 Bearer 授權；授權沒寫進 localStorage')

// 2. 再備份 10 次 → 只留 10 份，授權沿用不再跳視窗
for (let i = 0; i < 10; i++) {
  await page.getByRole('button', { name: '立即備份到 Drive' }).click()
  await waitToast('已備份到 Google Drive')
}
assert.equal(drive.files.size, 10)
assert.ok(![...drive.files.values()].some((f) => f.id === 'file2'), '最舊的一份應該被刪掉')
assert.equal((await gis()).requests.length, 1)
step('備份 11 次後 Drive 只留最新 10 份；授權有效期間不再跳授權視窗')

// 3. 完成訓練時自動備份
await page.goto(BASE + '#/menu/1/edit')
await page.getByRole('button', { name: '＋ 新增器材' }).click()
await page.getByTestId('exercise-editor').first().getByPlaceholder(/名稱/).fill('胸推機')
await page.getByTestId('exercise-editor').first().getByPlaceholder(/名稱/).blur()
await page.goto(BASE + '#/')
await page.getByRole('button', { name: '上肢', exact: true }).click()
const open = page.locator('[data-testid="set-row"][data-done="false"]')
await open.getByLabel('重量', { exact: true }).fill('40')
await open.getByLabel('完成這組').click()
await page.getByRole('button', { name: '＋ 加一組' }).waitFor()
await page.getByRole('button', { name: '完成訓練' }).click()
await waitToast('已備份到 Google Drive')
const newest = [...drive.files.values()].sort((a, b) => b.modifiedTime.localeCompare(a.modifiedTime))[0]
assert.ok(JSON.parse(newest.body).exercises.some((e) => e.name === '胸推機'))
assert.equal(drive.files.size, 10)
step('按「完成訓練」自動備份，最新一份包含剛記錄的資料')

// 4. 清除資料 → 從 Drive 還原
await page.goto(BASE + '#/settings')
page.once('dialog', (d) => d.accept())
await page.getByRole('button', { name: '清除所有資料' }).click()
await page.getByText('已清除').waitFor()
await page.getByRole('button', { name: '從 Drive 還原…' }).click()
const items = page.getByTestId('drive-backup')
await items.nth(9).waitFor()
page.once('dialog', (d) => d.accept())
await items.first().click()
await page.getByTestId('drive-msg').filter({ hasText: '還原完成：2 份菜單、1 個器材、1 天紀錄' }).waitFor()
await page.getByRole('link', { name: '器材', exact: true }).click()
await page.getByTestId('library-item').filter({ hasText: '胸推機' }).filter({ hasText: '上次 40 kg' }).waitFor()
step('清除後從 Drive 還原最新一份，資料回來')

// 5. 授權過期 → 提示再按一次 → 重新授權（不再跳同意畫面）
await page.getByRole('link', { name: '設定', exact: true }).click()
drive.expireNext = true
await page.getByRole('button', { name: '立即備份到 Drive' }).click()
await waitToast('授權已過期，請再按一次')
await page.getByTestId('drive-status').filter({ hasText: '失敗' }).waitFor()
await page.getByRole('button', { name: '立即備份到 Drive' }).click()
await waitToast('已備份到 Google Drive')
g = await gis()
assert.equal(g.requests.length, 2)
assert.equal(g.requests[1].prompt, '')
step('授權過期時提示再按一次；重新授權不再跳同意畫面')

// 6. 中斷連線
page.once('dialog', (d) => d.accept())
await page.getByRole('button', { name: '中斷 Google 連線' }).click()
await page.getByTestId('drive-msg').filter({ hasText: '已中斷 Google 連線' }).waitFor()
assert.deepEqual((await gis()).revoked, ['tok-2'])
assert.equal(await page.evaluate(() => Object.keys(localStorage).filter((k) => k.includes('drive')).length), 0)
await page.getByRole('button', { name: '連結並備份到 Drive' }).waitFor()
step('中斷連線：撤銷授權，localStorage 不留任何 Drive 狀態')

assert.deepEqual(await page.evaluate(() => window.__csp), [])
step('全程沒有 CSP 違規')

// 7. 舊的 github.io 網址：Drive 停用、顯示搬家提示、匯出照常
const old = await ctx.newPage()
await old.route('http://vagrantpi.github.io/**', async (route) => {
  const res = await route.fetch({ url: route.request().url().replace('http://vagrantpi.github.io/gym-log/', BASE) })
  await route.fulfill({ response: res })
})
await old.goto('http://vagrantpi.github.io/gym-log/#/settings')
await old.getByTestId('moved-banner').filter({ hasText: 'gym-log.example' }).waitFor()
await old.getByTestId('drive-unavailable').filter({ hasText: '基於安全不開放' }).waitFor()
await old.getByRole('button', { name: '匯出備份' }).waitFor()
step('舊的 github.io 網址：顯示搬家提示、Drive 停用、仍可匯出')

await browser.close()
console.log('Drive E2E 全部通過')
