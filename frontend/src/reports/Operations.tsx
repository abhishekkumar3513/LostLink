import { useMutation, useQueryClient } from '@tanstack/react-query'
import { authorized, Failure } from '../session'
import './operations.css'

export type Metrics = Record<string,number|null>
export function Statistics({ data }: { data: Metrics }) {
  return <dl className="stats">{Object.entries(data).map(([key,n]) =>
    <div key={key}><dt>{key.replaceAll('_',' ')}</dt>
      <dd>{n == null ? '—' : n.toLocaleString() + (key==='recovery_rate' ? '%' : '')}</dd></div>)}</dl>
}

export function useAction() {
  const client = useQueryClient()
  const mutation = useMutation({
    mutationFn: ([path,method,data]:[string,string,unknown]) => authorized(path,method,data),
    onSuccess: () => client.invalidateQueries()
  })
  const error = mutation.error
  const feedback = error ? <p role="alert">{error instanceof Failure && error.status===409 ?
    'This change could not be applied. Check the current state, permissions and duplicate entries.' :
    'Unable to save. Check your access and connection, then reload.'}</p> :
    <span role="status">{mutation.isPending ? 'Saving…' : mutation.isSuccess ? 'Saved' : ''}</span>
  return { send: (path:string,data?:unknown,method='POST') => mutation.mutate([path,method,data]),
    busy: mutation.isPending, feedback }
}

export function Entry({ label, action, save, email=false, max=90 }: {
  label:string; action:string; save:(value:string)=>void; email?:boolean; max?:number
}) {
  return <form className="entry" onSubmit={e=>{
    e.preventDefault()
    const input = e.currentTarget.elements.namedItem('value') as HTMLInputElement
    if (input.value.trim()) save(input.value.trim())
  }}><label>{label}<input required name="value" type={email?'email':'text'} maxLength={email?254:max}/></label>
    <button className="primary">{action}</button></form>
}

export function Pages({page,setPage,length}:{page:number;setPage:(n:number)=>void;length:number}) {
  return page || length===20 ? <div className="actions">
    <button disabled={!page} onClick={()=>setPage(page-1)}>Previous</button>Page {page+1}
    <button disabled={length<20} onClick={()=>setPage(page+1)}>Next</button></div> : null
}
