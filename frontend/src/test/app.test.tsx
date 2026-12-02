import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import App from '../App'
import { Costs } from '../Costs'
import { DataPage } from '../Data'
import { chartData } from '../EnergyChart'
import { ChartPanel } from '../analysis'
import { coverageLabel, dateRange, type Meter, type Series, siteDate, type Tariff } from '../model'

const meter: Meter = {
  id: 'lab-a',
  name: 'Laboratory',
  location: 'East wing',
  archived: false,
  latestStart: '2025-06-02T10:00:00Z',
}
const plans: Tariff[] = ['example-flat', 'example-tou'].map((id, i) => ({
  id,
  name: i ? 'Time of use' : 'Flat rate',
  currency: 'CNY',
  timeZone: 'Asia/Shanghai',
  kind: i ? 'TOU' : 'FLAT',
  periods: [],
}))
const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } })
afterEach(() => vi.unstubAllGlobals())
describe('site dates and coverage', () => {
  it('turns inclusive local leap-day selection into half-open UTC bounds', () => {
    expect(dateRange('2024-02-29', '2024-02-29')).toEqual({
      from: '2024-02-28T16:00:00Z',
      to: '2024-02-29T16:00:00Z',
    })
    expect(siteDate('2024-12-31T16:00:00Z')).toBe('2025-01-01')
  })
  it('distinguishes pending, missing and partial days', () => {
    expect(coverageLabel({ expectedSlots: 96, elapsedSlots: 0, observedSlots: 0 })).toBe('Pending')
    expect(coverageLabel({ expectedSlots: 96, elapsedSlots: 96, observedSlots: 0 })).toBe('Missing')
    expect(coverageLabel({ expectedSlots: 96, elapsedSlots: 48, observedSlots: 47 })).toBe('Partial')
  })
})
describe('interactive reports', () => {
  it('shows server cost strings, changes tariff via URL and shows partial coverage', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const tou = String(input).includes('tariffId=example-tou')
      return json({
        periods: [],
        expectedSlots: 96,
        elapsedSlots: 48,
        observedSlots: 47,
        estimatedCost: tou ? '0.90' : '0.66',
        energyKwh: '1.10000',
        costExact: '0.660000000',
      })
    })
    vi.stubGlobal('fetch', fetchMock)
    render(
      <MemoryRouter>
        <Costs meter={meter} plans={plans} onPlan={() => {}} />
      </MemoryRouter>,
    )
    expect(await screen.findByText('¥0.66')).toBeInTheDocument()
    expect(screen.getByText('47/96 recorded · 1 missing · 48 pending')).toBeVisible()
    fireEvent.change(screen.getByLabelText('Tariff plan'), { target: { value: 'example-tou' } })
    expect(await screen.findByText('¥0.90')).toBeVisible()
    expect(fetchMock.mock.calls.some(([s]) => String(s).includes('from=2025-06-01T16%3A00%3A00Z'))).toBe(
      true,
    )
  })
  it('keeps zero distinct from no readings in costs', async () => {
    let value: string | null = null
    vi.stubGlobal(
      'fetch',
      vi.fn(async () =>
        json({
          expectedSlots: 96,
          elapsedSlots: 96,
          observedSlots: value === null ? 0 : 1,
          periods: [],
          energyKwh: value === null ? null : '0.00000',
          estimatedCost: value,
          costExact: value,
        })
      ),
    )
    render(
      <MemoryRouter>
        <Costs meter={meter} plans={plans} onPlan={() => {}} />
      </MemoryRouter>,
    )
    await screen.findByText('— kWh')
    value = '0.00'
    fireEvent.change(screen.getByLabelText('Tariff plan'), { target: { value: 'example-tou' } })
    expect(await screen.findByText('¥0.00')).toBeVisible()
  })
  it('retains empty bins and zero bins in chart data and accessible table', async () => {
    const series: Series = {
      from: '2025-06-02T00:00:00Z',
      to: '2025-06-02T03:00:00Z',
      bucket: 'HOUR',
      items: ['0.00000', null, null].map((e, i) => ({
        from: '2025-06-02T0' + i + ':00:00Z',
        to: '2025-06-02T0' + (i + 1) + ':00:00Z',
        expectedSlots: 4,
        elapsedSlots: i === 2 ? 0 : 4,
        observedSlots: e === null ? 0 : 4,
        energyKwh: e,
      })),
    }
    vi.stubGlobal(
      'ResizeObserver',
      class {
        observe() {}
        disconnect() {}
      },
    )
    expect(chartData(series)).toEqual([0, null, null])
    render(<ChartPanel data={series} />)
    expect(screen.getByRole('cell', { name: '0.00000' })).toBeVisible()
    expect(screen.getByRole('cell', { name: 'Pending' })).toBeVisible()
    expect(screen.getByRole('cell', { name: 'Missing' })).toBeVisible()
  })
  it('keeps a failed load retryable and correctly represents loading', async () => {
    let release!: (r: Response) => void
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      if (String(input).includes('tariffs')) return json({ items: plans, total: 2 })
      return new Promise<Response>((resolve) => {
        release = resolve
      })
    })
    vi.stubGlobal('fetch', fetchMock)
    render(
      <MemoryRouter initialEntries={['/meters']}>
        <App />
      </MemoryRouter>,
    )
    expect(screen.getByRole('status')).toHaveTextContent('Loading data')
    release(json({ detail: 'Meter directory unavailable' }, 503))
    expect(await screen.findByRole('alert')).toHaveTextContent('Meter directory unavailable')
    fireEvent.click(screen.getByRole('button', { name: 'Retry' }))
    await waitFor(() =>
      expect(fetchMock.mock.calls.filter(([u]) => String(u).includes('meters'))).toHaveLength(2)
    )
    release(json({ items: [meter], total: 1 }))
    expect(await screen.findByRole('heading', { name: 'Meters & devices' })).toBeVisible()
  })
})
describe('ingestion controls', () => {
  it('disables both write paths for archived meters', () => {
    render(
      <MemoryRouter>
        <DataPage meter={{ ...meter, archived: true }} onWrite={() => {}} />
      </MemoryRouter>,
    )
    expect(screen.getByLabelText('CSV file')).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Generate readings' })).toBeDisabled()
  })
  it('surfaces server CSV logical record numbers and sends the write header', async () => {
    const fetchMock = vi.fn(async () =>
      json({
        detail: 'Invalid import',
        errors: [{ record: 3, field: 'interval_start', code: 'NOT_GRID_ALIGNED' }],
      }, 422)
    )
    vi.stubGlobal('fetch', fetchMock)
    render(
      <MemoryRouter>
        <DataPage meter={meter} onWrite={() => {}} />
      </MemoryRouter>,
    )
    fireEvent.change(screen.getByLabelText('CSV file'), {
      target: { files: [new File(['a,b'], 'readings.csv', { type: 'text/csv' })] },
    })
    const submit = screen.getByRole('button', { name: 'Import CSV' })
    expect(submit).toBeEnabled()
    fireEvent.submit(submit.closest('form')!)
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Record 3 · interval_start · NOT_GRID_ALIGNED',
    )
    expect(fetchMock).toHaveBeenCalledWith(
      '/api/v1/meters/lab-a/imports/csv',
      expect.objectContaining({ method: 'POST', headers: { 'X-WattScope-Request': '1' } }),
    )
  })
})
