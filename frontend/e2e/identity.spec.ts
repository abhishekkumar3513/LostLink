import { expect, test, type APIRequestContext } from '@playwright/test'
import { randomUUID } from 'node:crypto'

const origin = process.env.WEB_ORIGIN || 'http://localhost:3000'
const api = origin + '/api/v1'
const inbox = process.env.MAIL_ORIGIN || 'http://127.0.0.1:8025'
const emailAddress = () => 'test-' + randomUUID() + '@example.test'

async function link(request: APIRequestContext, email: string, path: string) {
  const list = await (await request.get(inbox + '/api/v1/search?query=to:' + encodeURIComponent(email))).json()
  const message = list.messages.find((m: {Subject: string}) => m.Subject.startsWith(path === 'verify' ? 'Verify' : 'Reset'))
  expect(message).toBeTruthy()
  const body = await (await request.get(inbox + '/api/v1/message/' + message.ID)).json()
  const url = new URL(body.Text.split('\n').find((line: string) => line.startsWith('http')).trim())
  expect(url.pathname).toBe('/' + path)
  return url
}

test('registration, verification, profile, password change and logout on mobile', async ({ page, request }) => {
  test.setTimeout(90000)
  await page.setViewportSize({ width: 390, height: 844 })
  const email = emailAddress()
  const password = randomUUID()
  const next = randomUUID()
  const button = (name: string) => page.getByRole('button', { name, exact: true }).click()
  const field = (name: string, value: string) => page.getByLabel(name, { exact: true }).fill(value)
  await page.goto(origin + '/register')
  await button('Create account')
  await expect(page.getByText('Use at least two characters.')).toBeVisible()
  await field('Display name', 'Sample User')
  await field('Email address', email)
  await field('Password', password)
  await button('Create account')
  await expect(page.getByRole('status')).toContainText('Check your inbox')
  const url = await link(request, email, 'verify')
  await page.goto(url.href)
  await button('Verify email')
  await expect(page.getByRole('status')).toContainText('Email verified')
  await field('Email address', email)
  await field('Password', password)
  await button('Sign in')
  await expect(page.getByText(email)).toBeVisible()
  await field('Display name', 'Changed Name')
  await page.getByRole('checkbox').uncheck()
  await button('Save changes')
  await expect(page.getByRole('status')).toContainText('saved')
  await page.reload()
  await expect(page.getByLabel('Display name')).toHaveValue('Changed Name')
  await expect(page.getByRole('checkbox')).not.toBeChecked()
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(390)
  await page.getByText('Change password').click()
  await field('Current password', password)
  await field('New password', next)
  await button('Change password')
  await expect(page.getByRole('status')).toContainText('Password changed')
  await field('Email address', email)
  await field('Password', next)
  await button('Sign in')
  await button('Sign out')
  await expect(page).toHaveURL(url.origin + '/')
  await page.goto(url.origin + '/profile')
  await expect(page.getByRole('button', {name:'Sign in'})).toBeVisible()
})

test('CSRF, roles, refresh replay, password reset and access revocation', async ({ request, playwright }) => {
  test.setTimeout(90000)
  const email = emailAddress()
  const password = randomUUID()
  const registration = { email, password, displayName: 'Security Fixture' }
  const csrf = (await (await request.get(api + '/auth/csrf')).json()).token
  const headers = { 'X-XSRF-TOKEN': csrf }
  const post = async (path: string, data = {}) => {
    headers['X-XSRF-TOKEN'] = (await (await request.get(api + '/auth/csrf')).json()).token
    return request.post(api + '/auth/' + path, { data, headers })
  }
  const bearer = (token: string) => ({ Authorization: 'Bearer ' + token })
  const me = (token: string) => request.get(api + '/users/me', { headers: bearer(token) })
  const login = async (pass: string) => {
    const result = await post('login', { email, password: pass })
    expect(result.status()).toBe(200)
    return (await result.json()).accessToken
  }

  expect((await request.get(api + '/users/me')).status()).toBe(401)
  expect((await request.post(api + '/auth/register', { data: registration })).status()).toBe(403)
  expect((await request.post(api + '/auth/register', { data: registration,
    headers: { ...headers, Origin: 'https://untrusted.invalid' } })).status()).toBe(403)
  expect((await post('register', { ...registration, roles: ['PLATFORM_ADMIN'] })).status()).toBe(400)
  expect((await post('register', registration)).status()).toBe(202)
  expect((await post('register', registration)).status()).toBe(202)
  expect((await post('login', { email, password })).status()).toBe(401)
  const original = await link(request, email, 'verify')
  expect((await post('resend', { email })).status()).toBe(202)
  const verified = await link(request, email, 'verify')
  expect((await post('verify', { token: original.hash.slice(1) })).status()).toBe(400)
  expect((await post('verify', { token: verified.hash.slice(1) })).status()).toBe(204)
  expect((await post('verify', { token: verified.hash.slice(1) })).status()).toBe(400)
  const access = await login(password)
  const profile = await (await me(access)).json()
  expect(profile.roles).toEqual(['USER'])
  expect(Object.keys(profile).sort()).toEqual(['displayName','email','emailAlerts','id','roles'])
  expect((await request.patch(api + '/admin/users/' + profile.id + '/suspension', {
    headers: { ...headers, ...bearer(access) }, data: { suspended: true }
  })).status()).toBe(403)
  headers['X-XSRF-TOKEN'] = (await (await request.get(api + '/auth/csrf')).json()).token
  const state = await request.storageState()
  const cookie = state.cookies.find(c => c.name === 'll_refresh')
  expect(cookie?.httpOnly).toBe(true)
  expect(cookie?.sameSite).toBe('Strict')
  const other = await playwright.request.newContext({ storageState: state })
  try {
    const responses = await Promise.all([
      request.post(api + '/auth/refresh', { headers }), other.post(api + '/auth/refresh', { headers })
    ])
    expect(responses.map(r => r.status()).sort()).toEqual([200,401])
    const rotated = (await responses.find(r => r.ok())!.json()).accessToken
    expect((await me(rotated)).status()).toBe(401)
    expect((await me(access)).status()).toBe(401)
  } finally { await other.dispose() }

  const previous = await login(password)
  expect((await post('password/forgot', { email })).status()).toBe(202)
  const recovery = await link(request, email, 'reset')
  const reset = { token: recovery.hash.slice(1), password: randomUUID() }
  expect((await post('password/reset', reset)).status()).toBe(204)
  expect((await post('password/reset', reset)).status()).toBe(400)
  expect((await me(previous)).status()).toBe(401)
  expect((await post('login', { email, password })).status()).toBe(401)
  const current = await login(reset.password)
  expect((await post('logout')).status()).toBe(204)
  expect((await me(current)).status()).toBe(401)
  expect((await post('refresh')).status()).toBe(401)
})
