export interface Meter {
  id: string
  name: string
  location: string | null
  archived: boolean
  latestStart: string | null
}
export interface Device {
  id: string
  meterId: string
  name: string
  archived: boolean
}
export interface Period {
  startMin: number
  endMin: number
  label: string
  rate: string
}
export interface Tariff {
  id: string
  name: string
  kind: 'FLAT' | 'TOU'
  periods: Period[]
  currency: string
  timeZone: string
}
export interface Coverage {
  expectedSlots: number
  elapsedSlots: number
  observedSlots: number
}
export interface Bucket extends Coverage {
  from: string
  to: string
  energyKwh: string | null
}
export type Grain = 'HOUR' | 'DAY' | 'MONTH'
export interface Series {
  from: string
  to: string
  bucket: Grain
  items: Bucket[]
}
export interface Summary extends Bucket {
  sourceCounts: { CSV: number; SIMULATED: number }
  latest: { start: string; avgPowerW: number; source: string } | null
}
export interface Cost extends Bucket {
  tariffId: string
  currency: string
  estimatedCost: string | null
  costExact: string | null
  periods: Array<Period & { observedSlots: number; energyKwh: string | null; costExact: string | null }>
}
export interface Receipt {
  received: number
  inserted: number
  skipped: number
  source: string
  modelVersion?: string
}
export const idPattern = '[a-z0-9][a-z0-9\\-]{0,39}'
export const firstDate = '2000-01-01'
export const lastDate = '2099-12-31'
const dayMs = 86_400_000

// The supported Shanghai calendar (2000–2099) uses UTC+08:00 throughout.
export function siteDate(instant: string | number | Date = new Date()) {
  return new Date(new Date(instant).getTime() + 8 * 3_600_000).toISOString().slice(0, 10)
}
export function addDays(date: string, days: number) {
  return new Date(Date.parse(date + 'T00:00:00Z') + days * dayMs).toISOString().slice(0, 10)
}
export function validDate(date: string | null): date is string {
  if (!date || !/^\d{4}-\d\d-\d\d$/.test(date) || date < firstDate || date > lastDate) return false
  const instant = Date.parse(date + 'T00:00:00Z')
  return Number.isFinite(instant) && new Date(instant).toISOString().startsWith(date)
}
export function dateRange(from: string, to: string) {
  const midnight = (date: string) => new Date(date + 'T00:00:00+08:00').toISOString().replace('.000Z', 'Z')
  return { from: midnight(from), to: midnight(addDays(to, 1)) }
}
export function rangeDays(from: string, to: string) {
  return (Date.parse(to) - Date.parse(from)) / dayMs + 1
}
export function longDate(date: string) {
  return new Intl.DateTimeFormat('en-GB', {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
    timeZone: 'UTC',
  }).format(new Date(date + 'T00:00:00Z'))
}
export function localTime(instant: string | number) {
  return new Intl.DateTimeFormat('en-GB', {
    timeZone: 'Asia/Shanghai',
    hour: '2-digit',
    minute: '2-digit',
    hourCycle: 'h23',
  }).format(new Date(instant))
}
export function minuteLabel(minutes: number) {
  return String(Math.floor(minutes / 60)).padStart(2, '0') + ':' + String(minutes % 60).padStart(2, '0')
}
export function coverageLabel(c: Coverage) {
  if (c.observedSlots === c.expectedSlots) return 'Complete'
  if (c.elapsedSlots === 0) return 'Pending'
  if (c.observedSlots === 0) return 'Missing'
  if (c.observedSlots === c.elapsedSlots) return 'In progress'
  return 'Partial'
}
export function sourceLabel(counts: Summary['sourceCounts']) {
  if (counts.CSV && counts.SIMULATED) return 'Mixed'
  if (counts.CSV) return 'CSV'
  if (counts.SIMULATED) return 'Simulated'
  return 'No data'
}
export const meterPath = (id: string) => '/meters/' + encodeURIComponent(id)
export const query = (params: Record<string, string>) => '?' + new URLSearchParams(params)
export const money = (amount: string | null) => amount === null ? '—' : '¥' + amount
export const decimal = (value: string | null) => value ?? '—'
