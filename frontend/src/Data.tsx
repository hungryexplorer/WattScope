import { type FormEvent, useState } from 'react'
import { Download, FileUp, FlaskConical } from 'lucide-react'
import templateUrl from '../../examples/four-intervals.csv?url'
import { useAction, write } from './api'
import {
  addDays,
  dateRange,
  type Meter,
  meterPath,
  query,
  rangeDays,
  type Receipt,
  siteDate,
  validDate,
} from './model'
import { Caption, DateField, NavAction, Notice, PageTitle, useFilters } from './ui'

export function DataPage({ meter, onWrite }: { meter: Meter; onWrite: () => void }) {
  const yesterday = addDays(siteDate(), -1)
  const { params, update } = useFilters()
  const start = params.get('simFrom'), end = params.get('simTo')
  const from = validDate(start) ? start : yesterday
  const to = validDate(end) ? end : yesterday
  const [seed, setSeed] = useState('42')
  const [file, setFile] = useState<File | null>(null)
  const [receipt, setReceipt] = useState<{ data: Receipt; from?: string; to?: string }>()
  const upload = useAction(), simulate = useAction()
  const busy = upload.busy || simulate.busy
  function importCsv(e: FormEvent) {
    e.preventDefault()
    if (!file || busy) return
    setReceipt(undefined)
    void upload.run(async () => {
      if (file.size > 2 * 1024 * 1024) throw new Error('Choose a CSV file of 2 MiB or less.')
      const body = new FormData()
      body.append('file', file)
      const data = await write<Receipt>(meterPath(meter.id) + '/imports/csv', body)
      setReceipt({ data })
      onWrite()
    })
  }
  function generate(e: FormEvent) {
    e.preventDefault()
    if (busy) return
    setReceipt(undefined)
    void simulate.run(async () => {
      if (rangeDays(from, to) < 1 || rangeDays(from, to) > 31) {
        throw new Error('Choose a range of 1–31 completed days.')
      }
      const data = await write<Receipt>(meterPath(meter.id) + '/simulations', {
        ...dateRange(from, to),
        seed: Number(seed),
      })
      setReceipt({ data, from, to })
      onWrite()
    })
  }
  return (
    <>
      <PageTitle title='Data intake'>{meter.name} · Add 15-minute average-power readings.</PageTitle>
      {meter.archived && (
        <p className='notice' role='status'>
          This meter is archived. Restore it in Meters to add readings.
        </p>
      )}
      {receipt && (
        <section className='success' role='status'>
          <strong>{receipt.data.inserted} inserted · {receipt.data.skipped} skipped</strong>
          <p>
            {receipt.data.received} records processed · {receipt.data.source}
            {receipt.data.modelVersion && ' ' + receipt.data.modelVersion}
          </p>
          <NavAction
            path={'/history' +
              query({
                meter: meter.id,
                ...(receipt.from && receipt.to ? { from: receipt.from, to: receipt.to } : {}),
              })}
          >
            View history
          </NavAction>
        </section>
      )}
      <div className='two-panels'>
        <section className='panel'>
          <span className='section-icon'>
            <FileUp />
          </span>
          <Caption>Import CSV</Caption>
          <p>Upload interval start times and their measured average power to {meter.name}.</p>
          <a className='text-button' href={templateUrl} download='four-intervals.csv'>
            <Download size={15} />Download sample CSV
          </a>
          <form onSubmit={importCsv}>
            <fieldset disabled={meter.archived || busy}>
              <label className='file-field'>
                CSV file<input
                  type='file'
                  accept='.csv,text/csv'
                  required
                  onChange={(e) => setFile(e.target.files?.[0] || null)}
                />
              </label>
              <p className='hint'>UTF-8 · Up to 2 MiB · 10,000 data rows</p>
              <button className='button' disabled={!file}>
                {upload.busy ? 'Importing…' : 'Import CSV'}
              </button>
            </fieldset>
          </form>
          <Notice error={upload.error} />
          <dl className='schema-list'>
            <div>
              <dt>interval_start</dt>
              <dd>Start of a 15-minute interval with UTC offset.</dd>
            </div>
            <div>
              <dt>avg_power_w</dt>
              <dd>Average power, 0–1,000,000 whole watts.</dd>
            </div>
          </dl>
        </section>
        <section className='panel'>
          <span className='section-icon'>
            <FlaskConical />
          </span>
          <Caption>Simulate readings</Caption>
          <p>Generate reproducible household load data for completed days with model v1.</p>
          <form onSubmit={generate}>
            <fieldset disabled={meter.archived || busy}>
              <div className='form-grid'>
                <DateField
                  label='Simulation start'
                  day={from}
                  onChange={(s) => update({ simFrom: s })}
                  max={yesterday}
                />
                <DateField
                  label='Simulation end'
                  day={to}
                  onChange={(s) => update({ simTo: s })}
                  max={yesterday}
                />
              </div>
              <label className='field'>
                Seed<input
                  type='number'
                  required
                  min='0'
                  max='2147483647'
                  step='1'
                  value={seed}
                  onChange={(e) => setSeed(e.target.value)}
                />
              </label>
              <p className='hint'>Asia/Shanghai · Up to 31 days per run</p>
              <button className='button' disabled={busy}>
                {simulate.busy ? 'Generating…' : 'Generate readings'}
              </button>
            </fieldset>
          </form>
          <Notice error={simulate.error} />
        </section>
      </div>
    </>
  )
}
