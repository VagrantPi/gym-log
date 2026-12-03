/** github.io 底下所有 Pages 網站共用同一個瀏覽器來源，彼此讀得到對方的資料 */
export function isSharedOrigin(hostname: string = location.hostname): boolean {
  return hostname === 'github.io' || hostname.endsWith('.github.io')
}
