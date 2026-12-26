import { useEffect, useState } from 'react'
import { ArrowUpRight, BookOpen, Box, Cpu, Database, FileSearch, RefreshCw, Server, ShieldCheck } from 'lucide-react'
import mark from './mark.svg'
import map from './map.svg'

type Snapshot = { database: boolean; ml: boolean; modelsLoaded: number | null; inference?: string }

async function readStatus(): Promise<Snapshot> {
  const response = await fetch('/api/v1/status', { signal: AbortSignal.timeout(9500) })
  if (!response.ok) throw new Error()
  const data = await response.json()
  if (typeof data?.database !== 'boolean' || typeof data.ml !== 'boolean' ||
      (data.ml && (!Number.isInteger(data.modelsLoaded) || data.modelsLoaded < 0))) throw new Error()
  return data
}

function ServiceStatus() {
  const [snapshot, setSnapshot] = useState<Snapshot | null>()
  const [busy, setBusy] = useState(true)
  const [checked, setChecked] = useState('')

  async function refresh() {
    setBusy(true)
    try {
      setSnapshot(await readStatus())
    } catch {
      setSnapshot(null)
    } finally {
      setChecked(new Date().toLocaleTimeString())
      setBusy(false)
    }
  }

  useEffect(() => { void refresh() }, [])
  const services = [
    { icon: Server, name: 'Backend API', detail: 'Spring Boot', up: snapshot === undefined ? undefined : !!snapshot },
    { icon: Database, name: 'Database', detail: 'PostgreSQL · PostGIS · pgvector', up: snapshot?.database },
    { icon: Cpu, name: 'ML service', detail: snapshot?.ml ? 'FastAPI · ' + snapshot.modelsLoaded + ' models loaded' +
      (snapshot.inference && snapshot.inference !== 'ready' ? ' · ' + snapshot.inference : '') : 'FastAPI', up: snapshot?.ml }
  ]
  return <section id="status" aria-labelledby="status-title">
    <div className="flex items-center justify-between gap-2">
      <h2 id="status-title">System status</h2>
      <div className="flex items-center gap-4">
        <small className="hidden sm:inline" aria-live="polite">{checked && 'Checked at ' + checked}</small>
        <button disabled={busy} onClick={refresh}><RefreshCw size={15} className={busy ? 'animate-spin' : ''}/>{busy ? 'Checking' : 'Refresh'}</button>
      </div>
    </div>
    <div className="services" aria-live="polite">
      {services.map(({ icon: Icon, name, detail, up }) =>
        <article key={name}>
          <div className="icon"><Icon size={23}/></div>
          <div><h3>{name}</h3><small>{detail}</small></div>
          <span className={'badge ' + (up === undefined ? '' : up ? 'good' : 'bad')}>
            {busy && snapshot === undefined ? 'Checking' : up === undefined ? 'Unknown' : up ? 'Online' : 'Unavailable'}
          </span>
        </article>)}
    </div>
    {snapshot === null && <p role="alert">The API couldn’t be reached. Check the backend and refresh to try again.</p>}
  </section>
}

const steps = [
  [Box, 'Report an item', 'Describe what went missing or what you found. Add photos and an approximate location.'],
  [FileSearch, 'Compare potential matches', 'Review ranked reports and see how photos, descriptions, location, time and attributes contributed.'],
  [ShieldCheck, 'Keep proof private', 'Save identifying details separately. Only you can see your private notes.']
] as const

export default function App({ signedIn = false }: { signedIn?: boolean }) {
  return <>
    <a className="skip-link" href="#content">Skip to content</a>
    <header><nav aria-label="Main">
      <a className="logo" href="#"><img src={mark} width="40" alt=""/>LostLink</a>
      <a className="hidden sm:flex" href="/explore">Explore</a>
      <a className="hidden sm:flex" href="#status">System status</a>
      <a className="docs" href={signedIn ? '/profile' : '/login'}>{signedIn ? 'My profile' : 'Sign in'}</a>
      {!signedIn && <a className="primary" href="/register">Create account</a>}
      {signedIn && <a className="primary" href="/dashboard">Dashboard</a>}
    </nav></header>
    <main id="content" tabIndex={-1}>
      <div className="hero">
        <div>
          <div className="eyebrow">Community lost &amp; found</div>
          <h1>Lost something?<br/><em>Find it together.</em></h1>
          <p>Report a missing item or share what you found. Browse photos and search nearby reports by description and location.</p>
          <a className="primary" href="/reports/new?kind=LOST">I lost something</a>
          <a className="secondary" href="/reports/new?kind=FOUND">I found something</a>
          <form action="/explore" className="mt-6 flex max-w-md gap-2">
            <input name="q" type="search" maxLength={100} aria-label="Search reports" placeholder="Search items or landmarks"
              className="min-w-0 flex-1 rounded-xl border border-slate-300 bg-white px-4 py-3 text-sm"/>
            <button>Search</button>
          </form>
          <div className="flex flex-wrap gap-5 mt-5 text-sm font-bold"><a href="/explore">Explore reports →</a><a href="#status">View system status</a></div>
        </div>
        <img className="map" src={map} alt=""/>
      </div>
      <ServiceStatus/>
      <section id="guide">
        <div className="eyebrow">Getting started</div>
        <h2>How LostLink works</h2>
        <div className="grid md:grid-cols-3 gap-8 mt-8">
          {steps.map(([Icon, title, body]) => <div key={title}><Icon color="#384ced"/><h3>{title}</h3><p>{body}</p></div>)}
        </div>
      </section>
    </main>
    <footer>LostLink · Development preview <a className="flex" href="/swagger-ui/index.html"><BookOpen size={17}/> API docs <ArrowUpRight size={16}/></a></footer>
  </>
}
