// @vitest-environment jsdom
import { afterEach, expect, test, vi } from 'vitest'
import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import App from './App'

afterEach(() => { cleanup(); vi.unstubAllGlobals() })

test('distinguishes an unloaded model from an unavailable ML process', async () => {
  vi.stubGlobal('fetch', vi.fn()
    .mockResolvedValueOnce(Response.json({ database: true, ml: true, modelsLoaded: 0 }))
    .mockResolvedValueOnce(Response.json({ database: true, ml: false, modelsLoaded: null })))
  render(<App/>)
  await screen.findByText(/0 models loaded/)
  expect(screen.getAllByText('Online')).toHaveLength(3)
  fireEvent.click(screen.getByText('Refresh'))
  await screen.findByText('Unavailable')
  expect(screen.queryByText(/models loaded/)).toBeNull()
})

test('losing the API makes downstream checks unknown', async () => {
  vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new Error()))
  render(<App/>)
  await screen.findByRole('alert')
  expect(screen.getAllByText('Unknown')).toHaveLength(2)
})
