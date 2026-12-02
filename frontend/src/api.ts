import { useEffect, useState } from 'react'

export interface Issue {
  record?: number
  field?: string
  code?: string
  detail?: string
  message?: string
}
interface Problem {
  detail?: string
  title?: string
  code?: string
  requestId?: string
  errors?: Issue[]
  truncated?: boolean
}
export class ApiError extends Error {
  constructor(public readonly problem: Problem, public readonly status: number) {
    super(problem.detail || problem.title || 'The request failed (HTTP ' + status + ').')
  }
}
const base = '/api/v1'
export async function response(path: string, init: RequestInit = {}) {
  const result = await fetch(base + path, init)
  if (result.ok) return result
  let problem: Problem = {}
  try {
    problem = await result.json()
  } catch { /* Non-JSON proxy error. */ }
  throw new ApiError(problem, result.status)
}
async function readJson<T>(path: string, signal: AbortSignal): Promise<T> {
  return (await response(path, { signal })).json()
}
interface Page<T> {
  items: T[]
  total: number
}
async function readPages<T>(path: string, signal: AbortSignal) {
  const items: T[] = []
  for (let page = 0;; page++) {
    const slice = await readJson<Page<T>>(
      path + (path.includes('?') ? '&' : '?') + 'size=100&page=' + page,
      signal,
    )
    items.push(...slice.items)
    if (!slice.items.length || items.length >= slice.total) return items
  }
}
export async function write<T>(path: string, body: unknown, method: 'POST' | 'PATCH' = 'POST'): Promise<T> {
  const headers: Record<string, string> = { 'X-WattScope-Request': '1' }
  const file = body instanceof FormData
  if (!file) headers['Content-Type'] = 'application/json'
  return (await response(path, { method, headers, body: file ? body : JSON.stringify(body) })).json()
}
export type Load<T> = { data?: T; error?: Error; retry: () => void }
export function useLoad<T>(
  path: string | null,
  options: { pages?: boolean; refresh?: number } = {},
): Load<T> {
  const { pages = false, refresh = 0 } = options
  const [attempt, setAttempt] = useState(0)
  const [state, setState] = useState<{ path: string; revision: string; data?: T; error?: Error }>()
  const revision = refresh + ':' + attempt
  useEffect(() => {
    if (!path) return
    const abort = new AbortController()
    const request = pages ? readPages(path, abort.signal) as Promise<T> : readJson<T>(path, abort.signal)
    request.then((data) => {
      if (!abort.signal.aborted) setState({ path, revision, data })
    }, (error) => {
      if (!abort.signal.aborted) setState({ path, revision, error })
    })
    return () => abort.abort()
  }, [path, pages, revision])
  // Retain same-resource data during refresh, never across filters or meters.
  const current = state?.path === path ? state : undefined
  return {
    data: current?.data,
    error: current?.revision === revision ? current.error : undefined,
    retry: () => setAttempt((a) => a + 1),
  }
}
export function useAction() {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<Error>()
  const run = async (operation: () => Promise<void>) => {
    setBusy(true)
    setError(undefined)
    try {
      await operation()
    } catch (e) {
      setError(e instanceof Error ? e : new Error('The operation failed.'))
    } finally {
      setBusy(false)
    }
  }
  return { busy, error, run }
}
export function saveFile(blob: Blob, filename: string) {
  const url = URL.createObjectURL(blob)
  const link = Object.assign(document.createElement('a'), { href: url, download: filename })
  document.body.append(link)
  link.click()
  link.remove()
  window.setTimeout(() => URL.revokeObjectURL(url), 1000)
}
