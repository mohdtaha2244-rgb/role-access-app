# Role Access

A small web app with user management, role management and role-based access.

- **Frontend:** React 19 (Vite), plain CSS
- **Backend:** Java 21, Spring Boot 4, Spring Security
- **Database:** SQLite (one file, created at the first start, nothing to install)

**Live app:** https://role-access-app.onrender.com/ (free server, so the first load can take a minute or more; it uses its own admin password, not the one below)

I built this with Claude Code as a 24-hour technical assignment.

## Run it

You need Java 21 or newer and Node.js 22 or newer.

```
cd frontend
npm install
npm run build

cd ../backend
./mvnw spring-boot:run        (Windows: mvnw.cmd spring-boot:run)
```

Open http://localhost:8080 and log in:

| Username | Password |
|---|---|
| `admin` | `Admin@12345` |

This password is only for the demo. Set the `ADMIN_PASSWORD` environment variable before the first start to use your own.

For development, run `npm run dev` in `frontend` while the backend is running, and open http://localhost:5173.

## Put it online

The `Dockerfile` builds the frontend and backend into one image, so any Docker host can run it (for example Render). Set `ADMIN_PASSWORD` there. On a free Render server the disk is temporary, so added users and roles are lost when the server sleeps or restarts, and the default Admin is created again.

## How each requirement is met

| Requirement | How it works | Where |
|---|---|---|
| Login page | The server checks the password and keeps the login in a session cookie that JavaScript cannot read | `LoginPage.jsx`, `LoginService.java` |
| Hashed passwords | BCrypt with a random salt. The real password is never stored or sent back | `SecurityConfig.java` |
| Default Admin | Created at the first start | `FirstStart.java` |
| Admin cannot be deleted | Two locks. The backend refuses, and a database trigger also refuses, even for SQL that does not go through the app | `AccessService.java`, `schema.sql` |
| Add roles | Name, description and permissions | `RolesPage.jsx`, `AccessService.java` |
| Add users with roles | One user can have several roles, and they can be changed later | `UsersPage.jsx`, `AccessService.java` |
| Role list based on the login | Users with any permission see all roles. Users without permissions see only their own roles | `AccessService.visibleRoles` |

## Permissions

| Permission | Allows |
|---|---|
| `VIEW_ALL_ROLES` | See all roles |
| `MANAGE_ROLES` | Add and delete roles |
| `MANAGE_USERS` | Add and delete users, and change their roles |

The starter roles are Admin (all three), Manager (`MANAGE_USERS`) and Employee (none).

Rules that the backend always checks:

- You cannot give a permission that you do not have, so a Manager cannot create an Admin.
- You cannot change or delete your own account.
- A role that is still in use cannot be deleted.
- Permissions are read from the database on every request, so a changed role or a deleted user counts at once.

## Tests

```
cd backend
./mvnw test
```

19 tests start the real app with an empty database and call it over HTTP. They cover login, password hashing, the Admin protection (including direct SQL), roles, users and access rules.

## Limits

- The database triggers stop SQL deletes. Someone who can open the server's files could still remove the trigger or the whole file.
- Not included yet: changing your own password, a limit on wrong login attempts, and HTTPS when you run it yourself (the live app has HTTPS from Render). A real launch would need these.
