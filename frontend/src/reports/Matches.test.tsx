// @vitest-environment jsdom
import { render, screen } from '@testing-library/react'
import { expect, test } from 'vitest'
import { Breakdown } from './Matches'

test('shows missing image evidence separately from a low score', () => {
  render(<Breakdown evidence={{score:.75, reasons:['Similar text.'],
    components:{image:null,text:.9,attributes:.6,location:.3,time:0},
    weights:{image:0,text:.5,attributes:.2,location:.2,time:.1}}}/>)
  expect(screen.getByText('Unavailable')).toBeTruthy()
  expect(screen.getByText('0%')).toBeTruthy()
  expect(screen.getByText('75%')).toBeTruthy()
  expect(screen.getByText('Similar text.')).toBeTruthy()
  expect(screen.getByText(/Ownership still needs verification/)).toBeTruthy()
})
