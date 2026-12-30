package com.taha.roleaccess;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.http.HttpStatus.NOT_FOUND;

import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.List;
import java.util.Set;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The rules of the app: who may see, add and delete what. "me" is always the logged-in user. */
@Service
@Transactional
class AccessService {

    private final UserStore users;
    private final RoleStore roles;
    private final PasswordEncoder passwords;

    AccessService(UserStore users, RoleStore roles, PasswordEncoder passwords) {
        this.users = users;
        this.roles = roles;
        this.passwords = passwords;
    }

    // ---------- Roles ----------

    /** Role-based view: any permission shows every role, no permission shows only your own roles. */
    List<Role> visibleRoles(User me) {
        return me.permissions().isEmpty() ? me.roles() : roles.all();
    }

    Role addRole(User me, String name, String description, Set<Permission> permissions) {
        require(me, Permission.MANAGE_ROLES);
        requireNotMoreThanMine(me, permissions);
        if (roles.nameExists(name)) {
            throw new ApiException(CONFLICT, "A role with this name already exists");
        }
        return roles.byId(roles.add(name, description, false, permissions)).orElseThrow();
    }

    void deleteRole(User me, long id) {
        require(me, Permission.MANAGE_ROLES);
        Role role = findRole(id);
        if (role.isProtected()) {
            throw new ApiException(FORBIDDEN, "The Admin role is protected and cannot be deleted");
        }
        requireNotMoreThanMine(me, role.permissions());
        int count = roles.usersWithRole(id);
        if (count > 0) {
            throw new ApiException(CONFLICT, "This role is still used by " + count + (count == 1 ? " user" : " users"));
        }
        roles.delete(id);
    }

    // ---------- Users ----------

    List<User> allUsers(User me) {
        require(me, Permission.MANAGE_USERS);
        return users.all();
    }

    User addUser(User me, String username, String fullName, String password, Collection<Long> roleIds) {
        require(me, Permission.MANAGE_USERS);
        requireAssignable(me, roleIds);
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {      // BCrypt reads 72 bytes at most
            throw new ApiException(BAD_REQUEST, "The password is too long");
        }
        if (users.credentials(username).isPresent()) {
            throw new ApiException(CONFLICT, "This username is already taken");
        }
        return users.byId(users.add(username, fullName, passwords.encode(password), false, roleIds)).orElseThrow();
    }

    User changeRoles(User me, long userId, Collection<Long> roleIds) {
        User user = requireMayChange(me, userId, "The primary Admin is protected and its roles cannot be changed");
        requireAssignable(me, roleIds);
        users.replaceRoles(user.id(), roleIds);
        return users.byId(user.id()).orElseThrow();
    }

    void deleteUser(User me, long userId) {
        User user = requireMayChange(me, userId, "The primary Admin is protected and cannot be deleted");
        users.delete(user.id());
    }

    // ---------- Checks ----------

    private void require(User me, Permission permission) {
        if (!me.can(permission)) {
            throw new ApiException(FORBIDDEN, "You do not have permission to do this");
        }
    }

    /** You cannot give (or take away) power that you do not have. Stops a manager from making themselves Admin. */
    private void requireNotMoreThanMine(User me, Collection<Permission> permissions) {
        if (!me.permissions().containsAll(permissions)) {
            throw new ApiException(FORBIDDEN, "This includes a permission that you do not have");
        }
    }

    private void requireAssignable(User me, Collection<Long> roleIds) {
        roleIds.forEach(id -> requireNotMoreThanMine(me, findRole(id).permissions()));
    }

    private User requireMayChange(User me, long userId, String protectedMessage) {
        require(me, Permission.MANAGE_USERS);
        User user = users.byId(userId).orElseThrow(() -> new ApiException(NOT_FOUND, "User not found"));
        if (user.primaryAdmin()) {
            throw new ApiException(FORBIDDEN, protectedMessage);
        }
        if (user.id() == me.id()) {
            throw new ApiException(CONFLICT, "You cannot change or delete your own account");
        }
        requireNotMoreThanMine(me, user.permissions());
        return user;
    }

    private Role findRole(long id) {
        return roles.byId(id).orElseThrow(() -> new ApiException(NOT_FOUND, "Role not found"));
    }
}
