import { lazy, Suspense } from 'react'
import {
  Activity,
  ArrowUpRight,
  Banknote,
  CalendarDays,
  ChartColumn,
  Database,
  Gauge,
  Zap,
} from 'lucide-react'
import { Link } from 'react-router-dom'
import { response, saveFile, useAction, useLoad } from './api'
import {
  addDays,
  type Cost,
  coverageLabel,
  dateRange,
  decimal,
  firstDate,
  type Grain,
  localTime,
  longDate,
  type Meter,
  meterPath,
  money,
  query,
  rangeDays,
  type Series,
  siteDate,
  sourceLabel,
  type Summary,
  type Tariff,
  validDate,
} from './model'
import {
  Caption,
  CoverageText,
  DateField,
  Metric,
  NavAction,
  Notice,
  PageTitle,
  Result,
  TariffField,
  useFilters,
} from './ui'
const EnergyChart = lazy(() => import('./EnergyChart'))
function chartLabel(from: string, grain: Grain) {
  const day = siteDate(from)
  if (grain === 'HOUR') return day + ' ' + localTime(from)
  return grain === 'MONTH' ? day.slice(0, 7) : day
}
export function ChartPanel({ data, overview }: { data: Series; overview?: boolean }) {
  const rows = (
    <div className='table-scroll'>
      <table>
        <caption className='sr-only'>Energy and coverage by interval in Shanghai time</caption>
        <thead>
          <tr>
            <th>Interval start</th>
            <th>Energy (kWh)</th>
            <th>Recorded</th>
            <th>Missing</th>
            <th>Pending</th>
            <th>Coverage</th>
          </tr>
        </thead>
        <tbody>
          {data.items.map((b) => (
            <tr key={b.from}>
              <th scope='row'>{chartLabel(b.from, data.bucket)}</th>
              <td>{decimal(b.energyKwh)}</td>
              <td>{b.observedSlots}/{b.expectedSlots}</td>
              <td>{b.elapsedSlots - b.observedSlots}</td>
              <td>{b.expectedSlots - b.elapsedSlots}</td>
              <td>{coverageLabel(b)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
  return (
    <>
      <div className='chart-legend'>
        <i />Recorded energy <span>kWh</span>
      </div>
      <Suspense fallback={<div className='chart loading'>Loading chart…</div>}>
        <EnergyChart series={data} />
      </Suspense>
      {overview
        ? (
          <details className='chart-details'>
            <summary>View data table</summary>
            {rows}
          </details>
        )
        : rows}
    </>
  )
}
export function Overview({ meter, plans }: { meter: Meter; plans: Tariff[] }) {
  const { params, update } = useFilters()
  const d = params.get('date')
  const day = validDate(d) ? d : siteDate(meter.latestStart || new Date())
  const weekStart = [addDays(day, -6), firstDate].sort()[1]
  const first = day.slice(0, 7) + '-01'
  const selected = params.get('tariff') || 'example-flat'
  const plan = plans.find((p) => p.id === selected)
  const base = meterPath(meter.id)
  const daily = useLoad<Summary>(base + '/summary' + query(dateRange(day, day)))
  const cost = useLoad<Cost>(base + '/cost' + query({ ...dateRange(first, day), tariffId: selected }))
  const trend = useLoad<Series>(base + '/series' + query({ ...dateRange(weekStart, day), bucket: 'DAY' }))
  const link = '/history' + query({ meter: meter.id, from: weekStart, to: day, bucket: 'DAY' })
  return (
    <>
      <PageTitle title='Energy overview'>
        <CalendarDays size={15} />
        {longDate(day)}
        <span className='mid-dot'>·</span>
        {meter.location || meter.name}
      </PageTitle>
      <div className='filter-bar'>
        <DateField label='Reporting date' day={day} onChange={(s) => update({ date: s })} />
        <button className='button secondary compact' onClick={() => update({ date: siteDate() })}>
          Today
        </button>
        <div className='push' />
        <TariffField plans={plans} id={selected} change={(s) => update({ tariff: s })} />
      </div>
      <Result state={daily}>
        {(s) => (
          <>
            <div className='metric-grid'>
              <Metric primary label='Daily energy' icon={<Zap />} value={decimal(s.energyKwh)} unit='kWh'>
                {s.observedSlots}/{s.expectedSlots} intervals recorded
              </Metric>
              <Metric
                label='Interval average'
                icon={<Activity />}
                value={s.latest ? (s.latest.avgPowerW / 1000).toFixed(3) : '—'}
                unit='kW'
              >
                {s.latest
                  ? localTime(s.latest.start) + '–' + localTime(Date.parse(s.latest.start) + 900000) +
                    ' · latest'
                  : 'No recorded interval'}
              </Metric>
              <Result state={cost}>
                {(c) => (
                  <>
                    <Metric
                      label='Month to date'
                      icon={<ChartColumn />}
                      value={decimal(c.energyKwh)}
                      unit='kWh'
                    >
                      {c.observedSlots}/{c.expectedSlots} intervals recorded
                    </Metric>
                    <Metric label='Estimated cost' icon={<Banknote />} value={money(c.estimatedCost)}>
                      {plan?.name || selected} · month to date
                    </Metric>
                  </>
                )}
              </Result>
            </div>
            <div className='overview-panels'>
              <section className='panel'>
                <Caption
                  action={
                    <Link className='text-button' to={link}>
                      History <ArrowUpRight size={15} />
                    </Link>
                  }
                >
                  Energy trend
                </Caption>
                <div className='panel-desc'>{longDate(weekStart)} – {longDate(day)}</div>
                <Result state={trend}>{(t) => <ChartPanel data={t} overview />}</Result>
              </section>
              <section className='panel coverage-panel'>
                <div className='panel-heading'>
                  <h2>Data coverage</h2>
                  <Gauge size={20} />
                </div>
                <div className='panel-desc'>Selected day · 15-minute intervals</div>
                <div
                  className='gauge'
                  style={{
                    '--sweep': (s.observedSlots / s.expectedSlots) * 360 + 'deg',
                  } as React.CSSProperties}
                >
                  <strong>
                    {Math.round(s.observedSlots / s.expectedSlots * 100)}
                    <small>%</small>
                  </strong>
                </div>
                <dl className='facts'>
                  <div>
                    <dt>
                      <i className='dot green' />Recorded
                    </dt>
                    <dd>{s.observedSlots}/{s.expectedSlots}</dd>
                  </div>
                  <div>
                    <dt>
                      <i className='dot amber' />Missing
                    </dt>
                    <dd>{s.elapsedSlots - s.observedSlots}</dd>
                  </div>
                  <div>
                    <dt>
                      <i className='dot grey' />Pending
                    </dt>
                    <dd>{s.expectedSlots - s.elapsedSlots}</dd>
                  </div>
                  <div>
                    <dt>
                      <Database size={14} />Source
                    </dt>
                    <dd>{sourceLabel(s.sourceCounts)}</dd>
                  </div>
                </dl>
              </section>
            </div>
          </>
        )}
      </Result>
      {meter.latestStart === null && !meter.archived && (
        <NavAction path={'/data' + query({ meter: meter.id })}>Add readings to this meter</NavAction>
      )}
    </>
  )
}
export function useRange(meter: Meter) {
  const { params, update } = useFilters()
  const fallback = siteDate(meter.latestStart || new Date())
  const start = params.get('from'), end = params.get('to')
  const from = validDate(start) ? start : fallback
  const to = validDate(end) ? end : from
  return { from, to, params, update, days: rangeDays(from, to) }
}
export function History({ meter }: { meter: Meter }) {
  const { from, to, params, update, days } = useRange(meter)
  const raw = params.get('bucket')
  const bucket: Grain = raw === 'HOUR' || raw === 'MONTH' ? raw : 'DAY'
  const limit = bucket === 'HOUR' ? 31 : 366
  const good = days >= 1 && days <= limit
  const times = dateRange(from, to), base = meterPath(meter.id)
  const summary = useLoad<Summary>(good ? base + '/summary' + query(times) : null)
  const series = useLoad<Series>(good ? base + '/series' + query({ ...times, bucket }) : null)
  const download = useAction()
  return (
    <>
      <PageTitle title='Usage history'>{meter.name} · Historical interval readings</PageTitle>
      <div className='filter-bar'>
        <DateField label='Start date' day={from} onChange={(s) => update({ from: s })} />
        <DateField label='End date' day={to} onChange={(s) => update({ to: s })} />
        <label className='field'>
          Group by<select value={bucket} onChange={(e) => update({ bucket: e.target.value })}>
            <option value='HOUR'>Hour</option>
            <option value='DAY'>Day</option>
            <option value='MONTH'>Month</option>
          </select>
        </label>
        <div className='push' />
        <button
          className='button secondary'
          disabled={days < 1 || days > 90 || download.busy}
          onClick={() =>
            void download.run(async () => {
              const r = await response(base + '/export.csv' + query(times))
              saveFile(await r.blob(), meter.id + '_' + from + '_' + to + '.csv')
            })}
        >
          Export CSV
        </button>
      </div>
      {days > 90 && <p className='hint'>Select up to 90 days to export raw readings.</p>}
      <Notice error={download.error} />
      {!good
        ? <p role='alert' className='notice'>Select 1–{limit} days for this grouping.</p>
        : (
          <section className='panel'>
            <Caption>Recorded energy</Caption>
            <Result state={summary}>
              {(s) => (
                <div className='report-summary'>
                  <strong>{decimal(s.energyKwh)} kWh</strong>
                  <CoverageText data={s} />
                  <span>{sourceLabel(s.sourceCounts)}</span>
                </div>
              )}
            </Result>
            <Result state={series}>{(s) => <ChartPanel data={s} />}</Result>
          </section>
        )}
    </>
  )
}
