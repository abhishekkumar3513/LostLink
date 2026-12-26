// @vitest-environment jsdom
import { afterEach, expect, test, vi } from 'vitest'
import { edit, openSession } from './session'

afterEach(() => vi.unstubAllGlobals())

test.each(['same', 'different'])('refresh checks the %s account before retrying an edit', async kind => {
  const profile = { id: 'initial', displayName: 'First' }
  const fetch = vi.fn()
  for (const body of [{token:'csrf'}, {accessToken:'first'}, profile, {token:'csrf'}]) {
    fetch.mockResolvedValueOnce(Response.json(body))
  }
  fetch.mockResolvedValueOnce(new Response(null, {status:401}))
  for (const body of [{token:'csrf'}, {accessToken:'renewed'}, {id: kind === 'same' ? 'initial' : 'other'},
    {token:'csrf'}, {...profile, displayName:'Edited'}]) {
    fetch.mockResolvedValueOnce(Response.json(body))
  }
  vi.stubGlobal('fetch', fetch)
  await openSession()
  const attempt = edit({ displayName:'Edited', emailAlerts:true })
  if (kind === 'same') await expect(attempt).resolves.toMatchObject({ displayName:'Edited' })
  else await expect(attempt).rejects.toMatchObject({ status:401 })
  const edits = fetch.mock.calls.filter(([, options]) => options.method === 'PATCH')
  expect(edits.length).toBe(kind === 'same' ? 2 : 1)
  expect(edits[0][1].headers.get('X-XSRF-TOKEN')).toBe('csrf')
})
