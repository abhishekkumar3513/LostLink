// @vitest-environment jsdom
import { expect, test } from 'vitest'
import { roundPoint, validateFiles } from './data'

test('rounds both coordinates before submission', () => {
  expect(roundPoint(-12.971,77.594)).toEqual({lat:-12.97,lng:77.59})
})

test('counts retained photos and rejects unsupported image formats', () => {
  const file = new File(['test'],'image.png',{ type:'image/png' })
  expect(validateFiles([file],4)).toBe('')
  expect(validateFiles([file],5)).toContain('five')
  expect(validateFiles([new File(['test'],'image.svg',{type:'image/svg+xml'})],0)).toContain('JPEG')
})
