package com.taha.roleaccess;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** A user without the password hash, so the hash can never leave the server by mistake. */
public record User(long id, String username, String fullName, boolean primaryAdmin, List<Role> roles) {

    public Set<Permission> permissions() {
        Set<Permission> all = EnumSet.noneOf(Permission.class);
        roles.forEach(role -> all.addAll(role.permissions()));
        return all;
    }

    public boolean can(Permission permission) {
        return permissions().contains(permission);
    }
}
