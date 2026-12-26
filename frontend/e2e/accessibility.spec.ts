import { test,expect } from '@playwright/test'
import AxeBuilder from '@axe-core/playwright'

const origin=process.env.WEB_ORIGIN || 'http://localhost:3000'
for (const width of [360,768,1440]) {
  test('keyboard and accessible public pages at '+width, async ({page})=>{
    test.setTimeout(90000)
    await page.setViewportSize({width,height:900})
    await page.emulateMedia({reducedMotion:'reduce'})
    for (const path of ['/','/login','/register']) {
      await page.goto(origin+path)
      await expect(page.getByRole('heading',{level:1})).toBeVisible()
      if (path==='/') {
        await page.keyboard.press('Tab')
        await expect(page.getByRole('link',{name:'Skip to content'})).toBeFocused()
        await page.keyboard.press('Enter')
        await expect(page.getByRole('main')).toBeFocused()
      }
      expect(await page.evaluate(()=>document.documentElement.scrollWidth)).toBeLessThanOrEqual(width)
      const {violations}=await new AxeBuilder({page}).withTags(['wcag2a','wcag2aa','wcag21a','wcag21aa']).analyze()
      expect(violations.map(v=>[v.id,v.nodes.map(n=>n.target)])).toEqual([])
    }
  })
}
