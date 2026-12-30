package com.taha.roleaccess;

import java.util.List;
import java.util.Set;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The web addresses that the React app calls. Logout is handled by Spring Security (see SecurityConfig). */
@RestController
@RequestMapping("/api")
class ApiController {

    record LoginForm(@NotBlank(message = "Enter your username") String username,
                     @NotBlank(message = "Enter your password") String password) {
    }

    record RoleForm(@NotBlank(message = "Enter a role name")
                    @Size(max = 40, message = "The role name can have 40 characters at most") String name,
                    @Size(max = 200, message = "The description can have 200 characters at most") String description,
                    @NotNull(message = "Permissions are missing") Set<@NotNull Permission> permissions) {
    }

    record UserForm(@NotNull(message = "Enter a username")
                    @Pattern(regexp = "[A-Za-z0-9._-]{3,30}",
                            message = "The username needs 3 to 30 letters, numbers, dots, dashes or underscores")
                    String username,
                    @NotBlank(message = "Enter the full name")
                    @Size(max = 80, message = "The full name can have 80 characters at most") String fullName,
                    @NotNull(message = "Enter a password")
                    @Size(min = 8, max = 64, message = "The password needs 8 to 64 characters") String password,
                    @NotNull(message = "Choose at least one role")
                    @Size(min = 1, message = "Choose at least one role") Set<@NotNull Long> roleIds) {
    }

    record RolesForm(@NotNull(message = "Choose at least one role")
                     @Size(min = 1, message = "Choose at least one role") Set<@NotNull Long> roleIds) {
    }

    /** What the frontend needs to know about the logged-in user. */
    record Me(long id, String username, String fullName, List<String> roles, Set<Permission> permissions) {
        static Me of(User user) {
            return new Me(user.id(), user.username(), user.fullName(),
                    user.roles().stream().map(Role::name).toList(), user.permissions());
        }
    }

    private final LoginService logins;
    private final AccessService access;

    ApiController(LoginService logins, AccessService access) {
        this.logins = logins;
        this.access = access;
    }

    @PostMapping("/login")
    Me login(@Valid @RequestBody LoginForm form, HttpServletRequest request, HttpServletResponse response) {
        return Me.of(logins.login(form.username().strip(), form.password(), request, response));
    }

    @GetMapping("/me")
    Me me(Authentication login) {
        return Me.of(logins.current(login));
    }

    @GetMapping("/roles")
    List<Role> roles(Authentication login) {
        return access.visibleRoles(logins.current(login));
    }

    @PostMapping("/roles")
    @ResponseStatus(HttpStatus.CREATED)
    Role addRole(Authentication login, @Valid @RequestBody RoleForm form) {
        String description = form.description() == null ? "" : form.description().strip();
        return access.addRole(logins.current(login), form.name().strip(), description, form.permissions());
    }

    @DeleteMapping("/roles/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteRole(Authentication login, @PathVariable long id) {
        access.deleteRole(logins.current(login), id);
    }

    @GetMapping("/users")
    List<User> users(Authentication login) {
        return access.allUsers(logins.current(login));
    }

    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    User addUser(Authentication login, @Valid @RequestBody UserForm form) {
        return access.addUser(logins.current(login), form.username(), form.fullName().strip(), form.password(), form.roleIds());
    }

    @PutMapping("/users/{id}/roles")
    User changeRoles(Authentication login, @PathVariable long id, @Valid @RequestBody RolesForm form) {
        return access.changeRoles(logins.current(login), id, form.roleIds());
    }

    @DeleteMapping("/users/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteUser(Authentication login, @PathVariable long id) {
        access.deleteUser(logins.current(login), id);
    }
}
