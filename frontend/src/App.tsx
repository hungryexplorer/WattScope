import { useEffect, useState } from 'react'
import {
  Activity,
  Building2,
  ChartNoAxesCombined,
  CircleDollarSign,
  Clock3,
  Gauge,
  Layers2,
  PanelTop,
  PlugZap,
  Upload,
} from 'lucide-react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { History, Overview } from './analysis'
import { useLoad } from './api'
import { Costs } from './Costs'
import { DataPage } from './Data'
import { Meters } from './Meters'
import { type Meter, query, type Tariff } from './model'
import { NavAction, Notice, PageTitle, Result, useFilters } from './ui'
const nav = [
  { path: '/', label: 'Overview', icon: PanelTop },
  { path: '/meters', label: 'Meters', icon: Gauge },
  { path: '/data', label: 'Data', icon: Upload },
  { path: '/history', label: 'History', icon: ChartNoAxesCombined },
  { path: '/costs', label: 'Costs', icon: CircleDollarSign },
]
export default function App() {
  const { pathname } = useLocation()
  const navigate = useNavigate()
  const { params, update } = useFilters()
  const [version, setVersion] = useState(0), [planVersion, setPlanVersion] = useState(0)
  const meters = useLoad<Meter[]>('/meters?includeArchived=true', { pages: true, refresh: version })
  const plans = useLoad<Tariff[]>('/tariffs', { pages: true, refresh: planVersion })
  const requested = params.get('meter'), items = meters.data || []
  const meter = requested
    ? items.find((m) => m.id === requested)
    : items.find((m) => m.id === 'demo-home' && !m.archived) || items.find((m) => !m.archived)
  const route = nav.find((n) => n.path === pathname)
  useEffect(() => {
    document.title = (route?.label || 'Page not found') + ' · WattScope'
  }, [route])
  function select(id: string) {
    update({ meter: id, date: null, from: null, to: null })
  }
  function changed(id: string) {
    setVersion((v) => v + 1)
    select(id)
  }
  function navTo(path: string) {
    const q: Record<string, string> = {}
    const activeId = meter?.id || requested
    if (activeId) q.meter = activeId
    const date = params.get('date'),
      from = params.get('from'),
      to = params.get('to'),
      tariff = params.get('tariff'),
      bucket = params.get('bucket')
    if (path === '/') { if (date || to) q.date = (date || to)! }
    if (path === '/history' || path === '/costs') {
      if (from || date) q.from = (from || date)!
      if (to || date) q.to = (to || date)!
    }
    if (path === '/history' && bucket) q.bucket = bucket
    if ((path === '/costs' || path === '/') && tariff) q.tariff = tariff
    return path + (Object.keys(q).length ? query(q) : '')
  }
  const changeMeter = (id: string) => {
    if (id) select(id)
    else navigate('/meters')
  }
  const navLinks = nav.map((n) => (
    <Link
      key={n.path}
      className={'nav-link' + (pathname === n.path ? ' current' : '')}
      aria-current={pathname === n.path ? 'page' : undefined}
      to={navTo(n.path)}
    >
      <n.icon size={19} />
      {n.label}
    </Link>
  ))
  return (
    <div className='app-shell'>
      <a className='skip-link' href='#main'>Skip to content</a>
      <aside className='sidebar'>
        <Link className='brand' to={navTo('/')}>
          <img src='/mark.svg' alt='' />WattScope
        </Link>
        <nav aria-label='Workspace navigation'>{navLinks}</nav>
        <div className='site-info'>
          <span className='site-icon'>
            <Building2 size={18} />
          </span>
          <div>
            <strong>Local workspace</strong>
            <small>Single site</small>
          </div>
        </div>
      </aside>
      <div className='main-shell'>
        <header className='topbar'>
          <span className='breadcrumb'>
            <Layers2 size={17} />Workspace <span>/</span>
            <strong>{route?.label || 'Unknown page'}</strong>
          </span>
          <div className='meter-select'>
            <PlugZap size={17} />
            <label>
              <span className='sr-only'>Selected meter</span>
              <select value={meter?.id || ''} onChange={(e) => changeMeter(e.target.value)}>
                {!meter && <option value=''>Select a meter</option>}
                {items.map((m) => (
                  <option key={m.id} value={m.id}>{m.name}{m.archived ? ' (archived)' : ''}</option>
                ))}
              </select>
            </label>
          </div>
        </header>
        <main id='main' tabIndex={-1}>
          {!route
            ? (
              <>
                <PageTitle title='Page not found' />
                <NavAction path='/'>Return to overview</NavAction>
              </>
            )
            : (
              <Result state={meters}>
                {() =>
                  pathname === '/meters'
                    ? <Meters meters={items} selected={meter} changed={changed} select={select} />
                    : !meter
                    ? (
                      <>
                        <PageTitle title={requested ? 'Meter unavailable' : 'Choose a meter'} />
                        <div className='panel'>
                          <p>
                            {requested
                              ? 'This meter could not be found.'
                              : 'Create your first meter or restore an archived meter to begin.'}
                          </p>
                          <NavAction path='/meters'>Open meters</NavAction>
                        </div>
                      </>
                    )
                    : (
                      <div key={meter.id}>
                        {pathname === '/history' ? <History meter={meter} /> : pathname === '/data'
                          ? (
                            <DataPage
                              meter={meter}
                              onWrite={() => setVersion((v) => v + 1)}
                            />
                          )
                          : plans.error
                          ? <Notice error={plans.error} retry={plans.retry} />
                          : (
                            <Result state={plans}>
                              {(p) =>
                                pathname === '/costs'
                                  ? (
                                    <Costs
                                      meter={meter}
                                      plans={p}
                                      onPlan={() => setPlanVersion((v) => v + 1)}
                                    />
                                  )
                                  : <Overview meter={meter} plans={p} />}
                            </Result>
                          )}
                      </div>
                    )}
              </Result>
            )}
        </main>
        <footer>
          <span>
            <Activity size={14} />WattScope
          </span>
          <span>
            <Clock3 size={14} />Asia/Shanghai · UTC+08:00
          </span>
        </footer>
      </div>
    </div>
  )
}
