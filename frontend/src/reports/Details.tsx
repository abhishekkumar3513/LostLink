import { DeskLink } from './Organizations'
import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { ArrowLeft, CalendarDays, LockKeyhole, MapPin, Package, Pencil, ScanSearch } from 'lucide-react'
import { authorized } from '../session'
import { type Detail, message, useData } from './data'
import { Photo } from './Photo'
import { AreaMap } from './AreaMap'
import Editor from './Editor'
import { Expiry } from './Communication'

export default function Details({ editing = false }: { editing?: boolean }) {
  const { id } = useParams()
  const path = '/items/' + id
  const query = useData<Detail>(path)
  const client = useQueryClient()
  const [selected, setSelected] = useState(0)
  const [confirm, setConfirm] = useState('')
  const update = useMutation({
    mutationFn: () => authorized<Detail>(path + '/status', 'POST', { status: confirm, version: query.data?.item.version }),
    onSuccess: data => {
      client.invalidateQueries({ refetchType: 'none' })
      client.setQueryData([path], data)
      setConfirm('')
    }
  })
  if (query.error) return <p role="alert">{message(query.error)}</p>
  if (!query.data) return <p role="status">Loading report…</p>
  const { item, privateDetails } = query.data
  const atDesk = ['REQUESTED','RECEIVED'].includes(query.data.intake || '')
  if (editing && !atDesk) return <Editor key={item.id} initial={query.data}/>
  return <>
    <Link className="back" to={item.mine ? '/reports' : '/explore'}><ArrowLeft size={16}/>{item.mine ? 'My reports' : 'Explore reports'}</Link>
    <div className="detail-grid">
      <div>
        <div className="gallery">{item.photos.length
          ? <Photo id={item.photos[selected] ?? item.photos[0]} alt={item.title}/>
          : <><Package size={56}/><p>No photo attached</p></>}</div>
        {item.photos.length > 1 && <div className="thumbs">{item.photos.map((id,index) =>
          <button key={id} aria-pressed={selected === index} onClick={() => setSelected(index)}>
            <Photo id={id} alt={'Photo ' + (index + 1)}/></button>)}</div>}
      </div>
      <div className="sheet">
        <div className="between"><span className={'type ' + item.kind}>{item.kind}</span><strong>{item.status}</strong></div>
        <h1>{item.title}</h1>
        {item.kind === 'FOUND' && (item.mine ?
          <Link className="back mb-4" to={'/claims?found='+id}>Review claims and returns</Link> :
          <Link className="primary teal mb-4" to={'/claims/new/'+id}>Claim this item</Link>)}
        {item.mine && item.status === 'ACTIVE' && <Link className="primary teal mb-4" to={'/reports/' + item.id + '/matches'}>
          <ScanSearch size={17}/>View potential matches</Link>}
        <p className="whitespace-pre-wrap">{item.description}</p>
        <dl>{Object.entries({ Category: item.category, Subcategory: item.subcategory, Brand: item.brand, Model: item.model,
          Colour: item.colour, Attributes: item.attributes }).map(([key,value]) => value &&
            <div key={key}><dt>{key}</dt><dd>{value}</dd></div>)}</dl>
        <p><CalendarDays size={17}/>{new Date(item.occurredAt).toLocaleString()}</p>
        <p><MapPin size={17}/>{item.area} · approximate</p>
        <AreaMap center={item}/>
        {item.mine && <>
          <div className="private p-4 rounded-xl mt-5"><strong><LockKeyhole size={15}/>Private identifying details</strong>
            <p className="whitespace-pre-wrap">{privateDetails || 'No private note added.'}</p></div>
          {item.status==='ACTIVE' && <DeskLink detail={query.data}/>}
          {!atDesk && item.status==='ACTIVE' && <Expiry id={item.id}/>}
          {!atDesk && item.status === 'ACTIVE' && <div className="actions">
            {confirm ? <div role="group" aria-label="Confirm status change">
              <p>This will hide your report from other members. You cannot reopen it.</p>
              <div className="actions"><button onClick={() => setConfirm('')}>Cancel</button>
                <button className="danger" disabled={update.isPending} onClick={() => update.mutate()}>
                  Confirm {confirm === 'CLOSED' ? 'close' : 'withdrawal'}</button></div>
            </div> : <>
              <Link className="primary" to={'/reports/' + id + '/edit'}><Pencil size={15}/>Edit report</Link>
              <button onClick={() => setConfirm('CLOSED')}>Close</button>
              <button className="danger" onClick={() => setConfirm('WITHDRAWN')}>Withdraw</button>
            </>}
            {update.error && <p role="alert">{message(update.error)}</p>}
          </div>}
        </>}
      </div>
    </div>
  </>
}
