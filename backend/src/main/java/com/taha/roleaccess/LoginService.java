package com.taha.roleaccess;

import static org.springframework.http.HttpStatus.UNAUTHORIZED;

import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Service;

/** Checks the password and remembers the user in the server session. The session keeps only the user's id. */
@Service
class LoginService {

    private final UserStore users;
    private final PasswordEncoder passwords;
    private final SecurityContextRepository sessions;
    private final String dummyHash;

    LoginService(UserStore users, PasswordEncoder passwords, SecurityContextRepository sessions) {
        this.users = users;
        this.passwords = passwords;
        this.sessions = sessions;
        this.dummyHash = passwords.encode("no user has this password");
    }

    User login(String username, String password, HttpServletRequest request, HttpServletResponse response) {
        var found = users.credentials(username);
        // For an unknown username we still check a hash, so the answer takes the same time and tells nothing
        boolean correct = passwords.matches(password, found.map(UserStore.Credentials::passwordHash).orElse(dummyHash));
        if (found.isEmpty() || !correct) {
            throw new ApiException(UNAUTHORIZED, "Wrong username or password");
        }
        User user = users.byId(found.get().id()).orElseThrow();

        request.getSession(true);
        request.changeSessionId();      // a new session id after login stops session fixation attacks
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user.id(), null, List.of()));
        SecurityContextHolder.setContext(context);
        sessions.saveContext(context, request, response);
        return user;
    }

    /** Reads the user from the database on every request, so a changed role or a deleted user counts at once. */
    User current(Authentication login) {
        return users.byId((Long) login.getPrincipal())
                .orElseThrow(() -> new ApiException(UNAUTHORIZED, "Please log in again"));
    }
}
