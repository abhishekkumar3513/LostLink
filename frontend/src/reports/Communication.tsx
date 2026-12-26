import { createContext, useContext, useEffect, useRef, useState, type ReactNode } from 'react'
import { Client } from '@stomp/stompjs'
import { Link, NavLink, useNavigate, useParams } from 'react-router-dom'
import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Bell, CheckCheck, ChevronLeft, ChevronRight, MessageCircle, Send, ShieldCheck } from 'lucide-react'
import { authorized, Failure, socketCredentials } from '../session'
import { message, useData } from './data'
import './communication.css'

type Room = {id:string; title:string; peer:string; finder:boolean; status:string; blocked:boolean; blockedByMe:boolean; unread:number}
type Line = {id:number; mine:boolean; body:string; sentAt:string; readAt?:string}
type Notice = {id:number; kind:string; target:string; at:string; unread:boolean}
type Preferences = {matches:boolean; claims:boolean; messages:boolean; reminders:boolean}
const socketContext=createContext<Client|null>(null)
const when=(date:string)=>new Date(date).toLocaleString()
const communication=(path:unknown)=>typeof path==='string' && /^\/(conversations|notifications)/.test(path)
const issues=(error:unknown)=>error instanceof Failure && error.status===429 ? 'Please wait before sending another message.' : message(error)

export function Realtime({children}:{children:ReactNode}) {
  const cache=useQueryClient()
  const [connected,setConnected]=useState<Client|null>(null)
  const [toast,setToast]=useState(false)
  useEffect(()=>{
    let timer:number|undefined
    const refresh=()=>cache.invalidateQueries({predicate:q=>communication(q.queryKey[0])})
    const client=new Client({
      brokerURL:(location.protocol==='https:'?'wss://':'ws://')+location.host+'/ws',
      reconnectDelay:4000, connectionTimeout:10000, heartbeatIncoming:0,
      beforeConnect:async ()=>{
        try {client.connectHeaders=await socketCredentials()}
        catch {void client.deactivate()}
      },
      onConnect:()=>{
        client.subscribe('/user/queue/inbox',frame=>{
          void refresh()
          if (frame.body==='NOTICE') {
            setToast(true)
            clearTimeout(timer)
            timer=window.setTimeout(()=>setToast(false),4000)
          }
        })
        setConnected(client)
        void refresh()
      },
      onWebSocketClose:()=>setConnected(null)
    })
    client.activate()
    const renewal=window.setInterval(()=>{
      void client.deactivate().then(()=>{if (alive) client.activate()})
    },8*60*1000)
    let alive=true
    return ()=>{alive=false;clearInterval(renewal);clearTimeout(timer);void client.deactivate()}
  },[cache])
  return <socketContext.Provider value={connected}>{children}
    {toast && <Link className="notice-toast" to="/notifications" role="status"><Bell size={17}/>New notification</Link>}
  </socketContext.Provider>
}

export function InboxLinks() {
  const counts=useQuery({queryKey:['/notifications/counts'],refetchInterval:30000,
    queryFn:()=>authorized<{alerts:number;messages:number}>('/notifications/counts')})
  return <div className="inbox-links">
    <NavLink aria-label="Messages" title="Messages" to="/messages"><MessageCircle size={21}/>
      {!!counts.data?.messages && <b>{counts.data.messages}</b>}</NavLink>
    <NavLink aria-label="Notifications" title="Notifications" to="/notifications"><Bell size={21}/>
      {!!counts.data?.alerts && <b>{counts.data.alerts}</b>}</NavLink></div>
}

export function Messages() {
  const {id}=useParams()
  const [page,setPage]=useState(0)
  const rooms=useData<Room[]>('/conversations?page='+page)
  return <>
    <div className="eyebrow">Private conversations</div><h1>Messages</h1>
    <div className={'inbox-grid '+(id?'with-room':'')}>
      <aside className="sheet room-list">
        <h2>Claim conversations</h2>
        {rooms.error?<p role="alert">{issues(rooms.error)}</p>:!rooms.data?<p>Loading…</p>:
          rooms.data.length===0?<p>No conversations on this page.</p>:rooms.data.map(room=>
            <NavLink key={room.id} to={'/messages/'+room.id}>
              <div className="between"><strong>{room.peer}</strong>
                {!!room.unread && !room.blocked && <b>{room.unread} new</b>}</div>
              <span>{room.title}</span><small>{room.finder?'Incoming claim':'Your claim'} · {room.id.slice(0,8)}</small>
            </NavLink>)}
        {(page>0 || rooms.data?.length===20) && <div className="actions">
          <button disabled={!page} onClick={()=>setPage(page-1)}>Previous</button>
          <button disabled={rooms.data?.length!==20} onClick={()=>setPage(page+1)}>Next</button></div>}
      </aside>
      {id?<Thread key={id} id={id}/>:<section className="sheet empty thread-empty"><MessageCircle size={40}/>
        <h2>Choose a conversation</h2><p>Each claim has a private conversation between the finder and claimant.</p>
        <Link className="back" to="/claims">View claims <ChevronRight size={16}/></Link></section>}
    </div>
  </>
}

function Thread({id}:{id:string}) {
  const path='/conversations/'+id
  const client=useContext(socketContext)
  const cache=useQueryClient()
  const room=useData<Room>(path)
  const [text,setText]=useState('')
  const [flag,setFlag]=useState(false)
  const [reason,setReason]=useState('')
  const [reported,setReported]=useState(false)
  const draft=useRef(crypto.randomUUID())
  const scroll=useRef<HTMLDivElement>(null)
  const [visible,setVisible]=useState(!document.hidden)
  const chat=useInfiniteQuery({queryKey:[path+'/messages'],initialPageParam:'',
    queryFn:({pageParam})=>authorized<Line[]>(path+'/messages'+pageParam),
    getNextPageParam:page=>page.length===40?'?before='+page[39].id:undefined,
    refetchInterval:client?30000:5000,gcTime:0})
  const lines=chat.data?.pages.flat().reverse() ?? []
  const newest=lines.at(-1)?.id
  const r=room.data
  const refresh=()=>cache.invalidateQueries({predicate:q=>communication(q.queryKey[0])})
  const command=useMutation({
    mutationFn:({action,body}:{action:string;body:object})=>authorized(path+'/'+action,'POST',body),
    onSuccess:(_,variables)=>{
      if (variables.action==='messages') {setText('');draft.current=crypto.randomUUID()}
      if (variables.action==='report') {setReported(true);setFlag(false);setReason('')}
      void refresh()
    }
  })
  useEffect(()=>{
    const changed=()=>setVisible(!document.hidden)
    document.addEventListener('visibilitychange',changed)
    return ()=>document.removeEventListener('visibilitychange',changed)
  },[])
  useEffect(()=>{
    if (!client?.connected || !r || r.blocked) return
    const sub=client.subscribe('/user/queue/chat/'+id,()=>void cache.invalidateQueries({queryKey:[path+'/messages']}))
    return ()=>{if(client.connected) sub.unsubscribe()}
  },[client,id,path,cache,r?.blocked])
  useEffect(()=>{
    if (scroll.current) scroll.current.scrollTop=scroll.current.scrollHeight
  },[newest])
  useEffect(()=>{
    if (r && !r.blocked && r.unread && visible && newest && lines.some(l=>!l.mine && !l.readAt))
      void authorized(path+'/read','POST',{through:newest}).then(refresh).catch(()=>{})
  },[visible,r?.blocked,r?.unread,newest,path])
  if (room.error || chat.error) return <p role="alert">{issues(room.error||chat.error)}</p>
  if (!r) return <p>Opening conversation…</p>
  const closed=['REJECTED','COMPLETED','WITHDRAWN'].includes(r.status)
  return <section className="sheet thread">
    <Link to="/messages" className="back thread-back"><ChevronLeft size={16}/>Conversations</Link>
    <div className="between"><h2>{r.peer}</h2><small className="connection">{client?'Live':'Reconnecting'}</small></div>
    <Link className="back" to={'/claims/'+id}>{r.title} · View claim</Link>
    <div className="thread-controls">
      <button disabled={command.isPending} onClick={()=>command.mutate({action:'block',body:{blocked:!r.blockedByMe}})}>
        {r.blockedByMe?'Unblock user':'Block user'}</button>
      <button disabled={reported} onClick={()=>setFlag(!flag)}>{reported?'Report recorded':'Report conversation'}</button>
    </div>
    {flag && <form onSubmit={e=>{e.preventDefault();command.mutate({action:'report',body:{reason}})}}>
      <label>Reason for reporting<textarea required minLength={3} maxLength={500} value={reason} onChange={e=>setReason(e.target.value)}/></label>
      <button disabled={command.isPending}>Submit report</button></form>}
    <div ref={scroll} role="log" aria-label="Message history" className="thread-log">
      {chat.hasNextPage && <button disabled={chat.isFetching} onClick={()=>chat.fetchNextPage()}>Earlier messages</button>}
      {chat.isPending ? <p>Loading history…</p>:!lines.length && <p className="hint">No messages yet.</p>}
      {lines.map(line=><div key={line.id} className={line.mine?'bubble own':'bubble'}>
        <p>{line.body}</p><small>{when(line.sentAt)}{line.mine && (line.readAt?' · Read':' · Sent')}</small></div>)}
    </div>
    {r.blocked || closed ? <p role="status">{r.blocked?'Messaging unavailable while blocked or suspended.':'This claim is closed. History is read-only.'}</p>:
      <form onSubmit={e=>{e.preventDefault();if(text.trim())command.mutate({action:'messages',body:{body:text,clientId:draft.current}})}}>
        <div className="composer"><textarea aria-label="Message" placeholder="Write a message…" maxLength={2000}
          disabled={command.isPending} rows={2} value={text} onChange={e=>{draft.current=crypto.randomUUID();setText(e.target.value)}}/>
          <button className="primary" aria-label="Send message" disabled={!text.trim() || command.isPending}><Send size={18}/></button></div>
        <small>Keep codes, passwords and ownership proof out of chat.</small></form>}
    {command.error && <p role="alert">{issues(command.error)}</p>}
  </section>
}

const labels:Record<string,string>={MATCH:'Potential match detected',SUBMITTED:'New ownership claim',
  UNDER_REVIEW:'Claim under review',APPROVED:'Claim approved',REJECTED:'Claim rejected',DISPUTED:'Claim disputed',
  WITHDRAWN:'Claim withdrawn',CODE_SENT:'Handover code requested',COMPLETED:'Recovery completed',MESSAGE:'New private message',
  EXPIRING:'Your report expires within a day',EXPIRED:'Your report has expired'}

function destination(item:Notice) {
  if (item.kind==='MATCH') return '/reports/'+item.target+'/matches'
  if (item.kind==='MESSAGE') return '/messages/'+item.target
  if (item.kind.startsWith('EXPIR')) return '/reports/'+item.target
  return '/claims/'+item.target
}

export function Notifications() {
  const cache=useQueryClient()
  const navigate=useNavigate()
  const feed=useInfiniteQuery({queryKey:['/notifications'],initialPageParam:'',
    queryFn:({pageParam})=>authorized<Notice[]>('/notifications'+pageParam),
    getNextPageParam:page=>page.length===30?'?before='+page[29].id:undefined,refetchInterval:30000})
  const items=feed.data?.pages.flat() ?? []
  const prefs=useData<Preferences>('/notifications/preferences')
  const save=useMutation({mutationFn:(p:Preferences)=>authorized<Preferences>('/notifications/preferences','POST',p),
    onSuccess:p=>cache.setQueryData(['/notifications/preferences'],p)})
  const mark=useMutation({mutationFn:(item?:Notice)=>authorized('/notifications/'+(item?item.id+'/read':'read-all'),'POST'),
    onSuccess:(_,item)=>{
      void cache.invalidateQueries({predicate:q=>communication(q.queryKey[0])})
      if (item) navigate(destination(item))
    }})
  const options={matches:'Potential matches',claims:'Claims and returns',messages:'New messages',reminders:'Expiry reminders'}
  return <>
    <div className="eyebrow">My activity</div><h1>Notifications</h1>
    <div className="inbox-grid alerts">
      <section className="sheet"><div className="between"><h2>Recent activity</h2>
        <button disabled={mark.isPending} onClick={()=>mark.mutate(undefined)}><CheckCheck size={16}/>Mark all read</button></div>
        {feed.error || mark.error ? <p role="alert">{issues(feed.error||mark.error)}</p>:feed.isPending?<p>Loading…</p>:
          !items.length?<p className="hint">You’re all caught up.</p>:items.map(item=>
          <button className={'notice-row '+(item.unread?'unread':'')} key={item.id} onClick={()=>mark.mutate(item)}>
            <span><strong>{labels[item.kind]}</strong><small>{when(item.at)} · {item.target.slice(0,8)}</small></span>
            {item.unread && <b>New</b>}<ChevronRight size={17}/></button>)}
        {feed.hasNextPage && <button onClick={()=>feed.fetchNextPage()}>Earlier notifications</button>}
      </section>
      <aside className="sheet"><h2>Email preferences</h2><p className="hint">Choose what arrives by email. In-app updates stay available.</p>
        {prefs.data && (Object.keys(options) as (keyof Preferences)[]).map(key=>
          <label key={key} className="check"><input type="checkbox" checked={(save.isPending?save.variables:prefs.data!)[key]} disabled={save.isPending}
            onChange={e=>save.mutate({...prefs.data!,[key]:e.target.checked})}/>{options[key]}</label>)}
        <p className="hint mt-5"><ShieldCheck size={16}/>Account and collection codes are always sent.</p>
        {(prefs.error || save.error) && <p role="alert">{issues(prefs.error||save.error)}</p>}
        {save.isSuccess && <p role="status">Preferences saved</p>}
      </aside>
    </div>
  </>
}

export function Expiry({id}:{id:string}) {
  const path='/items/'+id+'/expiry'
  const current=useData<{at:string|null}>(path)
  const cache=useQueryClient()
  const change=useMutation({mutationFn:(days:number)=>authorized(path,'POST',{days}),
    onSuccess:data=>cache.setQueryData([path],data)})
  return <details className="mt-5"><summary>Automatic closure · {current.data?.at?when(current.data.at):'Off'}</summary>
    <p>Active reports close on the chosen date. Open claims are then rejected. You’ll receive a reminder within the last day.</p>
    <div className="actions">{[7,30,90,0].map(d=><button key={d} disabled={change.isPending}
      onClick={()=>change.mutate(d)}>{d?d+' days':'Turn off'}</button>)}</div>
    {(current.error || change.error) && <p role="alert">{issues(current.error||change.error)}</p>}</details>
}
