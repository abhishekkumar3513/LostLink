import { useState, type ReactNode } from 'react'
import { Route, Plus, X } from 'lucide-react'
import { authorized } from '../session'
import { message, roundPoint, type Page, type Point } from './data'

type Corridor = { points: Point[]; widthKm:number; kind:string|null }

export default function RouteSearch({cards}:{cards:(page:Page)=>ReactNode}) {
  const [count,resize] = useState(2)
  const [result,setResult] = useState<{page:Page; route:Corridor; index:number}>()
  const [error,fail] = useState('')
  const [busy,wait] = useState(false)

  async function run(route:Corridor,index:number) {
    wait(true)
    fail('')
    try {
      const page = await authorized<Page>('/search/route','POST',{...route,page:index})
      setResult({page,route,index})
    } catch (e) { fail(message(e)) }
    finally { wait(false) }
  }

  return <section className="sheet">
    <h2><Route size={22} className="inline mr-2"/>Search along a route</h2>
    <p className="hint">Enter approximate stops in travel order. Coordinates are rounded to two decimals and used only for this search. No map tiles or saved travel history.</p>
    <form autoComplete="off" onChange={()=>{setResult(undefined);fail('')}} onSubmit={event=>{
      event.preventDefault()
      const form=new FormData(event.currentTarget)
      const points=Array.from({length:count},(_,i)=>roundPoint(Number(form.get('lat'+i)),Number(form.get('lng'+i))))
      if (new Set(points.map(p=>p.lat+','+p.lng)).size<2) return fail('Choose at least two different approximate stops.')
      run({points,widthKm:Number(form.get('width')),kind:String(form.get('kind')) || null},0)
    }}>
      <fieldset disabled={busy} className="min-w-0">
        {Array.from({length:count},(_,i)=><div key={i} className="grid grid-cols-2 gap-3 mt-3">
          <label>Stop {i+1} latitude<input required type="number" min="-90" max="90" step="any" name={'lat'+i}/></label>
          <label>Stop {i+1} longitude<input required type="number" min="-180" max="180" step="any" name={'lng'+i}/></label>
        </div>)}
        <div className="actions">
          <button type="button" disabled={count>=32} onClick={()=>{resize(count+1);setResult(undefined)}}><Plus size={16}/>Add stop</button>
          {count>2 && <button type="button" onClick={()=>{resize(count-1);setResult(undefined)}}><X size={16}/>Remove last</button>}
        </div>
        <div className="actions">
          <label>Distance from route (km)<input type="number" name="width" min=".1" max="25" step=".1" defaultValue="1" required/></label>
          <label>Report type<select name="kind" defaultValue="FOUND"><option value="FOUND">Found</option>
            <option value="LOST">Lost</option><option value="">Both</option></select></label>
          <button className="primary">{busy?'Searching…':'Find along route'}</button>
        </div>
      </fieldset>
    </form>
    {error && <p role="alert">{error}</p>}
    {result && <><p role="status" className="mt-5">{result.page.items.length?'Closest to route first':'No reports in this corridor.'}</p>
      {cards(result.page)}
      <div className="actions">
        <button disabled={busy || !result.index} onClick={()=>run(result.route,result.index-1)}>Previous</button>
        Page {result.index+1}
        <button disabled={busy || !result.page.hasMore} onClick={()=>run(result.route,result.index+1)}>Next</button>
      </div></>}
  </section>
}
