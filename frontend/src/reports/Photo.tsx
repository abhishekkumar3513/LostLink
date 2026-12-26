import { useEffect, useState } from 'react'
import { Camera, ImageOff } from 'lucide-react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { authorized } from '../session'
import { message, useData, validateFiles } from './data'

export function Preview({ blob, alt }: { blob: Blob; alt: string }) {
  const [url, setUrl] = useState<string>()
  useEffect(() => {
    const url = URL.createObjectURL(blob)
    setUrl(url)
    return () => URL.revokeObjectURL(url)
  }, [blob])
  return <img src={url} alt={alt}/>
}

export function Photo({ id, alt }: { id: string; alt: string }) {
  const photo = useData<Blob>('/media/' + id)
  if (photo.isError) return <ImageOff aria-label="Photo unavailable"/>
  return photo.data ? <Preview blob={photo.data} alt={alt}/> : <span className="animate-pulse">Loading…</span>
}

export function Avatar() {
  const data = useData<string[]>('/users/me/photo')
  const client = useQueryClient()
  const [error, setError] = useState('')
  const upload = useMutation({
    mutationFn: (file: File) => {
      const form = new FormData()
      form.append('image', file)
      return authorized('/users/me/photo', 'POST', form)
    },
    onSuccess: () => client.invalidateQueries({ queryKey: ['/users/me/photo'] }),
    onError: error => setError(message(error))
  })
  return <div className="mt-4 flex flex-wrap items-center gap-3">
    <div className="grid place-items-center bg-indigo-50 text-indigo-700 size-16 rounded-full overflow-hidden [&_img]:object-cover [&_img]:size-full">
      {data.data?.[0] ? <Photo id={data.data[0]} alt="Profile photo"/> : <Camera size={23}/>}
    </div>
    <label className="cursor-pointer text-indigo-700 relative focus-within:ring-2 rounded">
      {upload.isPending ? 'Uploading…' : 'Change profile photo'}
      <input className="sr-only" type="file" accept="image/jpeg,image/png" disabled={upload.isPending}
        onChange={event => {
          const file = event.target.files?.[0]
          event.target.value = ''
          if (!file) return
          const issue = validateFiles([file], 0)
          setError(issue)
          if (!issue) upload.mutate(file)
        }}/>
    </label>
    {(error || data.error) && <small role="alert">{error || message(data.error)}</small>}
  </div>
}
