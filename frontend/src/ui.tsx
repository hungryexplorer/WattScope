import { type ReactNode } from 'react'
import { AlertCircle, ArrowRight, Radio, RotateCw } from 'lucide-react'
import { Link, useSearchParams } from 'react-router-dom'
import { ApiError, type Load } from './api'
import { type Coverage, firstDate, lastDate, type Tariff } from './model'

export function Notice({ error, retry }: { error?: Error; retry?: () => void }) {
  if (!error) return null
  const p = error instanceof ApiError ? error.problem : undefined
  return (
    <div className='notice error' role='alert'>
      <AlertCircle size={19} />
      <div>
        <strong>{error.message}</strong>
        {p?.errors?.length
          ? (
            <ul>
              {p.errors.map((e, i) => (
                <li key={i}>
                  {e.record != null && 'Record ' + e.record + ' · '}
                  {e.field && e.field + ' · '}
                  {e.detail || e.message || e.code}
                </li>
              ))}
            </ul>
          )
          : null}
        {p?.truncated && <p>Additional issues were omitted. Fix these records and retry.</p>}
        {p?.requestId && <small>Request {p.requestId}</small>}
        {retry && (
          <button className='text-button' type='button' onClick={retry}>
            <RotateCw size={14} />Retry
          </button>
        )}
      </div>
    </div>
  )
}
export function Result<T>({ state, children }: { state: Load<T>; children: (data: T) => ReactNode }) {
  if (state.error) return <Notice error={state.error} retry={state.retry} />
  if (state.data === undefined) {
    return (
      <div className='loading' role='status'>
        <Radio size={16} /> Loading data…
      </div>
    )
  }
  return <>{children(state.data)}</>
}
export function PageTitle(
  { title, children, actions }: { title: string; children?: ReactNode; actions?: ReactNode },
) {
  return (
    <header className='page-title'>
      <div>
        <h1>{title}</h1>
        {children && <div className='subtitle'>{children}</div>}
      </div>
      {actions}
    </header>
  )
}
export function Metric(
  { label, value, unit, children, icon, primary }: {
    label: string
    value: string
    unit?: string
    children: ReactNode
    icon: ReactNode
    primary?: boolean
  },
) {
  return (
    <article className={'metric' + (primary ? ' primary-metric' : '')}>
      <div className='metric-head'>
        {icon}
        <span>{label}</span>
      </div>
      <div className='metric-value'>
        {value}
        <small>{unit}</small>
      </div>
      <div className='metric-note'>{children}</div>
    </article>
  )
}
export function Caption({ children, action }: { children: ReactNode; action?: ReactNode }) {
  return (
    <div className='panel-heading'>
      <h2>{children}</h2>
      {action}
    </div>
  )
}
export function CoverageText({ data }: { data: Coverage }) {
  return (
    <span>
      {data.observedSlots}/{data.expectedSlots} recorded · {data.elapsedSlots - data.observedSlots}{' '}
      missing · {data.expectedSlots - data.elapsedSlots} pending
    </span>
  )
}
export function DateField(
  { label, day, onChange, min = firstDate, max = lastDate }: {
    label: string
    day: string
    onChange: (s: string) => void
    min?: string
    max?: string
  },
) {
  return (
    <label className='field'>
      {label}
      <input
        type='date'
        value={day}
        min={min}
        max={max}
        required
        onChange={(e) => {
          if (e.target.value && e.target.validity.valid) onChange(e.target.value)
        }}
      />
    </label>
  )
}
export function TariffField(
  { plans, id, change }: { plans: Tariff[]; id: string; change: (id: string) => void },
) {
  return (
    <label className='field'>
      Tariff plan<select value={id} onChange={(e) => change(e.target.value)}>
        {plans.map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}
      </select>
    </label>
  )
}
export function NavAction({ path, children }: { path: string; children: ReactNode }) {
  return (
    <Link className='text-button' to={path}>
      {children}
      <ArrowRight size={15} />
    </Link>
  )
}
export function useFilters() {
  const [params, setParams] = useSearchParams()
  function update(entries: Record<string, string | null>) {
    const next = new URLSearchParams(params)
    for (const [k, v] of Object.entries(entries)) {
      if (v) next.set(k, v)
      else next.delete(k)
    }
    setParams(next)
  }
  return { params, update }
}
