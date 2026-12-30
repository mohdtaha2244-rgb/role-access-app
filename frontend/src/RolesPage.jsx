import { useCallback, useEffect, useState } from 'react'
import { api } from './api'
import DeleteButton from './DeleteButton'
import { canGive, PERMISSIONS } from './permissions'

export default function RolesPage({ me, onError }) {
  const [roles, setRoles] = useState(null)
  const [message, setMessage] = useState(null)
  const showError = useCallback((text) => setMessage({ error: true, text }), [])

  const load = useCallback(
    () => api.roles().then(setRoles).catch((e) => onError(e, showError)),
    [onError, showError],
  )
  useEffect(() => { load() }, [load])

  const seesAll = me.permissions.length > 0
  const managesRoles = me.permissions.includes('MANAGE_ROLES')

  async function remove(role) {
    try {
      await api.deleteRole(role.id)
      setMessage({ text: `The role ${role.name} was deleted.` })
      await load()
    } catch (e) {
      onError(e, showError)
    }
  }

  return (
    <div className={managesRoles ? 'columns' : ''}>
      <section>
        <h1>{seesAll ? 'All roles' : 'Your roles'}</h1>
        <p className="hint">
          {seesAll ? 'Your permissions let you see every role in the system.'
            : 'You see only the roles that were given to you.'}
        </p>
        {message && <p className={message.error ? 'message error' : 'message'} role="status">{message.text}</p>}
        {!roles && !message && <p className="hint">Loading roles…</p>}
        <ul className="list">
          {roles?.map((role) => (
            <li key={role.id}>
              <div className="who">
                <strong>{role.name}</strong>
                {seesAll && me.roles.includes(role.name) && <span className="tag yours">Your role</span>}
                {role.isProtected && <span className="tag protected">Protected</span>}
                {role.description && <p>{role.description}</p>}
              </div>
              <p className="can">
                {role.permissions.length ? role.permissions.map((p) => PERMISSIONS[p]).join(' · ') : 'No extra permissions'}
              </p>
              {managesRoles && !role.isProtected && canGive(me, role) && (
                <div className="actions"><DeleteButton name={role.name} onDelete={() => remove(role)} /></div>
              )}
            </li>
          ))}
        </ul>
      </section>
      {managesRoles && (
        <AddRole me={me} onError={onError} onAdded={(role) => {
          setMessage({ text: `The role ${role.name} was added.` })
          load()
        }} />
      )}
    </div>
  )
}

const EMPTY = { name: '', description: '', permissions: [] }

function AddRole({ me, onAdded, onError }) {
  const [form, setForm] = useState(EMPTY)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  const toggle = (p) => setForm({
    ...form,
    permissions: form.permissions.includes(p) ? form.permissions.filter((x) => x !== p) : [...form.permissions, p],
  })

  async function submit(event) {
    event.preventDefault()
    setBusy(true)
    setError('')
    try {
      onAdded(await api.addRole(form))
      setForm(EMPTY)
    } catch (e) {
      onError(e, setError)
    } finally {
      setBusy(false)
    }
  }

  return (
    <form className="panel" onSubmit={submit}>
      <h2>Add a role</h2>
      {error && <p className="message error" role="alert">{error}</p>}
      <label>Role name
        <input value={form.name} maxLength={40} required onChange={(e) => setForm({ ...form, name: e.target.value })} />
      </label>
      <label>Description (optional)
        <input value={form.description} maxLength={200} onChange={(e) => setForm({ ...form, description: e.target.value })} />
      </label>
      <fieldset>
        <legend>This role can</legend>
        {Object.entries(PERMISSIONS).map(([key, label]) => (
          <label className="check" key={key}>
            <input type="checkbox" checked={form.permissions.includes(key)} disabled={!me.permissions.includes(key)} onChange={() => toggle(key)} />
            <span>{label}</span>
          </label>
        ))}
      </fieldset>
      <button className="button main" disabled={busy}>Add role</button>
    </form>
  )
}
