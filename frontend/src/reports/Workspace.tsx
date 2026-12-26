import RouteSearch from './RouteSearch'
import { Organizations, OrganizationFilter } from './Organizations'
import { Admin } from './Admin'
import { useState, type FormEvent } from 'react'
import { Link, NavLink, Route, Routes, useSearchParams } from 'react-router-dom'
import { Archive, ArrowRight, ChevronLeft, ChevronRight, CircleCheck, LayoutGrid, Map, MapPin, Package, Plus, Search, SlidersHorizontal } from 'lucide-react'
import type { Profile } from '../session'
import mark from '../mark.svg'
import { type Counts, type Item, type Page, type Point, message, useData } from './data'
import { AreaMap, LocationFields } from './AreaMap'
import Editor from './Editor'
import Details from './Details'
import Matches from './Matches'
import { ClaimList, NewClaim, ClaimPage } from './Claims'
import { Photo } from './Photo'
import './workspace.css'
import { InboxLinks, Messages, Notifications, Realtime } from './Communication'

function Card({ item }: { item: Item }) {
  return <Link to={'/reports/' + item.id} className="report-card">
    <div className="cover">
      {item.photos.length ? <Photo id={item.photos[0]} alt={item.title}/> : <Package size={48}/>}
      <span className={'type ' + item.kind}>{item.kind}</span>
    </div>
    <div className="caption">
      <small>{item.category} · {new Date(item.occurredAt).toLocaleDateString()}</small>
      <h3>{item.title}</h3>
      <p><MapPin size={15}/>{item.area}{item.distanceKm != null && ' · ' + item.distanceKm.toFixed(1) + ' km'}</p>
      {item.mine && <small>My report · {item.status.toLowerCase()}</small>}
    </div>
  </Link>
}

function Cards({ items }: { items: Item[] }) {
  return <div className="report-grid">{items.map(item => <Card item={item} key={item.id}/>)}</div>
}

function NewLinks() {
  return <div className="new-links">
    <Link className="primary" to="/reports/new?kind=LOST"><Plus size={18}/>Report lost</Link>
    <Link className="primary teal" to="/reports/new?kind=FOUND"><Plus size={18}/>Report found</Link>
  </div>
}

function Dashboard({ profile }: { profile: Profile }) {
  const counts = useData<Counts>('/users/me/reports')
  const recent = useData<Page>('/search?mine=true')
  const metrics = [
    [Search, 'Active lost', counts.data?.lost],
    [CircleCheck, 'Active found', counts.data?.found],
    [Archive, 'Reserved or archived', counts.data?.archived]
  ] as const
  return <>
    <div className="between">
      <div><div className="eyebrow">My dashboard</div><h1>Hello, {profile.displayName}</h1></div>
      <NewLinks/>
    </div>
    <div className="actions">
      <Link className="back" to="/organizations">Organizations & desks <ArrowRight size={16}/></Link>
      {profile.roles.includes('PLATFORM_ADMIN') && <Link className="back" to="/admin">Platform admin <ArrowRight size={16}/></Link>}
    </div>
    {counts.error ? <p role="alert">{message(counts.error)}</p> :
      <div className="metrics">{metrics.map(([Icon,label,value]) => <div className="sheet" key={label}>
        <div className="metric-icon"><Icon size={24}/></div>
        <div><p>{label}</p><strong>{value ?? '…'}</strong></div>
      </div>)}</div>}
    <div className="between"><h2>My recent reports</h2><Link to="/reports" className="back">View all <ArrowRight size={16}/></Link></div>
    {recent.error ? <p role="alert">{message(recent.error)}</p> : !recent.data ? <p role="status">Loading…</p> :
      recent.data.items.length ? <Cards items={recent.data.items.slice(0,3)}/> :
        <div className="empty sheet"><Package size={40}/><h2>Your first report will appear here</h2>
          <p>Check recent reports from other members or publish your own.</p>
          <Link className="back" to="/explore">Explore reports <ArrowRight size={16}/></Link></div>}
  </>
}

function Browse({ mine }: { mine: boolean }) {
  const [params, setParams] = useSearchParams()
  const [filters, setFilters] = useState(() => ['organization','brand','colour','from','until','radiusKm'].some(k => params.has(k)))
  const [route,setRoute] = useState(false)
  const [map, setMap] = useState(false)
  const [point, select] = useState<Point>()
  const [problem, setProblem] = useState('')
  const [nearby, setNearby] = useState(params.has('radiusKm'))
  const [reset, setReset] = useState(0)
  const categories = useData<string[]>('/categories')
  const query = new URLSearchParams(params)
  query.set('mine', String(mine))
  const results = useData<Page>('/search?' + query)
  const page = Number(params.get('page') || 0)
  const center = params.has('lat') ? { lat: Number(params.get('lat')), lng: Number(params.get('lng')) } : undefined

  function search(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setProblem('')
    const data = new FormData(event.currentTarget)
    const next = new URLSearchParams()
    for (const [key,value] of data.entries()) if (String(value).trim()) next.set(key,String(value).trim())
    if (nearby) {
      const selected = point ?? center
      if (!selected) return setProblem('Choose a search centre.')
      next.set('lat', String(selected.lat))
      next.set('lng', String(selected.lng))
    }
    if (next.has('from') && next.has('until') && next.get('from')! > next.get('until')!)
      return setProblem('The end date must be on or after the start date.')
    if (next.has('from')) next.set('from', new Date(next.get('from') + 'T00:00').toISOString())
    if (next.has('until')) {
      const end = new Date(next.get('until') + 'T00:00')
      end.setDate(end.getDate() + 1)
      next.set('until', end.toISOString())
    }
    setParams(next)
  }

  function date(key: string) {
    if (!params.has(key)) return ''
    const date = new Date(params.get(key)!)
    if (Number.isNaN(date.getTime())) return ''
    if (key === 'until') date.setDate(date.getDate() - 1)
    return new Date(date.getTime() - date.getTimezoneOffset()*60000).toISOString().slice(0,10)
  }
  function clear() {
    setParams({})
    setNearby(false)
    select(undefined)
    setProblem('')
    setReset(reset + 1)
  }
  function go(index: number) {
    const next = new URLSearchParams(params)
    next.set('page',String(index))
    setParams(next)
  }
  return <>
    <div className="between">
      <div><div className="eyebrow">{mine ? 'My activity' : 'Community'}</div>
        <h1>{mine ? 'My reports' : 'Explore reports'}</h1></div>
      <NewLinks/>
    </div>
    {!mine && <button className="back mb-4" aria-pressed={route} onClick={()=>setRoute(!route)}>
      <MapPin size={16}/>{route?'Clear route and return to Explore':'Search along a route'}</button>}
    {route ? <RouteSearch cards={page=><Cards items={page.items}/>}/> : <>
    <form className="sheet filters" key={reset} onSubmit={search}>
      <div className="quick">
        <input type="search" name="q" aria-label="Search reports" maxLength={100} defaultValue={params.get('q') ?? ''} placeholder="Search items, landmarks or descriptions"/>
        <select name="kind" aria-label="Report type" defaultValue={params.get('kind') ?? ''}>
          <option value="">Lost &amp; found</option><option value="LOST">Lost</option><option value="FOUND">Found</option>
        </select>
        <select name="category" aria-label="Category" key={categories.data?.length} defaultValue={params.get('category') ?? ''}>
          <option value="">All categories</option>{categories.data?.map(c => <option key={c}>{c}</option>)}
        </select>
        <button type="button" aria-expanded={filters} onClick={() => setFilters(!filters)}><SlidersHorizontal size={16}/>Filters</button>
        <button className="primary"><Search size={16}/>Search</button>
      </div>
      {categories.error && <p role="alert">{message(categories.error)}</p>}
      <div hidden={!filters}>
        <div className="more">
          <OrganizationFilter value={params.get('organization') || ''}/>
          <label>Brand<input name="brand" maxLength={60} defaultValue={params.get('brand') ?? ''}/></label>
          <label>Colour<input name="colour" maxLength={40} defaultValue={params.get('colour') ?? ''}/></label>
          <label>From<input type="date" name="from" defaultValue={date('from')}/></label>
          <label>Through<input type="date" name="until" defaultValue={date('until')}/></label>
          <label>Order<select name="sort" defaultValue={params.get('sort') ?? 'RECENT'}>
            <option value="RECENT">Newest first</option><option value="OLDEST">Oldest first</option>
            {nearby && <option value="NEAREST">Nearest first</option>}
          </select></label>
        </div>
        <label className="check"><input type="checkbox" checked={nearby} onChange={e => setNearby(e.target.checked)}/>Search by distance</label>
        {nearby && <div className="near">
          <label>Radius (km)<input list="radii" type="number" name="radiusKm" step="0.1" min="0.1" max="500" required defaultValue={params.get('radiusKm') ?? 5}/></label>
          <datalist id="radii"><option value="1"/><option value="5"/><option value="10"/></datalist>
          <LocationFields point={point ?? center} select={select}/>
        </div>}
        <div className="actions"><button className="primary">Apply filters</button><button type="button" onClick={clear}>Reset</button></div>
      </div>
      {problem && <p role="alert">{problem}</p>}
    </form>
    <div className="between result-head">
      <h2>{params.size ? 'Search results' : 'Recent reports'}</h2>
      {!!params.size && <button onClick={clear}>Clear filters</button>}
      <div className="switch">
        <button aria-pressed={!map} onClick={() => setMap(false)}><LayoutGrid size={16}/>List</button>
        <button aria-pressed={map} onClick={() => setMap(true)}><Map size={16}/>Map</button>
      </div>
    </div>
    {results.error ? <p role="alert">{message(results.error)}</p> : !results.data ? <p role="status">Loading reports…</p> :
      <>
        {map && <div className="map-results">
          <AreaMap items={results.data.items} center={center} radius={Number(params.get('radiusKm'))}/>
          <small>Approximate locations on this page · L lost · F found · Numbers group reports at one location.</small>
        </div>}
        {results.data.items.length ? <Cards items={results.data.items}/> :
          <div className="sheet empty"><Search size={36}/><h2>No reports here yet</h2><p>Try different filters or publish a report.</p></div>}
        {(page > 0 || results.data.hasMore) && <div className="actions justify-center">
          <button disabled={!page} onClick={() => go(page-1)}><ChevronLeft size={16}/>Previous</button>
          Page {page + 1}<button disabled={!results.data.hasMore} onClick={() => go(page+1)}>Next<ChevronRight size={16}/></button>
        </div>}
      </>}
    </>}
  </>
}

export default function Workspace({ profile }: { profile: Profile }) {
  return <Realtime>
    <a className="skip-link" href="#content">Skip to content</a>
    <header><nav className="work-nav" aria-label="Member navigation">
      <Link className="logo" to="/"><img src={mark} width="38" alt=""/>LostLink</Link>
      <NavLink to="/dashboard">Dashboard</NavLink><NavLink to="/explore">Explore</NavLink>
      <NavLink to="/reports">My reports</NavLink>
      <NavLink to="/claims">Claims</NavLink>
      <InboxLinks/>
      <Link className="initial" aria-label="My profile" to="/profile">{profile.displayName.slice(0,1).toUpperCase()}</Link>
    </nav></header>
    <main className="work" id="content" tabIndex={-1}>
      <Routes>
        <Route path="/organizations/:id?" element={<Organizations profile={profile}/>}/>
        {profile.roles.includes('PLATFORM_ADMIN') && <Route path="/admin" element={<Admin/>}/>}
        <Route path="/dashboard" element={<Dashboard profile={profile}/>}/>
        <Route path="/explore" element={<Browse key="all" mine={false}/>}/>
        <Route path="/reports" element={<Browse key="mine" mine/>}/>
        <Route path="/reports/new" element={<Editor/>}/>
        <Route path="/reports/:id" element={<Details/>}/>
        <Route path="/reports/:id/matches" element={<Matches/>}/>
        <Route path="/reports/:id/edit" element={<Details editing/>}/>
        <Route path="/claims" element={<ClaimList/>}/>
        <Route path="/claims/new/:id" element={<NewClaim/>}/>
        <Route path="/claims/:id" element={<ClaimPage/>}/>
        <Route path="/messages/:id?" element={<Messages/>}/>
        <Route path="/notifications" element={<Notifications/>}/>
        <Route path="*" element={<Link to="/dashboard">Return to dashboard</Link>}/>
      </Routes>
    </main>
  </Realtime>
}
