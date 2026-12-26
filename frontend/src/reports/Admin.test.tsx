// @vitest-environment jsdom
import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter } from 'react-router-dom'
import { expect, test, vi } from 'vitest'
import { authorized } from '../session'
import { Admin } from './Admin'

vi.mock('../session',()=>({authorized:vi.fn(),Failure:class extends Error {}}))

test('admin keeps an empty rate distinct from zero and submits the chosen application',async()=>{
  vi.mocked(authorized).mockImplementation(async path=>{
    if (path==='/admin/overview') return {metrics:{lost:0,recovery_rate:null},categories:[],months:[],jobs:[]}
    if (path==='/admin/queues/ORGANIZATIONS?page=0') return [{id:'team',state:'PENDING'}]
    return []
  })
  const client=new QueryClient()
  const view=render(<QueryClientProvider client={client}><MemoryRouter><Admin/></MemoryRouter></QueryClientProvider>)
  const approve=await screen.findByRole('button',{name:'APPROVE'})
  expect(screen.getByText('—')).toBeTruthy()
  expect(screen.getByText('0')).toBeTruthy()
  fireEvent.click(approve)
  await waitFor(()=>expect(authorized).toHaveBeenCalledWith('/admin/organizations/team','PATCH',{decision:'APPROVE'}))
  await screen.findByText('Saved')
  view.unmount()
  client.clear()
})
