package com.careertrack.gateway;

import com.careertrack.gateway.support.TestAuthServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;
import reactor.netty.DisposableServer;
import reactor.netty.http.server.HttpServer;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/** /api/career/** is limited per signed-in user, across every career path. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CareerRateLimitIntegrationTest {

    private static final TestAuthServer auth = new TestAuthServer();
    private static final AtomicInteger hits = new AtomicInteger();

    private static final DisposableServer careerMock = HttpServer.create()
            .host("127.0.0.1").port(0)
            .handle((req, res) -> {
                hits.incrementAndGet();
                return res.status(200).sendString(Mono.just("ok")).then();
            })
            .bindNow();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("CAREER_SERVICE_URL", () -> "http://127.0.0.1:" + careerMock.port());
        registry.add("AUTH_JWKS_URI", () -> auth.baseUrl() + "/.well-known/jwks.json");
        registry.add("AUTH_REVOCATIONS_URL", () -> auth.baseUrl() + "/internal/revocations");
        registry.add("REVOCATIONS_INTERNAL_API_KEY", () -> TestAuthServer.REVOCATIONS_KEY);
        registry.add("CAREER_RATE_CAPACITY", () -> "5");
        registry.add("CAREER_REFILL_TOKENS", () -> "5");
    }

    @AfterAll
    static void stop() {
        careerMock.disposeNow();
        auth.stop();
    }

    @LocalServerPort
    private int port;

    private WebTestClient.ResponseSpec get(String path, String token) {
        var spec = WebTestClient.bindToServer().baseUrl("http://127.0.0.1:" + port)
                .responseTimeout(Duration.ofSeconds(10)).build()
                .get().uri(path);
        return (token == null ? spec : spec.header("Authorization", "Bearer " + token)).exchange();
    }

    @Test
    void limitIsPerUserAcrossAllCareerPaths() {
        String busy = auth.accessToken(UUID.randomUUID());
        for (int i = 0; i < 5; i++) {
            get("/api/career/applications/" + i, busy).expectStatus().isOk();
        }
        int before = hits.get();

        // A different path does not get a fresh bucket.
        get("/api/career/cv/draft", busy).expectStatus().isEqualTo(429);
        assertThat(hits.get()).isEqualTo(before);

        // Another user is not affected.
        get("/api/career/cv/draft", auth.accessToken(UUID.randomUUID())).expectStatus().isOk();
    }

    @Test
    void requestsWithoutATokenAreRejectedBeforeTheLimit() {
        for (int i = 0; i < 8; i++) {
            get("/api/career/applications", null).expectStatus().isUnauthorized();
        }
    }
}
