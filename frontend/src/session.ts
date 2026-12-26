export type Profile = {
  id: string
  email: string
  displayName: string
  emailAlerts: boolean
  roles: string[]
}

let access = ''
let issuedAt = 0
let owner: string | undefined
export class Failure extends Error {
  constructor(readonly status: number) { super('Request failed') }
}

async function request<T>(path: string, method: string, data?: unknown, authorized = false, key?: string): Promise<T> {
  const headers = new Headers()
  if (key) headers.set('Idempotency-Key',key)
  if (method !== 'GET') {
    const csrf = await fetch('/api/v1/auth/csrf', { cache: 'no-store', signal: AbortSignal.timeout(10000) })
    if (!csrf.ok) throw new Failure(csrf.status)
    headers.set('X-XSRF-TOKEN', (await csrf.json()).token)
    if (!(data instanceof FormData)) headers.set('Content-Type', 'application/json')
  }
  if (authorized) headers.set('Authorization', 'Bearer ' + access)
  const result = await fetch('/api/v1' + path, {
    method, headers, body: data instanceof FormData ? data : JSON.stringify(data),
    signal: AbortSignal.timeout(data instanceof FormData || path.endsWith('/matches/refresh') || path.endsWith('/actions') ? 40000 : 15000)
  })
  if (!result.ok) throw new Failure(result.status)
  if (result.headers.get('content-type')?.startsWith('image/')) return await result.blob() as T
  if (result.status === 204 || result.status === 202) return undefined as T
  return result.json()
}

// Serialize cookie rotation across tabs. Never persist the JWT or refresh token in JS storage.
function exclusive<T>(task: () => Promise<T>) {
  return navigator.locks ? navigator.locks.request('lostlink-session', task) : task()
}

async function authenticate(path: string, data?: unknown) {
  return exclusive(async () => {
    access = (await request<{ accessToken: string }>(path, 'POST', data)).accessToken
    issuedAt = Date.now()
  })
}

export async function authorized<T>(path: string, method = 'GET', data?: unknown, key?: string) {
  try {
    return await request<T>(path, method, data, true,key)
  } catch (error) {
    if (!(error instanceof Failure) || error.status !== 401) throw error
    await authenticate('/auth/refresh')
    // Another tab may have signed into a different account while this form was open.
    const current = await request<Profile>('/users/me', 'GET', undefined, true)
    if (!owner || current.id !== owner) {
      access = ''
      throw new Failure(401)
    }
    return request<T>(path, method, data, true,key)
  }
}

export async function openSession(credentials?: unknown) {
  await authenticate(credentials ? '/auth/login' : '/auth/refresh', credentials)
  const profile = await request<Profile>('/users/me', 'GET', undefined, true)
  owner = profile.id
  return profile
}

export async function logout() {
  await exclusive(() => request<void>('/auth/logout', 'POST'))
  access = ''
  owner = undefined
}

export async function changePassword(body: unknown) {
  await authorized<void>('/auth/password/change', 'POST', body)
  access = ''
  owner = undefined
}

export const edit = (body: unknown) => authorized<Profile>('/users/me', 'PATCH', body)

export async function socketCredentials() {
  if (owner && Date.now()-issuedAt >= 7.5*60*1000) await authenticate('/auth/refresh')
  const current = await authorized<Profile>('/users/me')
  if (!owner || current.id !== owner) throw new Failure(401)
  return {Authorization:'Bearer '+access}
}
export const submit = (action: string, body: unknown) => request<void>('/auth/' + action, 'POST', body)
