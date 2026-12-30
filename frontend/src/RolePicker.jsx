import { canGive } from './permissions'

/** Tick boxes to choose one or more roles. Roles above your own power are switched off. */
export default function RolePicker({ me, roles, chosen, onChange }) {
  const toggle = (id) => onChange(chosen.includes(id) ? chosen.filter((c) => c !== id) : [...chosen, id])
  return (
    <fieldset>
      <legend>Roles</legend>
      {roles.map((role) => (
        <label className="check" key={role.id}>
          <input type="checkbox" checked={chosen.includes(role.id)} disabled={!canGive(me, role)} onChange={() => toggle(role.id)} />
          <span>{role.name}{!canGive(me, role) && <small>Needs more permissions than you have</small>}</span>
        </label>
      ))}
    </fieldset>
  )
}
