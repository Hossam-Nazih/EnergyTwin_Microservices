package ma.emsi.energytwin.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.InetSocketAddress;

import static org.junit.jupiter.api.Assertions.*;

class GatewayFiltersTest {

    private static MockServerWebExchange post(String path, String ip) {
        return MockServerWebExchange.from(MockServerHttpRequest.post(path).remoteAddress(new InetSocketAddress(ip, 5000)));
    }

    @Test
    void loginIsLimitedPerAddress() {
        RateLimitGlobalFilter filter = new RateLimitGlobalFilter(3, 100);
        MockServerWebExchange last = null;
        for (int i = 0; i < 4; i++) {
            last = post("/api/auth/login", "10.0.0.1");
            filter.filter(last, e -> Mono.empty()).block();
        }
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, last.getResponse().getStatusCode());
        MockServerWebExchange other = post("/api/auth/login", "10.0.0.2");
        filter.filter(other, e -> Mono.empty()).block();
        assertNull(other.getResponse().getStatusCode());
    }

    @Test
    void requestIdIsCreatedAndReturned() {
        MockServerWebExchange ex = post("/api/buildings", "10.0.0.1");
        String[] forwarded = new String[1];
        new RequestIdGlobalFilter().filter(ex, e -> {
            forwarded[0] = e.getRequest().getHeaders().getFirst("X-Request-Id");
            return Mono.empty();
        }).block();
        assertNotNull(forwarded[0]);
        assertEquals(forwarded[0], ex.getResponse().getHeaders().getFirst("X-Request-Id"));
    }
}
