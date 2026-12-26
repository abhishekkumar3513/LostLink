import { useState } from 'react'
import { Link } from 'react-router-dom'
import { ArrowLeft } from 'lucide-react'
import { useData } from './data'
import { Entry, Pages, Statistics, type Metrics, useAction } from './Operations'

type Count = {name:string; total:number}
type Overview = {cache?:Metrics; metrics:Metrics; months:Count[]; categories:Count[]; jobs:Count[]}
type Row = {id:string; state?:string; actor?:string; version?:number; intake?:string; suspended?:boolean}
const queues = ['ORGANIZATIONS','USERS','REPORTS','DISPUTES','FLAGS','FAILURES','AUDIT']

export function Admin() {
  const overview = useData<Overview>('/admin/overview')
  const [queue,choose] = useState(queues[0])
  const [page,setPage] = useState(0)
  const rows = useData<Row[]>('/admin/queues/'+queue+'?page='+page)
  const {send,feedback,busy} = useAction()
  const [reason,explain] = useState('')
  function controls(r:Row) {
    const patch = (path:string,data:unknown)=>send('/admin/'+path,data,'PATCH')
    const review = {version:r.version,reason}
    switch (queue) {
      case 'ORGANIZATIONS': return (r.state==='PENDING'?['APPROVE','REJECT']:
        r.state==='APPROVED'?['SUSPEND']:r.state==='SUSPENDED'?['RESTORE']:[]).map(decision=>
        <button key={decision} onClick={()=>patch('organizations/'+r.id,{decision})}>{decision}</button>)
      case 'USERS': return <button onClick={()=>patch('users/'+r.id+'/suspension',{suspended:!r.suspended})}>
        {r.suspended?'Restore access':'Suspend access'}</button>
      case 'REPORTS': return <>
        <Link className="back" to={'/reports/'+r.id}>Inspect report</Link>
        <button disabled={!reason.trim() || ['RECEIVED','REQUESTED'].includes(r.intake || '')}
          onClick={()=>{if (window.confirm('Permanently close this report?')) send('/admin/reports/'+r.id+'/close',review)}}>
          Close report</button></>
      case 'DISPUTES': return [true,false].map(reopen=><button key={String(reopen)} disabled={!reason.trim()}
        onClick={()=>send('/admin/disputes/'+r.id+'?reopen='+reopen,review)}>{reopen?'Return to review':'Reject claim'}</button>)
      case 'FLAGS': return <button onClick={()=>send('/admin/flags/'+r.id+'/'+r.actor)}>Mark reviewed</button>
    }
  }
  if (overview.error) return <p role="alert">Unable to load platform data. Check administrator access.</p>
  if (!overview.data) return <p role="status">Loading platform data…</p>
  const {metrics,months,categories,jobs}=overview.data
  return <fieldset className="ops" disabled={busy}>
    <Link className="back" to="/dashboard"><ArrowLeft size={16}/>Dashboard</Link>
    <div><div className="eyebrow">Administration</div><h1>Platform overview</h1>
      <Statistics data={metrics}/>
      <p className="hint">Rate uses recovered lost reports. Average hours run from publication to confirmed return. A dash means there is no eligible cohort.</p></div>
    {overview.data.cache && <section className="sheet"><h2>Category cache</h2>
      <p className="hint">Requests since backend startup</p><Statistics data={overview.data.cache}/></section>}
    <div className="feedback">{feedback}</div>
    <section className="sheet">
      <h2>Review queues</h2>
      <div className="actions">{queues.map(q=><button key={q} aria-pressed={queue===q}
        onClick={()=>{choose(q);setPage(0);explain('')}}>{q}</button>)}</div>
      {['DISPUTES','REPORTS'].includes(queue) && <label className="mt-4">Reason for decision
        <input maxLength={160} value={reason} onChange={e=>explain(e.target.value)} placeholder="Keep private evidence out of the audit log"/></label>}
      {rows.error ? <p role="alert">Queue unavailable.</p> : !rows.data ? <p role="status">Loading…</p> :
        <>{!rows.data.length && <p className="mt-4">No entries on this page.</p>}
          {rows.data.map(r=><div key={r.id+':'+r.actor} className="row between">
            <div>{Object.entries(r).map(([k,v])=>v!=null && <small key={k}><b>{k.replaceAll('_',' ')}</b> {String(v)}</small>)}</div>
            <div className="actions">{controls(r)}</div></div>)}
          <Pages page={page} setPage={setPage} length={rows.data.length}/></>}
    </section>
    <div className="breakdown">{([['Reports by category',categories],['Monthly reports · UTC',months],
      ['Processing jobs',jobs]] as const).map(([title,list])=>
      <section key={title} className="sheet"><h2>{title}</h2>
        {!list.length && <p>No data yet.</p>}{list.map(c=><p key={c.name}>{c.name}<strong>{c.total}</strong></p>)}
        {list===categories && <Entry label="New category" action="Add category" max={40}
          save={name=>send('/admin/categories',{name})}/>}</section>)}</div>
  </fieldset>
}
