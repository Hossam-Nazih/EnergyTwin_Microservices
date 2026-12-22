package ma.emsi.energytwin.gateway;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import ma.emsi.energytwin.common.security.JwtTokenUtil;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

/**
 * Single point of JWT verification. Public paths pass through; every other request needs a valid
 * Bearer token. The verified identity is forwarded to services as X-User-Id / X-User-Roles
 * (incoming values of these headers are always overwritten, so a client cannot forge them).
 */
@Component
public class JwtAuthGlobalFilter implements GlobalFilter, Ordered {

    private static final List<String> PUBLIC_PREFIXES = List.of(
            "/api/auth/login", "/api/auth/register", "/api/auth/refresh", "/api/auth/logout",
            "/actuator/health", "/actuator/prometheus", "/swagger-ui", "/v3/api-docs",
            "/ws/");

    private final JwtTokenUtil jwt;

    public JwtAuthGlobalFilter(JwtTokenUtil jwt) {
        this.jwt = jwt;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest req = exchange.getRequest();
        String path = req.getURI().getPath();

        // strip identity headers a client might try to inject
        ServerHttpRequest.Builder b = req.mutate().headers(h -> {
            h.remove("X-User-Id");
            h.remove("X-User-Roles");
        });

        if (req.getMethod() == HttpMethod.OPTIONS || isPublic(path)) {
            return chain.filter(exchange.mutate().request(b.build()).build());
        }
        if (path.startsWith("/internal/")) {
            return reject(exchange, HttpStatus.FORBIDDEN, "Internal endpoints are not exposed");
        }

        String auth = req.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (auth == null || !auth.startsWith("Bearer ")) {
            return reject(exchange, HttpStatus.UNAUTHORIZED, "Missing bearer token");
        }
        try {
            Claims claims = jwt.parse(auth.substring(7));
            b.header("X-User-Id", claims.getSubject());
            b.header("X-User-Roles", String.join(",", JwtTokenUtil.roles(claims)));
            return chain.filter(exchange.mutate().request(b.build()).build());
        } catch (JwtException | IllegalArgumentException e) {
            return reject(exchange, HttpStatus.UNAUTHORIZED, "Invalid or expired token");
        }
    }

    private static boolean isPublic(String path) {
        return PUBLIC_PREFIXES.stream().anyMatch(path::startsWith);
    }

    private static Mono<Void> reject(ServerWebExchange ex, HttpStatus status, String message) {
        var res = ex.getResponse();
        res.setStatusCode(status);
        res.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        String body = "{\"timestamp\":\"%s\",\"status\":%d,\"error\":\"%s\",\"message\":\"%s\",\"path\":\"%s\"}"
                .formatted(Instant.now(), status.value(), status.getReasonPhrase(), message,
                        ex.getRequest().getURI().getPath());
        DataBuffer buf = res.bufferFactory().wrap(body.getBytes(StandardCharsets.UTF_8));
        return res.writeWith(Mono.just(buf));
    }

    @Override
    public int getOrder() {
        return -100;
    }
}
