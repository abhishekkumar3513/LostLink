import { useEffect, useRef, useState } from 'react'
import L from 'leaflet'
import 'leaflet/dist/leaflet.css'
import { LocateFixed } from 'lucide-react'
import { type Item, type Point, roundPoint } from './data'

type Props = { items?: Item[]; center?: Point; radius?: number; pick?: (point: Point) => void }
const coords = (point: Point): L.LatLngTuple => [point.lat, point.lng]

export function AreaMap({ items, center, radius, pick }: Props) {
  const node = useRef<HTMLDivElement>(null)
  const map = useRef<L.Map | null>(null)
  const [tileError, setTileError] = useState(false)
  useEffect(() => {
    const instance = L.map(node.current!, { scrollWheelZoom: false, minZoom: 2, maxZoom: 16 })
      .setView([20, 78], 4)
    map.current = instance
    const observer = new ResizeObserver(() => instance.invalidateSize())
    observer.observe(node.current!)
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
    }).on('tileerror', () => setTileError(true)).addTo(instance)
    return () => { observer.disconnect(); instance.remove(); map.current = null }
  }, [])
  useEffect(() => {
    const instance = map.current!
    const layer = L.layerGroup().addTo(instance)
    const bounds = L.latLngBounds([])
    if (center) {
      const ring = L.circle(coords(center), {
        radius: radius ? radius * 1000 : 560, color: '#384ced', weight: 2, fillOpacity: .09
      }).addTo(layer)
      bounds.extend(ring.getBounds())
      L.circleMarker(coords(center), { radius: 5, fillOpacity: 1, color: '#384ced' }).addTo(layer)
    }
    const groups = new Map<string, Item[]>()
    items?.forEach(item => {
      const key = item.lat + ',' + item.lng
      groups.set(key, [...(groups.get(key) ?? []), item])
    })
    groups.forEach(group => {
      const first = group[0]
      bounds.extend(coords(first))
      const popup = document.createElement('div')
      group.forEach(item => {
        const link = document.createElement('a')
        link.textContent = item.kind + ' · ' + item.title + ' — ' + item.area
        link.href = '/reports/' + item.id
        link.style.display = 'block'
        popup.appendChild(link)
      })
      const icon = L.divIcon({ className: 'map-dot ' + first.kind, iconSize: [32,32],
        html: group.length > 1 ? String(group.length) : first.kind[0] })
      L.marker(coords(first), { icon, title: first.title }).bindPopup(popup).addTo(layer)
    })
    if (bounds.isValid()) instance.fitBounds(bounds, { padding: [32,32], maxZoom: 14, animate: false })
    return () => { layer.remove() }
  }, [items, center?.lat, center?.lng, radius])
  useEffect(() => {
    if (!pick) return
    const instance = map.current!
    const select = (event: L.LeafletMouseEvent) => pick(roundPoint(event.latlng.lat, event.latlng.wrap().lng))
    instance.on('click', select)
    return () => { instance.off('click', select) }
  }, [pick])
  return <>
    <div className="area-map" ref={node} aria-label="Map of approximate locations"/>
    {tileError && <small>Some map tiles could not load. Coordinates and list results still work.</small>}
  </>
}

export function LocationFields({ point, select }: { point?: Point; select: (point?: Point) => void }) {
  const [lat, setLat] = useState(String(point?.lat ?? ''))
  const [lng, setLng] = useState(String(point?.lng ?? ''))
  const [error, setError] = useState('')
  function pick(next: Point) {
    setLat(String(next.lat))
    setLng(String(next.lng))
    setError('')
    select(next)
  }
  function typed(a: string, b: string) {
    setLat(a)
    setLng(b)
    select(a && b && Math.abs(+a) <= 90 && Math.abs(+b) <= 180 ? roundPoint(+a, +b) : undefined)
  }
  return <>
    <div className="between">
      <strong>Approximate location</strong>
      <button type="button" onClick={() => {
        if (!navigator.geolocation) return setError('Location unavailable. Select a point manually.')
        navigator.geolocation.getCurrentPosition(
          p => pick(roundPoint(p.coords.latitude, p.coords.longitude)),
          () => setError('Location unavailable. Select a point manually.'), { timeout: 8000 })
      }}><LocateFixed size={16}/>Use my location</button>
    </div>
    <p className="hint">Tap the map or enter coordinates. We round the point to two decimal places. Map tiles come from OpenStreetMap.</p>
    <AreaMap center={point} pick={pick}/>
    <div className="pair">
      <label>Latitude<input type="number" step="any" min="-90" max="90" required value={lat} onChange={e => typed(e.target.value,lng)}/></label>
      <label>Longitude<input type="number" step="any" min="-180" max="180" required value={lng} onChange={e => typed(lat,e.target.value)}/></label>
    </div>
    {error && <p role="alert">{error}</p>}
  </>
}
