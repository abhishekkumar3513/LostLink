import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { Building2, ArrowLeft } from 'lucide-react'
import type { Profile } from '../session'
import { type Detail, message, useData } from './data'
import { Entry, Pages, Statistics, useAction, type Metrics } from './Operations'

type Desk = { id:string; org:string; name:string; organization:string }
type Org = { id:string; name:string; state:string; accepted:boolean; role:string }
type Directory = { mine:Org[]; desks:Desk[] }
type Board = {
  metrics:Metrics; sharing:boolean
  members:{member:string; display_name:string; role:string; accepted:boolean}[]
  reports:{id:string; kind:string; title:string; status:string; name:string; intake:string; version:number}[]
}
const root = '/organizations'

export function OrganizationFilter({value}:{value:string}) {
  const directory = useData<Directory>(root)
  const options = new Map(directory.data?.desks.map(d=>[d.org,d.organization]))
  return <label>Organization<select key={options.size} name="organization" defaultValue={value}>
    <option value="">All organizations</option>
    {Array.from(options).map(([id,name])=><option key={id} value={id}>{name}</option>)}</select></label>
}

export function DeskLink({detail}:{detail:Detail}) {
  const directory = useData<Directory>(root)
  const [selected,select] = useState('')
  const {send,feedback,busy} = useAction()
  const {item,org,desk,intake} = detail
  const target = directory.data?.desks.find(d=>d.id===(desk || selected))
  const path = root+'/'+(org || target?.org)+'/reports/'+item.id
  if (directory.error) return <p role="alert">Could not load collection desks.</p>
  if (!directory.data || (!org && !directory.data.desks.length)) return null
  return <div className="ops mt-5">
    {org ? <div><strong>{target ? target.organization+' · '+target.name : 'Collection desk'}</strong>
      <p>{intake}</p>
      {['REQUESTED','RECEIVED'].includes(intake || '') && <p>Editing, expiry and claim approval pause until release or cancellation.</p>}
      {['REQUESTED','LINKED'].includes(intake || '') &&
        <button disabled={busy} onClick={()=>send(path,{step:'CANCEL',version:item.version},'PATCH')}>Cancel desk link</button>}</div> :
      <><label>Collection desk<select value={selected} onChange={e=>select(e.target.value)}>
        <option value="">Choose a desk</option>{directory.data.desks.map(d=>
          <option key={d.id} value={d.id}>{d.organization} · {d.name}</option>)}</select></label>
        <small>Your report stays public. The desk can track its status. Private notes stay with you.</small>
        <button disabled={busy || !target} onClick={()=>send(path,{desk:selected,version:item.version})}>
          {item.kind==='FOUND'?'Request desk transfer':'Link lost report'}</button></>}
    {feedback}
  </div>
}

export function Organizations({profile}:{profile:Profile}) {
  const {id} = useParams()
  const query = useData<Directory>(root)
  const {send,busy,feedback} = useAction()
  if (query.error) return <p role="alert">{message(query.error)}</p>
  if (!query.data) return <p role="status">Loading organizations…</p>
  const {mine,desks} = query.data
  const org = mine.find(o=>o.id===id)
  return <div className="ops">
    <Link className="back" to={id?root:'/dashboard'}><ArrowLeft size={16}/>{id?'Organizations':'Dashboard'}</Link>
    {id ? org?.accepted && org.state==='APPROVED' ?
      <Inventory key={id} org={org} profile={profile} desks={desks.filter(d=>d.org===id)}/> :
      <p role="alert">This workspace is unavailable.</p> :
      <fieldset disabled={busy} className="ops">
        <div><div className="eyebrow">Collection network</div><h1>Organizations</h1>
          <p>Manage lost property with your team. To send an item to a desk, open your active report.</p></div>
        <section className="sheet"><h2>My teams</h2>
          {!mine.length && <p>No memberships or invitations yet.</p>}
          {mine.map(o=><div className="row between" key={o.id}>
            <div><strong><Building2 size={18}/>{o.name}</strong><small>{o.state} · {o.role}</small></div>
            {o.state==='APPROVED' && (o.accepted ? <Link className="primary" to={root+'/'+o.id}>Open inventory</Link> :
              <div className="actions">{['ACCEPT','DECLINE'].map(action=>
                <button key={action} onClick={()=>send(root+'/'+o.id+'/members/'+profile.id,{action},'PATCH')}>{action}</button>)}</div>)}
          </div>)}</section>
        <section className="sheet"><h2>Register an organization</h2>
          <Entry label="Organization name" action="Request approval" save={name=>send(root,{name})}/>
          <small>A platform administrator reviews each application before you can invite staff or add desks.</small>{feedback}</section>
      </fieldset>}
  </div>
}

function Inventory({org,desks,profile}:{org:Org;desks:Desk[];profile:Profile}) {
  const [page,setPage] = useState(0)
  const base = root+'/'+org.id
  const query = useData<Board>(base+'?page='+page)
  const {send,feedback,busy} = useAction()
  const admin = org.role==='ADMIN'
  if (query.error) return <p role="alert">Inventory unavailable. Check your membership.</p>
  if (!query.data) return <p role="status">Loading inventory…</p>
  const {metrics,reports,members,sharing} = query.data
  return <fieldset className="ops" disabled={busy}>
    <div><div className="eyebrow">Organization · {org.role}</div><h1>{org.name}</h1>
      <Statistics data={metrics}/></div>
    <div className="feedback">{feedback}</div>
    <section className="sheet"><h2>Inventory & reports</h2>
      <p className="hint">Confirm receipt only with the item in hand. Release it back to the finder before claim approval.</p>
      {!reports.length && <p>No reports on this page.</p>}
      {reports.map(r=><div key={r.id} className="between row">
        <div>{r.status==='ACTIVE'?<Link className="back" to={'/reports/'+r.id}>{r.title}</Link>:r.title}
          <small>{r.name} · {r.kind} · {r.intake} · {r.status}</small></div>
        <div className="actions">{r.status==='ACTIVE' && (r.intake==='REQUESTED'?['RECEIVE','DECLINE']:
          r.intake==='RECEIVED'?['RELEASE']:r.intake==='LINKED'?['DECLINE']:[]).map(step=>
          <button key={step} onClick={()=>send(base+'/reports/'+r.id,{step,version:r.version},'PATCH')}>{step}</button>)}</div>
      </div>)}
      <Pages page={page} length={reports.length} setPage={setPage}/></section>
    <section className="sheet"><h2>Collection desks</h2>
      {desks.map(d=><p key={d.id}>{d.name}</p>)}
      {admin && <Entry label="Public desk name and location" action="Add desk" save={name=>send(base+'/desks',{name})}/>}
      <h3>Cross-organization matching · {sharing?'On':'Off'}</h3>
      <p className="hint">Both teams must opt in. This setting affects recommendations between organizations. Public search stays open.</p>
      {admin && <button onClick={()=>send(base+'/sharing',{enabled:!sharing},'PATCH')}>{sharing?'Disable':'Enable'} sharing</button>}</section>
    <section className="sheet"><h2>Team members</h2>
      {admin && <Entry email label="Verified member email" action="Invite staff" save={email=>send(base+'/members',{email})}/>}
      {members.map(m=><div className="row between" key={m.member}>
        <div>{m.display_name}<small>{m.role} · {m.accepted?'Active':'Invited'}</small><small>{m.member}</small></div>
        {admin && m.member!==profile.id && <div className="actions">
          {(m.accepted?[m.role==='ADMIN'?'DEMOTE':'PROMOTE','REMOVE']:['REMOVE']).map(action=>
            <button key={action} onClick={()=>send(base+'/members/'+m.member,{action},'PATCH')}>{action}</button>)}</div>}
      </div>)}</section>
  </fieldset>
}
