package com.taha.roleaccess;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** All SQL about users. */
@Repository
class UserStore {

    /** Only used at login, to compare the typed password with the stored hash. */
    record Credentials(long id, String passwordHash) {
    }

    private final JdbcClient db;
    private final RoleStore roles;

    UserStore(JdbcClient db, RoleStore roles) {
        this.db = db;
        this.roles = roles;
    }

    List<User> all() {
        return db.sql("SELECT id FROM users ORDER BY is_primary_admin DESC, username").query(Long.class).list()
                .stream().map(id -> byId(id).orElseThrow()).toList();
    }

    Optional<User> byId(long id) {
        List<Role> userRoles = roles.ofUser(id);
        return db.sql("SELECT id, username, full_name, is_primary_admin FROM users WHERE id = ?").param(id)
                .query((row, n) -> new User(row.getLong("id"), row.getString("username"), row.getString("full_name"),
                        row.getBoolean("is_primary_admin"), userRoles))
                .optional();
    }

    Optional<Credentials> credentials(String username) {
        return db.sql("SELECT id, password_hash FROM users WHERE username = ?").param(username)
                .query((row, n) -> new Credentials(row.getLong("id"), row.getString("password_hash")))
                .optional();
    }

    boolean primaryAdminExists() {
        return db.sql("SELECT COUNT(*) FROM users WHERE is_primary_admin = 1").query(Integer.class).single() > 0;
    }

    long add(String username, String fullName, String passwordHash, boolean primaryAdmin, Collection<Long> roleIds) {
        long id = db.sql("""
                        INSERT INTO users (username, full_name, password_hash, is_primary_admin)
                        VALUES (?, ?, ?, ?) RETURNING id""")
                .params(username, fullName, passwordHash, primaryAdmin ? 1 : 0).query(Long.class).single();
        addRoles(id, roleIds);
        return id;
    }

    void replaceRoles(long userId, Collection<Long> roleIds) {
        db.sql("DELETE FROM user_roles WHERE user_id = ?").param(userId).update();
        addRoles(userId, roleIds);
    }

    void delete(long id) {
        db.sql("DELETE FROM users WHERE id = ?").param(id).update();
    }

    private void addRoles(long userId, Collection<Long> roleIds) {
        for (long roleId : Set.copyOf(roleIds)) {
            db.sql("INSERT INTO user_roles (user_id, role_id) VALUES (?, ?)").params(userId, roleId).update();
        }
    }
}
