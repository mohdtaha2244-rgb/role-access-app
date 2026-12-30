package com.taha.roleaccess;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Starts the real app with an empty database and talks to it over HTTP, like a browser does. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class RoleAccessTests {

    static final String ADMIN_PASSWORD = "Test-admin-1";
    static final String PASSWORD = "Password-1";
    static final JsonMapper JSON = new JsonMapper();

    @DynamicPropertySource
    static void emptyDatabase(DynamicPropertyRegistry properties) {
        Path file = Path.of("target", "test-" + UUID.randomUUID() + ".db");
        properties.add("spring.datasource.url", () -> "jdbc:sqlite:" + file.toString().replace('\\', '/') + "?foreign_keys=on");
        properties.add("app.admin.password", () -> ADMIN_PASSWORD);
    }

    @Value("${local.server.port}") int port;
    @Autowired JdbcClient db;
    @Autowired PasswordEncoder passwords;
    @Autowired FirstStart firstStart;

    Browser admin;

    @BeforeEach
    void loginAsAdmin() {
        admin = new Browser();
        assertThat(admin.login("admin", ADMIN_PASSWORD).status).isEqualTo(200);
    }

    // ---------- 1. Login and passwords ----------

    @Test
    void loginWorksOnlyWithTheRightPassword() {
        assertThat(new Browser().login("admin", "wrong-password").status).isEqualTo(401);
        assertThat(new Browser().login("nobody", ADMIN_PASSWORD).status).isEqualTo(401);
        assertThat(new Browser().login("nobody", "x").error()).isEqualTo(new Browser().login("admin", "x").error());
        assertThat(new Browser().login("", "").status).isEqualTo(400);
        assertThat(new Browser().login("' OR 1=1 --", "x").status).isEqualTo(401);
    }

    @Test
    void nothingIsVisibleWithoutLogin() {
        Browser visitor = new Browser();
        for (String path : List.of("/api/me", "/api/roles", "/api/users")) {
            assertThat(visitor.get(path).status).as(path).isEqualTo(401);
        }
        assertThat(visitor.post("/api/roles", role("Hacker")).status).isEqualTo(401);
    }

    @Test
    void passwordsAreStoredOnlyAsAHashAndNeverSentOut() {
        long id = addUser("hash.user", roleId("Employee"));
        String stored = db.sql("SELECT password_hash FROM users WHERE id = ?").param(id).query(String.class).single();
        assertThat(stored).startsWith("$2").doesNotContain(PASSWORD);
        assertThat(passwords.matches(PASSWORD, stored)).isTrue();
        assertThat(admin.get("/api/users").text).doesNotContain("$2a$").doesNotContainIgnoringCase("password");
    }

    @Test
    void twoUsersWithTheSamePasswordHaveDifferentHashes() {
        long one = addUser("same.one", roleId("Employee"));
        long two = addUser("same.two", roleId("Employee"));
        assertThat(db.sql("SELECT COUNT(DISTINCT password_hash) FROM users WHERE id IN (?, ?)").params(one, two)
                .query(Integer.class).single()).isEqualTo(2);
    }

    @Test
    void logoutEndsTheSession() {
        assertThat(admin.post("/api/logout", "").status).isEqualTo(204);
        assertThat(admin.get("/api/me").status).isEqualTo(401);
    }

    @Test
    void changesNeedTheCsrfToken() {
        admin.sendCsrfToken = false;
        assertThat(admin.post("/api/roles", role("No token")).status).isEqualTo(403);
    }

    @Test
    void sessionIdChangesAtLoginAndTheCookieIsHidden() {
        Browser visitor = new Browser();
        Answer answer = visitor.login("admin", ADMIN_PASSWORD);
        assertThat(answer.cookies).anySatisfy(cookie ->
                assertThat(cookie).startsWith("JSESSIONID").contains("HttpOnly").containsIgnoringCase("SameSite=Strict"));
        String before = visitor.cookie("JSESSIONID");
        visitor.login("admin", ADMIN_PASSWORD);
        assertThat(visitor.cookie("JSESSIONID")).isNotEqualTo(before);
    }

    // ---------- 2. The primary Admin is protected ----------

    @Test
    void nobodyCanDeleteThePrimaryAdminInTheApp() {
        assertThat(admin.delete("/api/users/" + adminId()).status).isEqualTo(403);

        long secondAdmin = addUser("second.admin", roleId("Admin"));
        Browser second = browser("second.admin");
        assertThat(second.delete("/api/users/" + adminId()).status).isEqualTo(403);
        assertThat(second.put("/api/users/" + adminId() + "/roles", roleIds(roleId("Employee"))).status).isEqualTo(403);

        assertThat(admin.delete("/api/users/" + secondAdmin).status).isEqualTo(204);     // a normal admin can go
    }

    @Test
    void theDatabaseItselfRefusesToDeleteThePrimaryAdmin() {
        for (String attack : List.of(
                "DELETE FROM users WHERE is_primary_admin = 1",
                "DELETE FROM users",
                "UPDATE users SET is_primary_admin = 0",
                "UPDATE users SET id = 999 WHERE is_primary_admin = 1",
                "DELETE FROM user_roles WHERE user_id = (SELECT id FROM users WHERE is_primary_admin = 1)",
                "DELETE FROM roles WHERE is_protected = 1")) {
            assertThatThrownBy(() -> db.sql(attack).update()).as(attack).hasStackTraceContaining("SQLITE_CONSTRAINT");
        }
        assertThat(new Browser().login("admin", ADMIN_PASSWORD).json().get("roles").toString()).contains("Admin");
    }

    @Test
    void theAdminRoleCannotBeDeleted() {
        assertThat(admin.delete("/api/roles/" + roleId("Admin")).status).isEqualTo(403);
    }

    @Test
    void aRestartDoesNotCreateASecondAdmin() {
        firstStart.run(null);
        assertThat(db.sql("SELECT COUNT(*) FROM users WHERE is_primary_admin = 1").query(Integer.class).single()).isEqualTo(1);
    }

    // ---------- 3. Roles and users ----------

    @Test
    void adminAddsARoleAndAUserWithTwoRoles() {
        Answer added = admin.post("/api/roles", role("Auditor", "VIEW_ALL_ROLES"));
        assertThat(added.status).isEqualTo(201);
        long auditor = added.json().get("id").asLong();

        long id = addUser("two.roles", auditor, roleId("Employee"));
        JsonNode me = browser("two.roles").get("/api/me").json();
        assertThat(me.get("id").asLong()).isEqualTo(id);
        assertThat(me.get("roles").toString()).isEqualTo("[\"Auditor\",\"Employee\"]");
    }

    @Test
    void rolesOfAUserCanBeChangedAndCountAtOnce() {
        long id = addUser("moving.user", roleId("Employee"));
        Browser user = browser("moving.user");
        assertThat(user.get("/api/users").status).isEqualTo(403);
        assertThat(admin.put("/api/users/" + id + "/roles", roleIds(roleId("Manager"))).status).isEqualTo(200);
        assertThat(user.get("/api/users").status).isEqualTo(200);       // no new login needed
    }

    @Test
    void aDeletedUserIsOutAtOnce() {
        long id = addUser("leaving.user", roleId("Employee"));
        Browser user = browser("leaving.user");
        assertThat(admin.delete("/api/users/" + id).status).isEqualTo(204);
        assertThat(user.get("/api/roles").status).isEqualTo(401);
        assertThat(new Browser().login("leaving.user", PASSWORD).status).isEqualTo(401);
    }

    @Test
    void aRoleInUseCannotBeDeletedButAFreeOneCan() {
        long id = admin.post("/api/roles", role("Temporary")).json().get("id").asLong();
        long user = addUser("temp.user", id);
        assertThat(admin.delete("/api/roles/" + id).error()).contains("still used by 1 user");
        admin.delete("/api/users/" + user);
        assertThat(admin.delete("/api/roles/" + id).status).isEqualTo(204);
    }

    @Test
    void badFormsGetAClearMessage() {
        long employee = roleId("Employee");
        assertThat(admin.post("/api/roles", role("  ")).error()).isEqualTo("Enter a role name");
        assertThat(admin.post("/api/roles", role("mANAGER")).status).isEqualTo(409);
        assertThat(admin.post("/api/roles", role("Strange", "FLY")).status).isEqualTo(400);
        assertThat(admin.post("/api/users", user("a b", PASSWORD, employee)).status).isEqualTo(400);
        assertThat(admin.post("/api/users", user("short.pass", "1234567", employee)).error()).contains("8 to 64");
        assertThat(admin.post("/api/users", user("long.pass", "پ".repeat(40), employee)).error()).contains("too long");
        assertThat(admin.post("/api/users", user("no.role", PASSWORD)).error()).isEqualTo("Choose at least one role");
        assertThat(admin.post("/api/users", user("ghost.role", PASSWORD, 9999)).status).isEqualTo(404);
        assertThat(admin.post("/api/users", user("ADMIN", PASSWORD, employee)).status).isEqualTo(409);
        assertThat(admin.delete("/api/users/9999").status).isEqualTo(404);
    }

    // ---------- 4. Role-based view ----------

    @Test
    void theRoleListDependsOnWhoIsLoggedIn() {
        addUser("plain.employee", roleId("Employee"));
        admin.post("/api/roles", role("Viewer", "VIEW_ALL_ROLES"));
        addUser("plain.viewer", roleId("Viewer"));

        assertThat(roleNames(browser("plain.employee"))).containsExactly("Employee");
        assertThat(roleNames(admin)).contains("Admin", "Manager", "Employee", "Viewer");
        assertThat(roleNames(browser("plain.viewer"))).isEqualTo(roleNames(admin));
    }

    @Test
    void anEmployeeCannotUseTheAdminActions() {
        long id = addUser("curious.employee", roleId("Employee"));
        Browser employee = browser("curious.employee");
        assertThat(employee.get("/api/users").status).isEqualTo(403);
        assertThat(employee.post("/api/roles", role("Mine")).status).isEqualTo(403);
        assertThat(employee.post("/api/users", user("friend", PASSWORD, roleId("Employee"))).status).isEqualTo(403);
        assertThat(employee.put("/api/users/" + id + "/roles", roleIds(roleId("Admin"))).status).isEqualTo(403);
        assertThat(employee.delete("/api/users/" + adminId()).status).isEqualTo(403);
        assertThat(employee.delete("/api/roles/" + roleId("Manager")).status).isEqualTo(403);
    }

    @Test
    void aManagerCannotCreateSomeoneMorePowerful() {
        long managerId = addUser("the.manager", roleId("Manager"));
        long secondAdmin = addUser("another.admin", roleId("Admin"));
        Browser manager = browser("the.manager");

        assertThat(manager.post("/api/users", user("new.staff", PASSWORD, roleId("Employee"))).status).isEqualTo(201);
        assertThat(manager.post("/api/users", user("new.boss", PASSWORD, roleId("Admin"))).status).isEqualTo(403);
        assertThat(manager.put("/api/users/" + managerId + "/roles", roleIds(roleId("Admin"))).status).isEqualTo(409);
        assertThat(manager.delete("/api/users/" + secondAdmin).status).isEqualTo(403);
        assertThat(manager.post("/api/roles", role("Sneaky", "MANAGE_ROLES")).status).isEqualTo(403);
    }

    // ---------- Helpers ----------

    long adminId() {
        return db.sql("SELECT id FROM users WHERE is_primary_admin = 1").query(Long.class).single();
    }

    long roleId(String name) {
        return db.sql("SELECT id FROM roles WHERE name = ?").param(name).query(Long.class).single();
    }

    long addUser(String username, long... roleIds) {
        Answer answer = admin.post("/api/users", user(username, PASSWORD, roleIds));
        assertThat(answer.status).as(answer.text).isEqualTo(201);
        return answer.json().get("id").asLong();
    }

    Browser browser(String username) {
        Browser browser = new Browser();
        assertThat(browser.login(username, PASSWORD).status).isEqualTo(200);
        return browser;
    }

    List<String> roleNames(Browser browser) {
        return browser.get("/api/roles").json().valueStream().map(role -> role.get("name").asString()).toList();
    }

    static String role(String name, String... permissions) {
        return JSON.writeValueAsString(java.util.Map.of("name", name, "description", "", "permissions", permissions));
    }

    static String user(String username, String password, long... roleIds) {
        return JSON.writeValueAsString(java.util.Map.of("username", username, "fullName", "Test Person",
                "password", password, "roleIds", roleIds));
    }

    static String roleIds(long... ids) {
        return JSON.writeValueAsString(java.util.Map.of("roleIds", ids));
    }

    record Answer(int status, String text, List<String> cookies) {
        JsonNode json() {
            return JSON.readTree(text);
        }

        String error() {
            return json().get("error").asString();
        }
    }

    /** Keeps cookies and sends the CSRF token back, like the React app. */
    class Browser {
        final CookieManager cookies = new CookieManager();
        final HttpClient http = HttpClient.newBuilder().cookieHandler(cookies).build();
        boolean sendCsrfToken = true;

        Browser() {
            get("/api/me");     // the first answer brings the CSRF cookie
        }

        Answer login(String username, String password) {
            return post("/api/login", JSON.writeValueAsString(java.util.Map.of("username", username, "password", password)));
        }

        Answer get(String path) {
            return send("GET", path, "");
        }

        Answer post(String path, String body) {
            return send("POST", path, body);
        }

        Answer put(String path, String body) {
            return send("PUT", path, body);
        }

        Answer delete(String path) {
            return send("DELETE", path, "");
        }

        String cookie(String name) {
            return cookies.getCookieStore().getCookies().stream().filter(c -> c.getName().equals(name))
                    .map(java.net.HttpCookie::getValue).findFirst().orElse(null);
        }

        private Answer send(String method, String path, String body) {
            var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                    .header("Content-Type", "application/json")
                    .method(method, HttpRequest.BodyPublishers.ofString(body));
            if (sendCsrfToken && cookie("XSRF-TOKEN") != null) {
                request.header("X-XSRF-TOKEN", cookie("XSRF-TOKEN"));
            }
            try {
                HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
                return new Answer(response.statusCode(), response.body(), response.headers().allValues("Set-Cookie"));
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }
    }
}
