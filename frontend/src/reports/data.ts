import { useQuery } from '@tanstack/react-query'
import { authorized, Failure } from '../session'

export type Point = { lat: number; lng: number }
export type Kind = 'LOST' | 'FOUND'
export type Item = Point & {
  id: string; kind: Kind; mine: boolean; status: 'ACTIVE' | 'CLOSED' | 'WITHDRAWN' | 'RESERVED' | 'RECOVERED'
  title: string; category: string; subcategory: string; description: string
  brand: string; model: string; colour: string; attributes: string
  area: string; occurredAt: string; createdAt: string; version: number
  photos: string[]; distanceKm: number | null
}
export type Detail = { item: Item; privateDetails: string | null; org?: string; desk?: string; intake?: string }
export type Page = { items: Item[]; hasMore: boolean }
export type Counts = { lost: number; found: number; archived: number }

export function useData<T>(path: string) {
  return useQuery({ queryKey: [path], queryFn: () => authorized<T>(path) })
}

export function message(error: unknown) {
  if (error instanceof Failure) {
    switch (error.status) {
      case 400: return 'Check your fields, coordinates and dates.'
      case 401: return 'Session expired. Sign in again to continue.'
      case 403: return 'You do not have access to this report.'
      case 404: return 'This report is no longer available.'
      case 409: case 412: return 'This report changed. Reload it before trying again.'
      case 413: return 'This photo is too large. Use up to 5 MB and 20 megapixels per image.'
      case 415: return 'Choose a valid JPEG or PNG image.'
      case 503: return 'Photo storage is unavailable. Try again shortly.'
    }
  }
  return 'Something went wrong. Check your connection and try again.'
}

export function dateInput(date: Date) {
  return new Date(date.getTime() - date.getTimezoneOffset() * 60000).toISOString().slice(0,16)
}

export function roundPoint(lat: number, lng: number): Point {
  return { lat: Math.round(lat * 100) / 100, lng: Math.round(lng * 100) / 100 }
}

export function validateFiles(files: File[], kept: number) {
  if (files.length + kept > 5) return 'Choose up to five photos in total.'
  if (files.some(file => !['image/jpeg','image/png'].includes(file.type))) return 'Choose JPEG or PNG images.'
  if (files.some(file => file.size > 5 * 1024 * 1024)) return 'Choose images up to 5 MB each.'
  return ''
}
