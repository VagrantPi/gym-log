// Google Identity Services（https://accounts.google.com/gsi/client）用到的最小型別

interface GisTokenResponse {
  access_token?: string
  expires_in?: number
  error?: string
  error_description?: string
}

interface GisTokenClient {
  requestAccessToken(overrides?: { prompt?: string }): void
}

interface GisOAuth2 {
  initTokenClient(config: {
    client_id: string
    scope: string
    callback: (response: GisTokenResponse) => void
    error_callback?: (error: { type: string; message?: string }) => void
  }): GisTokenClient
  revoke(accessToken: string, done?: () => void): void
}

interface Window {
  google?: { accounts: { oauth2: GisOAuth2 } }
}
