import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Link, useParams } from 'react-router-dom'
import { ArrowLeft, ArrowUpRight, Check, Clock, MapPin, Package, RefreshCw, ScanSearch } from 'lucide-react'
import { authorized } from '../session'
import { type Item, message } from './data'
import { Photo } from './Photo'
import './matches.css'

const labels = { image: 'Photos', text: 'Description', location: 'Location', attributes: 'Attributes', time: 'Time' }
type Signal = keyof typeof labels
type Evidence = {
  score: number
  components: Record<Signal, number | null>
  weights: Record<Signal, number>
  reasons: string[]
}
type Pair = { rank: number; item: Item; evidence: Evidence }
type Result = { source: Item; state: 'PENDING' | 'READY' | 'UNAVAILABLE'; matches: Pair[]; threshold: number
  job: {state: string; attempt: number; failure: string | null} }
const percent = (value: number) => Math.round(value * 100) + '%'

function CompareItem({ item, mine }: { item: Item; mine?: boolean }) {
  const [selected, setSelected] = useState(0)
  return <div className="compare-item">
    <div className="gallery">
      {item.photos.length ? <Photo id={item.photos[selected] ?? item.photos[0]} alt={item.title}/> :
        <><Package size={34}/><small>No photo attached</small></>}
      <span className={'type ' + item.kind}>{item.kind}</span>
    </div>
    {item.photos.length > 1 && <div className="thumbs">{item.photos.map((id,i) =>
      <button key={id} aria-pressed={i === selected} onClick={() => setSelected(i)}>
        <Photo id={id} alt={'Photo ' + (i+1)}/></button>)}</div>}
    <small>{mine ? 'Your report' : 'Potential match'}</small>
    <h3><Link to={'/reports/' + item.id}>{item.title} <ArrowUpRight size={16}/></Link></h3>
    <p><MapPin size={15}/>{item.area}</p>
    <p><Clock size={15}/>{new Date(item.occurredAt).toLocaleString()}</p>
    <p className="specs">{[item.category,item.subcategory,item.brand,item.model,item.colour].filter(Boolean).join(' · ')}</p>
    {item.attributes && <p>{item.attributes}</p>}
    <p>{item.description}</p>
  </div>
}

export function Breakdown({ evidence }: { evidence: Evidence }) {
  return <section className="breakdown">
    <div className="between"><h2>Similarity</h2><strong>{percent(evidence.score)}</strong></div>
    <p className="hint">A ranking score. Ownership still needs verification.</p>
    {(Object.keys(labels) as Signal[]).map(key => {
      const value = evidence.components[key]
      return <div className="signal" key={key}>
        <div className="between"><span>{labels[key]}</span><b>{value === null ? 'Unavailable' : percent(value)}</b></div>
        {value !== null && <>
          <progress aria-label={labels[key]} value={value} max={1}/>
          <small>{percent(evidence.weights[key])} of the weighted score</small>
        </>}
      </div>
    })}
    <h3>Why this report?</h3>
    {evidence.reasons.map(reason => <p key={reason}><Check size={16}/>{reason}</p>)}
  </section>
}

function Feedback({source,item}:{source:Item;item:Item}) {
  const vote=useMutation({
    mutationFn:(confirmed:boolean)=>authorized('/items/'+source.id+'/matches/'+item.id+'/feedback','POST',
      {version:source.version,candidateVersion:item.version,confirmed})
  })
  return <div className="sheet mt-4">
    <h3>Is this the same item?</h3>
    <p className="hint">Optional feedback helps evaluate ranking. It does not change claim or return decisions.</p>
    <div className="actions">{[true,false].map(value=><button key={String(value)}
      aria-pressed={vote.isSuccess && vote.variables===value} disabled={vote.isPending}
      onClick={()=>vote.mutate(value)}>{value?'Same item':'Different item'}</button>)}</div>
    {vote.isSuccess && <p role="status">Saved · {vote.variables?'Same item':'Different item'}</p>}
    {vote.error && <p role="alert">Feedback unavailable. Refresh the comparison and try again.</p>}
  </div>
}

export default function Matches() {
  const { id } = useParams()
  const path = '/items/' + id + '/matches'
  const [choice, setChoice] = useState('')
  const client = useQueryClient()
  const results = useQuery({
    queryKey: [path], queryFn: () => authorized<Result>(path),
    refetchInterval: query => query.state.data?.state === 'PENDING' ? 5000 : 30000
  })
  const refresh = useMutation({
    mutationFn: () => authorized<void>(path + '/refresh', 'POST'),
    onSuccess: () => client.invalidateQueries({ queryKey: [path] })
  })
  const data = results.data
  const current = data?.matches.find(pair => pair.item.id === choice) ?? data?.matches[0]
  return <>
    <Link className="back" to={'/reports/' + id}><ArrowLeft size={16}/>Back to report</Link>
    <div className="between mt-5"><h1>Potential matches</h1>
      {data && <button disabled={refresh.isPending || data.state === 'PENDING'} onClick={() => refresh.mutate()}>
        <RefreshCw size={16} className={refresh.isPending ? 'animate-spin' : ''}/>
        {refresh.isPending ? 'Checking…' : 'Refresh matches'}
      </button>}
    </div>
    {results.isPending && <p role="status">Loading comparisons…</p>}
    {data && data.state === 'PENDING' && <p role="status">{
      data.job.state === 'RETRY' ? 'Retry scheduled' : data.job.state === 'SENT' ? 'Processing report' : 'Queued for matching'
    } · Attempt {data.job.attempt} of 4</p>}
    {data?.job.state === 'FAILED' && <p role="alert">Processing failed after four attempts. Refresh to start a new job.</p>}
    {results.error && <p role="alert">{message(results.error)}</p>}
    {refresh.error && <p role="alert">Couldn’t refresh matches. Check model readiness and try again.</p>}
    {data && !results.error && (current ? <>
      <p className="hint">Ranked for {data.source.title} · {data.matches.length} {data.matches.length === 1 ? 'suggestion' : 'suggestions'}</p>
      <div className="match-picks">{data.matches.map(pair =>
        <button key={pair.item.id} aria-pressed={pair.item.id === current.item.id} onClick={() => setChoice(pair.item.id)}>
          #{pair.rank} {pair.item.title} <strong>{percent(pair.evidence.score)}</strong>
        </button>)}</div>
      <div className="comparisons">
        <div className="sheet pair-view">
          <CompareItem item={data.source} mine/>
          <CompareItem key={current.item.id} item={current.item}/>
        </div>
        <div className="sheet"><Breakdown evidence={current.evidence}/></div>
      </div>
      <Feedback key={[data.source.id,data.source.version,current.item.id,current.item.version].join(':')} source={data.source} item={current.item}/>
      {data.source.kind==='LOST' && <Link className="primary teal mt-4"
        to={'/claims/new/'+current.item.id+'?lost='+data.source.id}>Claim this item</Link>}
    </> : <div className="sheet empty" role="status">
      <ScanSearch size={42}/>
      {data.state === 'PENDING' ? <><h2>Preparing your comparison</h2><p>This page will check again automatically.</p></> :
        data.state === 'UNAVAILABLE' ? <><h2>Matching unavailable</h2><p>Your report is saved. Check the ML service and refresh later.</p></> :
        <><h2>No suggestions yet</h2><p>No eligible report meets the {percent(data.threshold)} similarity threshold. New reports may change this.</p></>}
      <Link className="back" to="/explore">Explore reports <ArrowUpRight size={16}/></Link>
    </div>)}
  </>
}
