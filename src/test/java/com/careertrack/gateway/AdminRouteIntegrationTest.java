package com.careertrack.gateway;

import com.careertrack.gateway.support.TestAuthServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;
import reactor.netty.DisposableServer;
import reactor.netty.http.server.HttpServer;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/** /api/admin/** needs a valid token here; Auth decides who is an ADMIN. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AdminRouteIntegrationTest {

    private static final TestAuthServer auth = new TestAuthServer();
    private static final AtomicInteger hits = new AtomicInteger();

    /** Answers 403 to "forbidden" like Auth does for a non-admin. */
    private static final DisposableServer authMock = HttpServer.create()
            .host("127.0.0.1").port(0)
            .handle((req, res) -> {
                hits.incrementAndGet();
                String authz = req.requestHeaders().get("Authorization");
                return res.status(req.uri().contains("forbidden") ? 403 : 200)
                        .header("X-Seen-Authorization", authz != null && authz.startsWith("Bearer ") ? "yes" : "no")
                        .sendString(Mono.just(req.method() + " " + req.uri())).then();
            })
            .bindNow();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("AUTH_SERVICE_URL", () -> "http://127.0.0.1:" + authMock.port());
        registry.add("AUTH_JWKS_URI", () -> auth.baseUrl() + "/.well-known/jwks.json");
        registry.add("AUTH_REVOCATIONS_URL", () -> auth.baseUrl() + "/internal/revocations");
        registry.add("REVOCATIONS_INTERNAL_API_KEY", () -> TestAuthServer.REVOCATIONS_KEY);
        registry.add("REVOCATIONS_POLL_INTERVAL", () -> "200ms");
        registry.add("ADMIN_RATE_CAPACITY", () -> "5");
        registry.add("ADMIN_REFILL_TOKENS", () -> "5");
    }

    @AfterAll
    static void stop() {
        authMock.disposeNow();
        auth.stop();
    }

    @LocalServerPort
    private int port;

    private WebTestClient.ResponseSpec call(HttpMethod method, String path, String token) {
        var spec = WebTestClient.bindToServer().baseUrl("http://127.0.0.1:" + port)
                .responseTimeout(Duration.ofSeconds(10)).build()
                .method(method).uri(path);
        return (token == null ? spec : spec.header("Authorization", "Bearer " + token)).exchange();
    }

    @Test
    void validTokenReachesAuthUnchanged() {
        String token = auth.accessToken(UUID.randomUUID());
        call(HttpMethod.GET, "/api/admin/users?query=jane&page=1", token)
                .expectStatus().isOk()
                .expectHeader().valueEquals("X-Seen-Authorization", "yes")
                .expectBody(String.class).isEqualTo("GET /api/admin/users?query=jane&page=1");
        call(HttpMethod.POST, "/api/admin/users/1/suspend", token)
                .expectStatus().isOk()
                .expectBody(String.class).isEqualTo("POST /api/admin/users/1/suspend");
    }

    @Test
    void authDecidesWhoIsAnAdministrator() {
        call(HttpMethod.GET, "/api/admin/forbidden", auth.accessToken(UUID.randomUUID()))
                .expectStatus().isForbidden();
    }

    @Test
    void badTokensNeverReachAuth() {
        UUID user = UUID.randomUUID();
        int before = hits.get();
        String[] tokens = {
                null, "not-a-jwt", auth.hs256(user), auth.unsigned(user),
                auth.withAttackerKey(user), auth.withUnknownKid(user),
                auth.accessToken(user, c -> c.claim("type", "REFRESH")),
                auth.accessToken(user, c -> c.expirationTime(Date.from(Instant.now().minusSeconds(120))))
        };
        for (String token : tokens) {
            call(HttpMethod.GET, "/api/admin/users", token).expectStatus().isUnauthorized();
        }
        assertThat(hits.get()).isEqualTo(before);
    }

    @Test
    void revokedSessionIsRejected() throws Exception {
        UUID user = UUID.randomUUID();
        String sid = UUID.randomUUID().toString();
        String token = auth.accessToken(user, c -> c.claim("sid", sid));
        call(HttpMethod.GET, "/api/admin/users", token).expectStatus().isOk();

        auth.revokeSession(user, sid);
        int polls = auth.revocationHits();
        for (int i = 0; i < 200 && auth.revocationHits() < polls + 2; i++) {
            Thread.sleep(25);
        }
        call(HttpMethod.GET, "/api/admin/users", token).expectStatus().isUnauthorized();
    }

    @Test
    void unusedMethodsAreNotRouted() {
        int before = hits.get();
        for (HttpMethod method : new HttpMethod[]{HttpMethod.PUT, HttpMethod.PATCH, HttpMethod.DELETE}) {
            call(method, "/api/admin/users/1", auth.accessToken(UUID.randomUUID())).expectStatus().isNotFound();
        }
        assertThat(hits.get()).isEqualTo(before);
    }

    @Test
    void limitIsPerUserAcrossAllAdminPaths() {
        String busy = auth.accessToken(UUID.randomUUID());
        for (int i = 0; i < 5; i++) {
            call(HttpMethod.GET, "/api/admin/users/" + i, busy).expectStatus().isOk();
        }
        call(HttpMethod.GET, "/api/admin/users/99", busy).expectStatus().isEqualTo(429);
        call(HttpMethod.GET, "/api/admin/users/99", auth.accessToken(UUID.randomUUID())).expectStatus().isOk();
    }
}
