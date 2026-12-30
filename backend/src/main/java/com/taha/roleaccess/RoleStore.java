package com.taha.roleaccess;

import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** All SQL about roles. Values are always passed as parameters, which stops SQL injection. */
@Repository
class RoleStore {

    private final JdbcClient db;

    RoleStore(JdbcClient db) {
        this.db = db;
    }

    List<Role> all() {
        return db.sql("SELECT id FROM roles ORDER BY is_protected DESC, name").query(Long.class).list()
                .stream().map(id -> byId(id).orElseThrow()).toList();
    }

    List<Role> ofUser(long userId) {
        return db.sql("""
                        SELECT r.id FROM roles r JOIN user_roles ur ON ur.role_id = r.id
                        WHERE ur.user_id = ? ORDER BY r.is_protected DESC, r.name""")
                .param(userId).query(Long.class).list()
                .stream().map(id -> byId(id).orElseThrow()).toList();
    }

    Optional<Role> byId(long id) {
        Set<Permission> permissions = EnumSet.noneOf(Permission.class);
        db.sql("SELECT permission FROM role_permissions WHERE role_id = ?").param(id).query(String.class).list()
                .forEach(name -> permissions.add(Permission.valueOf(name)));
        return db.sql("SELECT id, name, description, is_protected FROM roles WHERE id = ?").param(id)
                .query((row, n) -> new Role(row.getLong("id"), row.getString("name"), row.getString("description"),
                        row.getBoolean("is_protected"), permissions))
                .optional();
    }

    boolean nameExists(String name) {
        return db.sql("SELECT COUNT(*) FROM roles WHERE name = ?").param(name).query(Integer.class).single() > 0;
    }

    int usersWithRole(long id) {
        return db.sql("SELECT COUNT(*) FROM user_roles WHERE role_id = ?").param(id).query(Integer.class).single();
    }

    long add(String name, String description, boolean isProtected, Collection<Permission> permissions) {
        long id = db.sql("INSERT INTO roles (name, description, is_protected) VALUES (?, ?, ?) RETURNING id")
                .params(name, description, isProtected ? 1 : 0).query(Long.class).single();
        for (Permission permission : Set.copyOf(permissions)) {
            db.sql("INSERT INTO role_permissions (role_id, permission) VALUES (?, ?)").params(id, permission.name()).update();
        }
        return id;
    }

    void delete(long id) {
        db.sql("DELETE FROM roles WHERE id = ?").param(id).update();
    }
}
