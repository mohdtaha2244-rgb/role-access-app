CREATE TABLE IF NOT EXISTS users (
    id               INTEGER PRIMARY KEY AUTOINCREMENT,
    username         TEXT    NOT NULL UNIQUE COLLATE NOCASE,
    full_name        TEXT    NOT NULL,
    password_hash    TEXT    NOT NULL,
    is_primary_admin INTEGER NOT NULL DEFAULT 0 CHECK (is_primary_admin IN (0, 1))
);;

CREATE TABLE IF NOT EXISTS roles (
    id           INTEGER PRIMARY KEY AUTOINCREMENT,
    name         TEXT    NOT NULL UNIQUE COLLATE NOCASE,
    description  TEXT    NOT NULL DEFAULT '',
    is_protected INTEGER NOT NULL DEFAULT 0 CHECK (is_protected IN (0, 1))
);;

CREATE TABLE IF NOT EXISTS role_permissions (
    role_id    INTEGER NOT NULL REFERENCES roles (id) ON DELETE CASCADE,
    permission TEXT    NOT NULL,
    PRIMARY KEY (role_id, permission)
);;

CREATE TABLE IF NOT EXISTS user_roles (
    user_id INTEGER NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    role_id INTEGER NOT NULL REFERENCES roles (id) ON DELETE RESTRICT,
    PRIMARY KEY (user_id, role_id)
);;

-- There can be only one primary Admin
CREATE UNIQUE INDEX IF NOT EXISTS one_primary_admin ON users (is_primary_admin) WHERE is_primary_admin = 1;;

-- The database itself protects the primary Admin, even if someone runs DELETE without using our app
CREATE TRIGGER IF NOT EXISTS primary_admin_no_delete
BEFORE DELETE ON users WHEN OLD.is_primary_admin = 1
BEGIN
    SELECT RAISE(ABORT, 'The primary Admin cannot be deleted');
END;;

-- Without this, someone could first remove the "primary admin" mark and then delete the user
CREATE TRIGGER IF NOT EXISTS primary_admin_no_unmark
BEFORE UPDATE ON users WHEN OLD.is_primary_admin = 1 AND (NEW.is_primary_admin <> 1 OR NEW.id <> OLD.id)
BEGIN
    SELECT RAISE(ABORT, 'The primary Admin cannot lose its protection');
END;;

-- An Admin without the Admin role would be useless, so that link is protected too
CREATE TRIGGER IF NOT EXISTS primary_admin_keeps_role
BEFORE DELETE ON user_roles
WHEN (SELECT is_primary_admin FROM users WHERE id = OLD.user_id) = 1
 AND (SELECT is_protected FROM roles WHERE id = OLD.role_id) = 1
BEGIN
    SELECT RAISE(ABORT, 'The primary Admin must keep the Admin role');
END;;

CREATE TRIGGER IF NOT EXISTS protected_role_no_delete
BEFORE DELETE ON roles WHEN OLD.is_protected = 1
BEGIN
    SELECT RAISE(ABORT, 'The Admin role cannot be deleted');
END;;
