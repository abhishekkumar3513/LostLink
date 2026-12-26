import { test, expect } from '@playwright/test'

const origin = process.env.WEB_ORIGIN || 'http://127.0.0.1:3000'

for (const width of [1440, 390]) {
  test('live service checks at width ' + width, async ({ page }) => {
    await page.setViewportSize({ width, height: 900 })
    await page.goto(origin)
    await expect(page.getByText('Online', { exact: true })).toHaveCount(3)
    const response = page.waitForResponse(origin + '/api/v1/status')
    await page.getByRole('button', { name: 'Refresh' }).click()
    const disabled = process.env.ML_ENABLED === 'false'
    expect(await (await response).json()).toEqual({ database: true, ml: true,
      modelsLoaded: disabled ? 0 : 2, inference: disabled ? 'disabled' : 'ready' })
    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(width)
    await page.getByText('View system status').click()
    await expect(page).toHaveURL(/#status$/)
    await page.getByText('API docs').click()
    await expect(page.locator('.opblock-summary-path[data-path="/api/v1/status"]')).toBeVisible()
  })
}
