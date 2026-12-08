package com.careertrack.gateway;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;
import reactor.netty.DisposableServer;
import reactor.netty.http.server.HttpServer;

/** Forgot / reset password are public, and limited per client like login. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PasswordResetRateLimitIntegrationTest {

    private static final DisposableServer authMock = HttpServer.create()
            .host("127.0.0.1")
            .port(0)
            .route(routes -> routes
                    .post("/api/auth/forgot-password",
                            (request, response) -> response.status(200).sendString(Mono.just("sent")))
                    .post("/api/auth/reset-password",
                            (request, response) -> response.status(200).sendString(Mono.just("reset"))))
            .bindNow();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("AUTH_SERVICE_URL", () -> "http://127.0.0.1:" + authMock.port());
        registry.add("AUTH_PASSWORD_RESET_RATE_CAPACITY", () -> "2");
        registry.add("AUTH_PASSWORD_RESET_REFILL_TOKENS", () -> "2");
    }

    @LocalServerPort
    private int gatewayPort;

    @AfterAll
    static void stopMock() {
        authMock.disposeNow();
    }

    private WebTestClient client() {
        return WebTestClient.bindToServer().baseUrl("http://127.0.0.1:" + gatewayPort).build();
    }

    @Test
    void forgotPasswordIsPublicThenLimited() {
        expectLimitAfterTwo("/api/auth/forgot-password");
    }

    @Test
    void resetPasswordIsPublicThenLimited() {
        expectLimitAfterTwo("/api/auth/reset-password");
    }

    private void expectLimitAfterTwo(String path) {
        WebTestClient client = client();
        for (int i = 0; i < 2; i++) {
            client.post().uri(path).exchange().expectStatus().isOk();
        }
        client.post().uri(path).exchange()
                .expectStatus().isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
    }
}
