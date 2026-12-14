/**
 * 백엔드(/api) 호출 공통 함수. 화면 코드는 fetch를 직접 쓰지 말고 이것만 쓴다.
 *
 * 처리해 주는 것
 * - 응답 { "data": ... } 에서 data만 꺼내 돌려준다
 * - 오류 { "error": { "code", "message" } } 는 ApiError로 던진다
 * - POST·PUT·PATCH·DELETE 요청에 CSRF 토큰(X-XSRF-TOKEN)을 자동으로 붙인다
 * - CSRF 토큰이 만료돼 403 csrf_invalid가 오면 토큰을 다시 받아 한 번 재시도한다
 * - 401(로그인 필요)이면 setUnauthorizedHandler로 등록한 함수를 부른다 (예: 로그인 화면으로 이동)
 * - 세션 쿠키가 같이 가도록 credentials: 'same-origin'
 *
 * 사용 예
 *   const me = await api.get<User>('/users/me')
 *   await api.post('/auth/login', { email, password })
 *   const result = await api.upload<UploadResult>('/uploads', file)
 *   try { ... } catch (e) { if (e instanceof ApiError && e.code === 'csv_invalid') ... }
 *
 * 경로는 '/api'를 뺀 나머지만 쓴다. ('/users/me' → 실제 요청 '/api/users/me')
 * JSON 필드는 백엔드 규칙대로 snake_case로 온다. 변환하지 않는다.
 */

const BASE = '/api'
const CSRF_COOKIE = 'XSRF-TOKEN'
const CSRF_HEADER = 'X-XSRF-TOKEN'
const SAFE_METHODS = new Set(['GET', 'HEAD', 'OPTIONS'])

export class ApiError extends Error {
  readonly status: number
  readonly code: string

  constructor(status: number, code: string, message: string) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
  }
}

type Method = 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE'
type Query = Record<string, string | number | boolean | undefined | null>

let onUnauthorized: (() => void) | null = null

/** 401이 왔을 때 할 일을 등록한다. 앱 시작할 때 한 번만 부른다. */
export function setUnauthorizedHandler(handler: () => void): void {
  onUnauthorized = handler
}

function readCookie(name: string): string | null {
  const hit = document.cookie.split('; ').find((c) => c.startsWith(name + '='))
  return hit ? decodeURIComponent(hit.slice(name.length + 1)) : null
}

/** CSRF 토큰을 새로 받는다. 응답과 함께 쿠키 XSRF-TOKEN이 내려온다. */
export async function refreshCsrf(): Promise<string> {
  const res = await fetch(`${BASE}/auth/csrf`, { credentials: 'same-origin' })
  if (!res.ok) throw await toApiError(res)
  const body = (await res.json()) as { data: { token: string } }
  return readCookie(CSRF_COOKIE) ?? body.data.token
}

async function csrfToken(): Promise<string> {
  return readCookie(CSRF_COOKIE) ?? (await refreshCsrf())
}

function buildUrl(path: string, query?: Query): string {
  const url = BASE + (path.startsWith('/') ? path : '/' + path)
  if (!query) return url
  const params = new URLSearchParams()
  for (const [k, v] of Object.entries(query)) {
    if (v !== undefined && v !== null) params.append(k, String(v))
  }
  const qs = params.toString()
  return qs ? `${url}?${qs}` : url
}

async function toApiError(res: Response): Promise<ApiError> {
  try {
    const body = (await res.json()) as { error?: { code?: string; message?: string } }
    if (body.error?.code) {
      return new ApiError(res.status, body.error.code, body.error.message ?? '')
    }
  } catch {
    // JSON이 아닌 응답 (Nginx 502 등)
  }
  return new ApiError(res.status, `http_${res.status}`, `요청에 실패했습니다 (${res.status})`)
}

async function request<T>(method: Method, path: string, body?: unknown, query?: Query, retried = false, extra?: Record<string, string>): Promise<T> {
  const headers: Record<string, string> = { Accept: 'application/json', ...extra }
  let payload: BodyInit | undefined

  if (body instanceof FormData) {
    payload = body // Content-Type은 브라우저가 boundary와 함께 정한다
  } else if (body !== undefined) {
    headers['Content-Type'] = 'application/json'
    payload = JSON.stringify(body)
  }
  if (!SAFE_METHODS.has(method)) {
    headers[CSRF_HEADER] = await csrfToken()
  }

  let res: Response
  try {
    res = await fetch(buildUrl(path, query), { method, headers, body: payload, credentials: 'same-origin' })
  } catch {
    throw new ApiError(0, 'network_error', '서버에 연결할 수 없습니다')
  }

  if (res.ok) {
    if (res.status === 204) return undefined as T
    const text = await res.text()
    if (!text) return undefined as T
    const json = JSON.parse(text) as { data?: T }
    return (json.data ?? json) as T
  }

  const err = await toApiError(res)
  if (err.status === 403 && err.code === 'csrf_invalid' && !retried) {
    await refreshCsrf()
    return request<T>(method, path, body, query, true, extra)
  }
  if (err.status === 401 && onUnauthorized) {
    onUnauthorized()
  }
  throw err
}

export const api = {
  get: <T>(path: string, query?: Query) => request<T>('GET', path, undefined, query),
  // headers: 정비 기록 수정·확정·삭제처럼 If-Match가 필요한 요청에 쓴다.
  post: <T>(path: string, body?: unknown, headers?: Record<string, string>) => request<T>('POST', path, body, undefined, false, headers),
  put: <T>(path: string, body?: unknown) => request<T>('PUT', path, body),
  patch: <T>(path: string, body?: unknown, headers?: Record<string, string>) => request<T>('PATCH', path, body, undefined, false, headers),
  delete: <T>(path: string, headers?: Record<string, string>) => request<T>('DELETE', path, undefined, undefined, false, headers),
  /** 파일 업로드 (multipart/form-data). 필드 이름은 백엔드 API에 맞춘다. 기본값 'file' */
  upload: <T>(path: string, file: File, field = 'file', extra?: Record<string, string>) => {
    const form = new FormData()
    form.append(field, file)
    for (const [k, v] of Object.entries(extra ?? {})) form.append(k, v)
    return request<T>('POST', path, form)
  },
}
