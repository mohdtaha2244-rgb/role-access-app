// The names come from Permission.java. The labels are what people read on the screen.
export const PERMISSIONS = {
  VIEW_ALL_ROLES: 'See all roles',
  MANAGE_ROLES: 'Add and delete roles',
  MANAGE_USERS: 'Add and delete users',
}

// You can only give a role if you have all of its permissions yourself. The backend checks this too.
export const canGive = (me, role) => role.permissions.every((p) => me.permissions.includes(p))
