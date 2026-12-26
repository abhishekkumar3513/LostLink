import { useRef, useState, type FormEvent } from 'react'
import { Link, useNavigate, useParams, useSearchParams } from 'react-router-dom'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { ArrowLeft, ChevronRight, CircleCheck, ShieldCheck } from 'lucide-react'
import { authorized, Failure } from '../session'
import { type Detail, type Page, message, useData } from './data'
import { Preview } from './Photo'
import './claims.css'

type Summary = { id:string; foundId:string; title:string; reviewer:boolean; status:string; reserved:boolean
  version:number; createdAt:string; reportStatus:string }
type Entry = { event:string; actor:string; at:string }
type RecordView = { claim:Summary; details:string; answer:string; proof:boolean; recoveryId?:string
  expiresAt?:string; history:Entry[]; custody:Entry[] }
const label = (s:string) => s.charAt(0)+s.slice(1).toLowerCase().replaceAll('_',' ')
const when = (time:string) => new Date(time).toLocaleString()
const question = 'What hidden mark, contents or distinctive feature can the finder check?'

function problem(error:unknown) {
  if (error instanceof Failure) switch (error.status) {
    case 409: return 'This action is no longer available. Check the current claim and report status.'
    case 410: return 'This code has expired or reached its limit. Ask the claimant to request another.'
    case 422: return 'Incorrect code. Check the latest email before trying again.'
    case 429: return 'Wait at least one minute between codes. Only three codes per hour are available.'
    case 404: return 'This record is unavailable.'
    case 503: return 'The claim service is busy or unavailable. Try again shortly.'
    case 403: return 'You cannot perform this action.'
  }
  return message(error)
}

export function ClaimList() {
  const [query,setQuery] = useSearchParams()
  const page = Number(query.get('page') || 0)
  const recovered = query.get('recovered')==='true'
  const list = useData<Summary[]>('/claims?'+query)
  function go(n:number) {
    const next=new URLSearchParams(query)
    next.set('page',String(n))
    setQuery(next)
  }
  return <>
    <div className="eyebrow">My activity</div>
    <div className="between">
      <h1>{recovered?'Recovery history':query.has('found')?'Claims for this item':'Ownership claims'}</h1>
      <div className="switch">
        <button aria-pressed={!recovered && !query.has('found')} onClick={()=>setQuery({})}>All claims</button>
        <button aria-pressed={recovered} onClick={()=>setQuery({recovered:'true'})}>Recovery history</button>
      </div>
    </div>
    {list.error ? <p role="alert">{problem(list.error)}</p> : !list.data ? <p>Loading claims…</p> :
      list.data.length ? <div className="claim-list">{list.data.map(c=>
        <Link key={c.id} className="sheet between" to={'/claims/'+c.id}>
          <div><small>{c.reviewer?'Incoming':'Submitted by you'} · {when(c.createdAt)}</small>
            <h3>{c.title}</h3><small>Claim {c.id.slice(0,8)}</small></div>
          <div className="between"><strong className="claim-state">{label(c.status)}</strong><ChevronRight/></div>
        </Link>)}</div> :
        <div className="empty sheet"><ShieldCheck size={40}/><h2>{recovered?'No completed returns yet':'No claims here yet'}</h2>
          <p>Open a found report to submit an ownership claim.</p><Link className="back" to="/explore">Explore reports</Link></div>}
    {(page>0 || list.data?.length===20) && <div className="actions">
      <button disabled={!page} onClick={()=>go(page-1)}>Previous</button>
      <button disabled={list.data?.length!==20} onClick={()=>go(page+1)}>Next</button></div>}
  </>
}

export function NewClaim() {
  const {id}=useParams()
  const [query]=useSearchParams()
  const item=useData<Detail>('/items/'+id)
  const lost=useData<Page>('/search?mine=true&kind=LOST')
  const choices=lost.data?.items.filter(r=>r.status==='ACTIVE') ?? []
  const [busy,setBusy]=useState(false)
  const [error,setError]=useState('')
  const key=useRef(crypto.randomUUID())
  const navigate=useNavigate()
  const cache=useQueryClient()
  async function submit(e:FormEvent<HTMLFormElement>) {
    e.preventDefault()
    const fields=new FormData(e.currentTarget)
    const body=new FormData()
    body.append('claim',new Blob([JSON.stringify({details:fields.get('details'),answer:fields.get('answer'),
      lostId:fields.get('lost') || null})],{type:'application/json'}))
    const file=fields.get('proof')
    if (file instanceof File && file.size) body.append('proof',file)
    setBusy(true)
    try {
      const result=await authorized<{claimId:string}>('/items/'+id+'/claims','POST',body,key.current)
      cache.invalidateQueries({refetchType:'none'})
      navigate('/claims/'+result.claimId,{replace:true})
    } catch (err) { setError(problem(err)); setBusy(false) }
  }
  if (item.error) return <p role="alert">{problem(item.error)}</p>
  if (!item.data) return <p>Loading report…</p>
  if (item.data.item.mine || item.data.item.kind!=='FOUND') return <p>Choose a found item reported by another member.</p>
  return <div className="claim-form">
    <Link className="back" to={'/reports/'+id}><ArrowLeft size={16}/>Back to report</Link>
    <h1>Claim this item</h1>
    <form className="sheet" onSubmit={submit} onChange={()=>{key.current=crypto.randomUUID()}}>
      <h2>{item.data.item.title}</h2>
      <p className="hint">Only you and the finder can see your answers and proof. Leave out passwords, full ID numbers and payment details.</p>
      <label>How can you identify the item?<textarea name="details" required minLength={5} maxLength={1200} rows={3}/></label>
      <label>{question}<textarea name="answer" required minLength={3} maxLength={800} rows={3}/></label>
      {choices.length>0 && <label>Link a recent lost report (optional)
        <select name="lost" defaultValue={query.get('lost') || ''}><option value="">No linked report</option>
          {choices.map(r=><option key={r.id} value={r.id}>{r.title}</option>)}</select>
        <small>An unchanged linked report will be marked recovered at handover.</small></label>}
      <label>Receipt or proof photo (optional)<input name="proof" type="file" accept="image/jpeg,image/png"/></label>
      <small>JPEG or PNG up to 5 MB. Cover sensitive information first.</small>
      {error && <p role="alert">{error}</p>}
      <div className="actions"><button disabled={busy} className="primary">{busy?'Submitting…':'Submit claim'}</button></div>
    </form>
  </div>
}

function Timeline({entries,title}:{entries:Entry[];title:string}) {
  return <section className="sheet"><h2>{title}</h2><ol className="claim-events">
    {entries.map((e,i)=><li key={i}><strong>{label(e.event)}</strong><small>{e.actor} · {when(e.at)}</small></li>)}
  </ol></section>
}

function Proof({id}:{id:string}) {
  const data=useQuery({queryKey:['proof',id],queryFn:()=>authorized<Blob>('/claims/'+id+'/proof'),gcTime:0})
  return data.error?<p role="alert">{problem(data.error)}</p>:data.data?
    <Preview blob={data.data} alt="Private ownership proof"/>:<p>Loading proof…</p>
}

export function ClaimPage() {
  const {id}=useParams()
  const path='/claims/'+id
  const cache=useQueryClient()
  const query=useQuery({queryKey:[path],queryFn:()=>authorized<RecordView>(path),gcTime:0,refetchInterval:15000})
  const [busy,setBusy]=useState(false)
  const [error,setError]=useState('')
  const [code,setCode]=useState('')
  const [confirm,setConfirm]=useState('')
  const [show,setShow]=useState(false)
  const data=query.data
  if (query.error) return <p role="alert">{problem(query.error)}</p>
  if (!data) return <p role="status">Loading claim…</p>
  const c=data.claim
  const open=['SUBMITTED','UNDER_REVIEW'].includes(c.status)
  const approved=c.status==='APPROVED'
  const disputed=c.status==='DISPUTED'
  const live=['ACTIVE','RESERVED'].includes(c.reportStatus)
  async function act(action:string) {
    setBusy(true); setError('')
    try {
      await authorized(path+'/actions','POST',{action,version:c.version,code:action==='HANDOVER'?code:null},crypto.randomUUID())
      cache.invalidateQueries({refetchType:'none'})
    } catch (err) { setError(problem(err)) }
    finally { setCode(''); setConfirm(''); await query.refetch(); setBusy(false) }
  }
  function button(action:string,text:string,primary=false) {
    return <button className={primary?'primary':''} disabled={busy}
      onClick={()=>action==='REVIEW' || action==='RESEND' ? act(action) : setConfirm(action)}>{text}</button>
  }
  return <>
    <Link to="/claims" className="back"><ArrowLeft size={16}/>All claims</Link>
    <div className="between mt-4"><div><div className="eyebrow">{c.reviewer?'Incoming claim':'My claim'} · {c.id.slice(0,8)}</div>
      <h1>{c.title}</h1></div><strong className="claim-state">{label(c.status)}</strong></div>
    <Link className="back" to={'/messages/'+c.id}>Open private conversation</Link>
    <div className="claim-grid">
      <div>
        {data.recoveryId && <div className="sheet returned"><CircleCheck/><h2>Item returned</h2>
          <p>Recovery reference</p><small>{data.recoveryId}</small></div>}
        <section className="sheet">
          <h2>Private verification</h2>
          {c.reviewer && <Link className="back" to={'/reports/'+c.foundId}>Compare with your private notes</Link>}
          <h3>Identifying details</h3><p>{data.details}</p><h3>{question}</h3><p>{data.answer}</p>
          {data.proof && <><button onClick={()=>setShow(!show)}>{show?'Hide proof':'View private proof'}</button>
            {show && <Proof id={c.id}/>}</>}
        </section>
        {live && c.status!=='WITHDRAWN' && <section className="sheet">
          <h2>{approved?'Confirm handover':'Next steps'}</h2>
          {approved && <p>{c.reviewer?'Enter the claimant’s latest code only when returning the item.':'Check your email. Share the code only when collecting your item.'}
            {data.expiresAt && ' Code expiry · '+when(data.expiresAt)}</p>}
          {disputed && <p>Handover is paused. The finder can reopen review or reject this claim.</p>}
          {open && <p>{c.reviewer?'Check the private answers and proof before deciding. Approval reserves this item for one claimant.':'The finder will review your answers.'}</p>}
          {c.status==='REJECTED' && <p>The finder declined this claim.</p>}
          {approved && c.reviewer && <form onSubmit={e=>{e.preventDefault();act('HANDOVER')}}>
            <label>Handover code<input required value={code} onChange={e=>setCode(e.target.value)} inputMode="numeric"
              type="password" autoComplete="off" pattern="[0-9]{8}" maxLength={8}/></label>
            <button className="primary mt-4" disabled={busy}>Confirm return</button>
          </form>}
          <div className="actions">
          {confirm ? <><p>Confirm {label(confirm).toLowerCase()}?</p>
            <button disabled={busy} onClick={()=>setConfirm('')}>Cancel</button>
            <button className="primary" disabled={busy} onClick={()=>act(confirm)}>Confirm {label(confirm).toLowerCase()}</button></> :
          c.reviewer ? <>
            {c.status==='SUBMITTED' && button('REVIEW','Start review',true)}
            {c.status==='UNDER_REVIEW' && c.reportStatus==='ACTIVE' && button('APPROVE','Approve claim',true)}
            {disputed && button('REOPEN','Reopen review',true)}
            {(open || disputed || approved) && button('REJECT','Reject claim')}
          </> : <>
            {approved && button('RESEND','Send new code',true)}
            {(approved || c.status==='REJECTED') && button('DISPUTE','Dispute decision')}
            {(open || approved || disputed) && button('WITHDRAW','Withdraw claim')}
          </>}
          </div>
        </section>}
        {error && <p role="alert">{error}</p>}
      </div>
      <aside><Timeline entries={data.history} title="Claim history"/>
        {data.custody.length>0 && <Timeline entries={data.custody} title="Chain of custody"/>}</aside>
    </div>
  </>
}
