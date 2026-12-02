import { type FormEvent, useState } from 'react'
import { Cable, MapPin, Pencil, Plus, SlidersHorizontal } from 'lucide-react'
import { useAction, useLoad, write } from './api'
import { type Device, idPattern, type Meter, meterPath, query } from './model'
import { Caption, NavAction, Notice, PageTitle, Result } from './ui'

function MeterEditor(
  { meter, saved, close }: { meter?: Meter; saved: (id: string) => void; close: () => void },
) {
  const action = useAction()
  function submit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault()
    const f = new FormData(e.currentTarget)
    const fields = {
      name: String(f.get('name')).trim(),
      location: String(f.get('location')).trim() || null,
    }
    void action.run(async () => {
      const created = meter
        ? await write<Meter>(meterPath(meter.id), fields, 'PATCH')
        : await write<Meter>('/meters', { id: f.get('id'), ...fields })
      saved(created.id)
    })
  }
  return (
    <section className='panel form-panel'>
      <Caption>{meter ? 'Edit meter' : 'New meter'}</Caption>
      <form onSubmit={submit}>
        <div className='form-grid'>
          {!meter && (
            <label className='field'>
              Meter ID<input
                name='id'
                required
                maxLength={40}
                pattern={idPattern}
                placeholder='lab-a'
                title='Lowercase letters, digits and hyphens. Start with a letter or digit.'
              />
            </label>
          )}
          <label className='field'>
            Meter name<input
              name='name'
              required
              maxLength={80}
              defaultValue={meter?.name}
              placeholder='Laboratory'
            />
          </label>
          <label className='field'>
            Location<input
              name='location'
              maxLength={120}
              defaultValue={meter?.location || ''}
              placeholder='Building or room'
            />
          </label>
        </div>
        <Notice error={action.error} />
        <div className='actions'>
          <button className='button' disabled={action.busy}>
            {meter ? 'Save changes' : 'Create meter'}
          </button>
          <button type='button' className='button secondary' onClick={close}>Cancel</button>
        </div>
      </form>
    </section>
  )
}
function Devices({ meter }: { meter: Meter }) {
  const [archived, setArchived] = useState(false)
  const [editor, setEditor] = useState<Device | 'new' | null>(null)
  const [version, setVersion] = useState(0)
  const list = useLoad<Device[]>(meterPath(meter.id) + '/devices?includeArchived=' + archived, {
    pages: true,
    refresh: version,
  })
  const act = useAction()
  function save(e: FormEvent<HTMLFormElement>) {
    e.preventDefault()
    const f = new FormData(e.currentTarget)
    const base = meterPath(meter.id) + '/devices'
    void act.run(async () => {
      if (editor && editor !== 'new') await write(base + '/' + editor.id, { name: f.get('name') }, 'PATCH')
      else await write(base, { id: f.get('id'), name: f.get('name') })
      setEditor(null)
      setVersion((v) => v + 1)
    })
  }
  return (
    <div className='devices'>
      <Caption
        action={!meter.archived && (
          <button
            className='text-button'
            onClick={() => setEditor('new')}
          >
            <Plus size={15} />Add device
          </button>
        )}
      >
        Devices on this meter
      </Caption>
      <p className='hint'>
        Devices share the meter’s readings. Individual consumption requires its own meter.
      </p>
      <label className='check'>
        <input type='checkbox' checked={archived} onChange={(e) => setArchived(e.target.checked)} />Show
        archived devices
      </label>
      {editor && !meter.archived && (
        <form className='inset' onSubmit={save} key={editor === 'new' ? 'new' : editor.id}>
          <div className='form-grid'>
            {editor === 'new' && (
              <label className='field'>
                Device ID<input name='id' required maxLength={40} pattern={idPattern} />
              </label>
            )}
            <label className='field'>
              Device name<input
                name='name'
                required
                maxLength={80}
                defaultValue={editor === 'new' ? '' : editor.name}
              />
            </label>
          </div>
          <div className='actions'>
            <button className='button' disabled={act.busy}>
              {editor === 'new' ? 'Create device' : 'Save device'}
            </button>
            <button
              type='button'
              className='button secondary'
              onClick={() =>
                setEditor(null)}
            >
              Cancel
            </button>
          </div>
        </form>
      )}
      <Result state={list}>
        {(items) =>
          items.length === 0
            ? <p className='empty'>No {archived ? '' : 'active '}devices on this meter.</p>
            : (
              <ul className='records'>
                {items.map((d) => (
                  <li key={d.id}>
                    <span className='item-icon'>
                      <Cable size={16} />
                    </span>
                    <div>
                      <strong>{d.name}</strong>
                      <small>{d.id}{d.archived && ' · Archived'}</small>
                    </div>
                    {!meter.archived && (
                      <div className='item-actions'>
                        <button
                          className='text-button'
                          onClick={() => setEditor(d)}
                        >
                          Rename
                        </button>
                        <button
                          className='text-button'
                          disabled={act.busy}
                          onClick={() =>
                            void act.run(async () => {
                              await write(meterPath(meter.id) + '/devices/' + d.id, {
                                archived: !d.archived,
                              }, 'PATCH')
                              setVersion((v) => v + 1)
                            })}
                        >
                          {d.archived ? 'Restore' : 'Archive'}
                        </button>
                      </div>
                    )}
                  </li>
                ))}
              </ul>
            )}
      </Result>
      <Notice error={act.error} />
    </div>
  )
}
export function Meters(
  { meters, selected, changed, select }: {
    meters: Meter[]
    selected?: Meter
    changed: (id: string) => void
    select: (id: string) => void
  },
) {
  const [includeArchived, setIncludeArchived] = useState(false)
  const [edit, setEdit] = useState<Meter | 'new' | null>(null)
  const [confirm, setConfirm] = useState('')
  const act = useAction()
  const visible = meters.filter((m) => includeArchived || !m.archived)
  const toggle = (m: Meter) =>
    void act.run(async () => {
      await write(meterPath(m.id), { archived: !m.archived }, 'PATCH')
      setConfirm('')
      changed(m.id)
    })
  return (
    <>
      <PageTitle
        title='Meters & devices'
        actions={
          <button
            className='button'
            onClick={() => setEdit('new')}
          >
            <Plus size={17} />New meter
          </button>
        }
      >
        Manage the meters and equipment at this site.
      </PageTitle>
      {edit && (
        <MeterEditor
          key={edit === 'new' ? 'new' : edit.id}
          meter={edit === 'new' ? undefined : edit}
          saved={(id) => {
            setEdit(null)
            changed(id)
          }}
          close={() => setEdit(null)}
        />
      )}
      <section className='panel'>
        <Caption
          action={
            <label className='check'>
              <input
                type='checkbox'
                checked={includeArchived}
                onChange={(e) => setIncludeArchived(e.target.checked)}
              />Show archived meters
            </label>
          }
        >
          Meter directory
        </Caption>
        {!visible.length && (
          <p className='empty'>
            No {includeArchived ? '' : 'active '}meters. Create a meter to add readings.
          </p>
        )}
        <ul className='records'>
          {visible.map((m) => (
            <li className={selected?.id === m.id ? 'selected' : ''} key={m.id}>
              <span className='item-icon'>
                <SlidersHorizontal size={18} />
              </span>
              <button
                className='record-name'
                onClick={() => select(m.id)}
                aria-expanded={selected?.id === m.id}
              >
                <strong>{m.name}</strong>
                <small>{m.id}{m.archived && ' · Archived'}</small>
              </button>
              {m.location && (
                <span className='location'>
                  <MapPin size={14} />
                  {m.location}
                </span>
              )}
              <div className='item-actions'>
                <button
                  className='text-button'
                  onClick={() => setEdit(m)}
                >
                  <Pencil size={14} />Edit
                </button>
                <button
                  className='text-button'
                  disabled={act.busy}
                  onClick={() => m.archived ? toggle(m) : setConfirm(m.id)}
                >
                  {m.archived ? 'Restore' : 'Archive'}
                </button>
              </div>
              {confirm === m.id && (
                <div className='inline-confirm'>
                  Archive{' '}
                  {m.name}? New readings and device changes will stop. Historical data stays
                  accessible.<div className='actions'>
                    <button
                      className='button'
                      disabled={act.busy}
                      onClick={() => toggle(m)}
                    >
                      Confirm archive
                    </button>
                    <button className='button secondary' onClick={() => setConfirm('')}>Cancel</button>
                  </div>
                </div>
              )}
            </li>
          ))}
        </ul>
        <Notice error={act.error} />
      </section>
      {selected && (
        <section className='panel'>
          <div className='panel-heading'>
            <h2>{selected.name}</h2>
            <span className='state-tag'>{selected.archived ? 'Archived' : 'Active'}</span>
          </div>
          {!selected.latestStart && !selected.archived && (
            <NavAction path={'/data' + query({ meter: selected.id })}>
              Import or simulate readings
            </NavAction>
          )}
          <Devices key={selected.id} meter={selected} />
        </section>
      )}
    </>
  )
}
