const configuredApiBase = (import.meta.env.VITE_API_URL?.trim() || 'http://localhost:8080').replace(/\/+$/, '')
const API_BASE = /\/api$/i.test(configuredApiBase) ? configuredApiBase : `${configuredApiBase}/api`
let accessToken: string | null = localStorage.getItem('garage_token')
let refreshToken: string | null = localStorage.getItem('garage_refresh_token')
let refreshInFlight: Promise<boolean> | null = null

export type ApiError = Error & { status?: number }

export function setAuthTokens(access: string | null, refresh: string | null) {
  accessToken = access
  refreshToken = refresh
  if (access) localStorage.setItem('garage_token', access)
  else localStorage.removeItem('garage_token')
  if (refresh) localStorage.setItem('garage_refresh_token', refresh)
  else localStorage.removeItem('garage_refresh_token')
}

export async function api<T>(
  path: string,
  options: RequestInit & { auth?: boolean } = {},
): Promise<T> {
  const { auth = true, headers, ...requestOptions } = options
  const apiPath = normalizeApiPath(path)
  let response = await send(apiPath, requestOptions, headers, auth)
  if (response.status === 401 && auth && refreshToken && apiPath !== '/auth/refresh') {
    if (await refreshSession()) {
      response = await send(apiPath, requestOptions, headers, auth)
    }
  }
  const body = await response.json().catch(() => null) as
    | { success?: boolean; data?: T; message?: string }
    | null
  if (!response.ok || !body?.success) {
    const error = new Error(body?.message || `Request failed (${response.status})`) as ApiError
    error.status = response.status
    throw error
  }
  return body.data as T
}

function send(path: string, options: RequestInit, headers: HeadersInit | undefined, auth: boolean) {
  return fetch(`${API_BASE}${path}`, {
    ...options,
    headers: {
      'Content-Type': 'application/json',
      ...(auth && accessToken ? { Authorization: `Bearer ${accessToken}` } : {}),
      ...headers,
    },
  })
}

function normalizeApiPath(path: string) {
  const leadingSlashPath = path.startsWith('/') ? path : `/${path}`
  if (leadingSlashPath === '/api') return '/'
  return leadingSlashPath.startsWith('/api/') ? leadingSlashPath.slice(4) : leadingSlashPath
}

function refreshSession(): Promise<boolean> {
  if (refreshInFlight) return refreshInFlight
  if (!refreshToken) return Promise.resolve(false)

  refreshInFlight = (async () => {
    const refreshed = await fetch(`${API_BASE}/auth/refresh`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ refreshToken }),
    })
    const body = await refreshed.json().catch(() => null) as
      | { success?: boolean; data?: { accessToken: string; refreshToken: string } }
      | null
    if (refreshed.ok && body?.success && body.data) {
      setAuthTokens(body.data.accessToken, body.data.refreshToken)
      return true
    }
    setAuthTokens(null, null)
    localStorage.removeItem('garage_user')
    window.dispatchEvent(new Event('garage:session-expired'))
    return false
  })().catch((reason: unknown) => {
    setAuthTokens(null, null)
    localStorage.removeItem('garage_user')
    window.dispatchEvent(new Event('garage:session-expired'))
    throw reason
  }).finally(() => {
    refreshInFlight = null
  })

  return refreshInFlight
}
