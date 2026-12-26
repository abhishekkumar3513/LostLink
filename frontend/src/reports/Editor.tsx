import { useState, type FormEvent } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { useQueryClient } from '@tanstack/react-query'
import { Camera, LockKeyhole, X } from 'lucide-react'
import { authorized } from '../session'
import { type Detail, type Kind, type Point, useData, dateInput, validateFiles, message } from './data'
import { LocationFields } from './AreaMap'
import { Photo, Preview } from './Photo'

export default function Editor({ initial }: { initial?: Detail }) {
  // Keep the revision associated with these form values even after a background refetch.
  const [item] = useState(initial?.item)
  const [params] = useSearchParams()
  const [kind, setKind] = useState<Kind>(item?.kind ?? (params.get('kind') === 'FOUND' ? 'FOUND' : 'LOST'))
  const categories = useData<string[]>('/categories')
  const [kept, setKept] = useState(item?.photos ?? [])
  const [files, setFiles] = useState<File[]>([])
  const [point, select] = useState<Point | undefined>(item)
  const [error, setError] = useState('')
  const [saving, setSaving] = useState(false)
  const navigate = useNavigate()
  const client = useQueryClient()
  const verb = kind === 'LOST' ? 'lost' : 'found'
  if (item && (!item.mine || item.status !== 'ACTIVE')) return <p role="alert">This report cannot be edited.</p>

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (saving) return
    if (!point) return setError('Choose a location.')
    const fields = Object.fromEntries(new FormData(event.currentTarget))
    const body = new FormData()
    const report = { ...fields, kind, lat: point.lat, lng: point.lng, version: item?.version ?? 0,
      occurredAt: new Date(String(fields.occurredAt)).toISOString(), retain: kept }
    body.append('report', new Blob([JSON.stringify(report)], { type: 'application/json' }))
    files.forEach(file => body.append('images', file))
    setSaving(true)
    setError('')
    try {
      const saved = await authorized<Detail>(item ? '/items/' + item.id : '/items', item ? 'PATCH' : 'POST', body)
      await client.invalidateQueries({ refetchType: 'none' })
      client.setQueryData(['/items/' + saved.item.id], saved)
      navigate('/reports/' + saved.item.id, { replace: true })
    } catch (err) {
      setError(message(err))
      setSaving(false)
    }
  }
  return <>
    <div className="eyebrow">{item ? 'Edit report' : 'New report'}</div>
    <h1>{item ? 'Update your report' : 'Report a ' + verb + ' item'}</h1>
    <form className="editor" onSubmit={save}>
      <div className="sheet">
        {!item && <div className="switch">
          {(['LOST','FOUND'] as const).map(k => <button type="button" key={k} aria-pressed={kind === k}
            onClick={() => setKind(k)}>I {k.toLowerCase()} an item</button>)}
        </div>}
        <label>Item title<input name="title" placeholder="e.g. Navy canvas backpack" minLength={3} maxLength={100} required defaultValue={item?.title}/></label>
        <div className="pair">
          <label>Category<select name="category" required defaultValue={item?.category ?? ''} key={categories.data?.length}>
            <option value="">Choose a category</option>
            {categories.data?.map(c => <option key={c}>{c}</option>)}
          </select></label>
          <label>Subcategory<input name="subcategory" list="subtypes" maxLength={60} defaultValue={item?.subcategory}/></label>
          <datalist id="subtypes">{['Backpack','Handbag','Smartphone','Tablet','Wireless','Wired','Car keys','House keys','Student ID','Passport','Analogue','Digital','Other'].map(t => <option key={t}>{t}</option>)}</datalist>
        </div>
        {categories.error && <p role="alert">{message(categories.error)}</p>}
        <label>Public description<textarea name="description" rows={4} minLength={5} maxLength={1500} required
          placeholder="Describe the item without revealing personal information." defaultValue={item?.description}/></label>
        <div className="pair">
          <label>Brand<input name="brand" maxLength={60} defaultValue={item?.brand}/></label>
          <label>Model<input name="model" maxLength={60} defaultValue={item?.model}/></label>
          <label>Colour<input name="colour" maxLength={40} defaultValue={item?.colour}/></label>
          <label>Other attributes<input name="attributes" maxLength={400} placeholder="Material, size, pattern…" defaultValue={item?.attributes}/></label>
        </div>
        <h3>Photos</h3>
        <p className="hint">Up to five JPEG or PNG images, 5 MB each. Hide faces, contact details and ID numbers.</p>
        <div className="thumbs">
          {kept.map(id => <div key={id}><Photo id={id} alt="Saved item"/><button type="button" aria-label="Remove saved photo"
            onClick={() => setKept(kept.filter(k => k !== id))}><X size={14}/></button></div>)}
          {files.map((file,i) => <div key={i}><Preview blob={file} alt="Upload preview"/><button type="button" aria-label="Remove selected photo"
            onClick={() => setFiles(files.filter((_,index) => i !== index))}><X size={14}/></button></div>)}
          {kept.length + files.length < 5 && <label className="upload"><Camera size={22}/>Add photos
            <input className="sr-only" type="file" multiple accept="image/jpeg,image/png" onChange={e => {
              const chosen = [...files,...Array.from(e.target.files ?? [])]
              const issue = validateFiles(chosen, kept.length)
              setError(issue)
              if (!issue) setFiles(chosen)
              e.target.value = ''
            }}/></label>}
        </div>
      </div>
      <div>
        <div className="sheet">
          <label>Date and time {verb}<input type="datetime-local" name="occurredAt" required max={dateInput(new Date())}
            defaultValue={dateInput(item ? new Date(item.occurredAt) : new Date())}/></label>
          <label>Area or landmark<input name="area" required maxLength={100} placeholder="Use a public landmark, not a home address" defaultValue={item?.area}/></label>
          <LocationFields point={point} select={select}/>
        </div>
        <div className="sheet private">
          <label><LockKeyhole size={16}/>Private identifying details<textarea name="privateDetails" rows={3} maxLength={1000}
            defaultValue={initial?.privateDetails ?? ''} placeholder="A hidden mark or unique feature only the owner would know."/></label>
          <small>Only you can see this note. It stays out of search results.</small>
        </div>
        {error && <p role="alert">{error}</p>}
        <div className="between actions">
          <Link to={item ? '/reports/' + item.id : '/dashboard'}>Cancel</Link>
          <button className="primary" disabled={saving}>{saving ? 'Saving…' : item ? 'Save report' : 'Publish report'}</button>
        </div>
      </div>
    </form>
  </>
}
