import { type FormEvent, useState } from 'react'
import { Banknote, Plus } from 'lucide-react'
import { useAction, useLoad, write } from './api'
import { useRange } from './analysis'
import {
  type Cost,
  dateRange,
  decimal,
  idPattern,
  type Meter,
  meterPath,
  minuteLabel,
  money,
  type Period,
  query,
  type Tariff,
} from './model'
import { Caption, CoverageText, DateField, Notice, PageTitle, Result, TariffField } from './ui'
const flatPeriods: Period[] = [{ startMin: 0, endMin: 1440, label: 'All day', rate: '0.6000' }]
const touPeriods: Period[] = [{ startMin: 0, endMin: 480, label: 'Off-peak', rate: '0.3000' }, {
  startMin: 480,
  endMin: 1440,
  label: 'Standard',
  rate: '0.6000',
}]
export function TariffEditor({ saved, close }: { saved: (id: string) => void; close: () => void }) {
  const [kind, setKind] = useState<Tariff['kind']>('FLAT'), [periods, setPeriods] = useState(flatPeriods)
  const action = useAction()
  function update(i: number, change: Partial<Period>) {
    setPeriods((ps) =>
      ps.map((p, j) =>
        j === i
          ? { ...p, ...change }
          : change.endMin !== undefined && j === i + 1
          ? { ...p, startMin: change.endMin }
          : p
      )
    )
  }
  function split() {
    const i = periods.findIndex((p) => p.endMin - p.startMin >= 30)
    if (i < 0) return
    const p = periods[i], boundary = p.startMin + 15 * Math.floor((p.endMin - p.startMin) / 30)
    setPeriods([...periods.slice(0, i), { ...p, endMin: boundary }, {
      ...p,
      startMin: boundary,
      label: 'New period',
    }, ...periods.slice(i + 1)])
  }
  function merge(i: number) {
    const next = periods.slice()
    if (i === 0) next[1] = { ...next[1], startMin: 0 }
    else next[i - 1] = { ...next[i - 1], endMin: next[i].endMin }
    next.splice(i, 1)
    setPeriods(next)
  }
  function submit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault()
    const form = new FormData(e.currentTarget)
    void action.run(async () => {
      const tariff = await write<Tariff>('/tariffs', {
        id: form.get('id'),
        name: form.get('name'),
        kind,
        periods,
      })
      saved(tariff.id)
    })
  }
  return (
    <section className='panel'>
      <Caption>New tariff plan</Caption>
      <p>Prices apply every day in Shanghai time. Save a new plan when prices change.</p>
      <form onSubmit={submit}>
        <div className='form-grid'>
          <label className='field'>
            Plan ID<input name='id' required maxLength={40} pattern={idPattern} />
          </label>
          <label className='field'>
            Plan name<input name='name' required maxLength={80} />
          </label>
          <label className='field'>
            Rate type<select
              value={kind}
              onChange={(e) => {
                const k = e.target.value as Tariff['kind']
                setKind(k)
                setPeriods(k === 'FLAT' ? flatPeriods : touPeriods)
              }}
            >
              <option value='FLAT'>Flat rate</option>
              <option value='TOU'>Time of use</option>
            </select>
          </label>
        </div>
        <div className='period-editor'>
          {periods.map((p, i) => (
            <div className='period-row' key={i}>
              <span>{minuteLabel(p.startMin)} →</span>
              <label className='field'>
                End {i + 1}
                <select
                  value={p.endMin}
                  disabled={i === periods.length - 1}
                  onChange={(e) => update(i, { endMin: Number(e.target.value) })}
                >
                  {i === periods.length - 1
                    ? <option value={1440}>24:00</option>
                    : Array.from({ length: (periods[i + 1].endMin - p.startMin) / 15 - 1 }, (_, j) =>
                      p.startMin + (j + 1) * 15).map((v) => (
                        <option key={v} value={v}>{minuteLabel(v)}</option>
                      ))}
                </select>
              </label>
              <label className='field'>
                Period label {i + 1}
                <input
                  value={p.label}
                  required
                  maxLength={40}
                  onChange={(e) => update(i, { label: e.target.value })}
                />
              </label>
              <label className='field'>
                CNY/kWh {i + 1}
                <input
                  aria-label={'Rate for period ' + (i + 1)}
                  required
                  inputMode='decimal'
                  pattern='[0-9]{1,3}(\.[0-9]{1,4})?'
                  title='0 to 999.9999 with up to four decimal places'
                  value={p.rate}
                  onChange={(e) => update(i, { rate: e.target.value })}
                />
              </label>
              {periods.length > 2 && (
                <button
                  type='button'
                  className='text-button'
                  onClick={() => merge(i)}
                >
                  Remove
                </button>
              )}
            </div>
          ))}
        </div>
        {kind === 'TOU' && periods.length < 8 && (
          <button type='button' className='text-button' onClick={split}>
            <Plus size={15} />Add period
          </button>
        )}
        <Notice error={action.error} />
        <div className='actions'>
          <button className='button' disabled={action.busy}>Create tariff</button>
          <button type='button' className='button secondary' onClick={close}>Cancel</button>
        </div>
      </form>
    </section>
  )
}
export function Costs({ meter, plans, onPlan }: { meter: Meter; plans: Tariff[]; onPlan: () => void }) {
  const { from, to, days, params, update } = useRange(meter)
  const tariffId = params.get('tariff') || 'example-flat'
  const [editor, setEditor] = useState(false)
  const good = days >= 1 && days <= 366
  const cost = useLoad<Cost>(
    good ? meterPath(meter.id) + '/cost' + query({ ...dateRange(from, to), tariffId }) : null,
  )
  return (
    <>
      <PageTitle
        title='Cost analysis'
        actions={
          <button
            className='button'
            onClick={() => setEditor(true)}
          >
            <Plus size={16} />New tariff
          </button>
        }
      >
        {meter.name} · Estimate electricity costs from recorded usage.
      </PageTitle>
      {editor && (
        <TariffEditor
          saved={(id) => {
            setEditor(false)
            onPlan()
            update({ tariff: id })
          }}
          close={() => setEditor(false)}
        />
      )}
      <div className='filter-bar'>
        <DateField label='Start date' day={from} onChange={(s) => update({ from: s })} />
        <DateField label='End date' day={to} onChange={(s) => update({ to: s })} />
        <TariffField plans={plans} id={tariffId} change={(s) => update({ tariff: s })} />
      </div>
      {!good ? <p className='notice' role='alert'>Select a range of 1–366 days.</p> : (
        <Result state={cost}>
          {(c) => (
            <section className='panel'>
              <Caption action={<Banknote size={22} />}>Estimated electricity cost</Caption>
              <div className='cost-hero'>
                <strong>{money(c.estimatedCost)}</strong>
                <span>CNY</span>
              </div>
              <div className='report-summary'>
                <strong>{decimal(c.energyKwh)} kWh</strong>
                <CoverageText data={c} />
              </div>
              <h3>Rate breakdown</h3>
              <div className='table-scroll'>
                <table>
                  <thead>
                    <tr>
                      <th>Period</th>
                      <th>Local time</th>
                      <th>CNY/kWh</th>
                      <th>Recorded</th>
                      <th>Energy (kWh)</th>
                      <th>Exact cost (CNY)</th>
                    </tr>
                  </thead>
                  <tbody>
                    {c.periods.map((p) => (
                      <tr key={p.startMin}>
                        <th scope='row'>{p.label}</th>
                        <td>{minuteLabel(p.startMin)}–{minuteLabel(p.endMin)}</td>
                        <td>{p.rate}</td>
                        <td>{p.observedSlots}</td>
                        <td>{decimal(p.energyKwh)}</td>
                        <td>{decimal(p.costExact)}</td>
                      </tr>
                    ))}
                  </tbody>
                  <tfoot>
                    <tr>
                      <th scope='row' colSpan={3}>Total</th>
                      <td>{c.observedSlots}</td>
                      <td>{decimal(c.energyKwh)}</td>
                      <td>{decimal(c.costExact)}</td>
                    </tr>
                  </tfoot>
                </table>
              </div>
              <p className='hint'>
                Only recorded energy is priced. The estimate is rounded once after all periods are summed.
              </p>
            </section>
          )}
        </Result>
      )}
    </>
  )
}
