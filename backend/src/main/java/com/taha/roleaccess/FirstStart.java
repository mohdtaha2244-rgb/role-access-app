package com.taha.roleaccess;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** On the first start the database is empty, so we add the primary Admin and three starter roles. */
@Component
class FirstStart implements ApplicationRunner {

    private final UserStore users;
    private final RoleStore roles;
    private final PasswordEncoder passwords;
    private final String username;
    private final String password;

    FirstStart(UserStore users, RoleStore roles, PasswordEncoder passwords,
               @Value("${app.admin.username}") String username, @Value("${app.admin.password}") String password) {
        this.users = users;
        this.roles = roles;
        this.passwords = passwords;
        this.username = username;
        this.password = password;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (users.primaryAdminExists()) {
            return;
        }
        long admin = roles.add("Admin", "Full access to users and roles", true, EnumSet.allOf(Permission.class));
        roles.add("Manager", "Adds users and gives them roles", false, Set.of(Permission.MANAGE_USERS));
        roles.add("Employee", "Sees only their own roles", false, Set.of());
        users.add(username, "Primary Admin", passwords.encode(password), true, List.of(admin));
    }
}
