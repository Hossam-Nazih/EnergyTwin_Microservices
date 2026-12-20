package ma.emsi.energytwin.gateway;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.InetSocketAddress;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Fixed one-minute window per client address, with a much lower limit on login/register (password guessing).
 * In memory: correct for the single gateway instance of this project; several instances would need Redis.
 */
@Component
public class RateLimitGlobalFilter implements GlobalFilter, Ordered {

    private record Window(long minute, int count) {}

    private final int authLimit;
    private final int limit;
    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    public RateLimitGlobalFilter(@Value("${energytwin.rate-limit.auth-per-minute:30}") int authLimit,
                                 @Value("${energytwin.rate-limit.requests-per-minute:1200}") int limit) {
        this.authLimit = authLimit;
        this.limit = limit;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        if (exchange.getRequest().getMethod() == HttpMethod.OPTIONS || path.startsWith("/actuator/")) {
            return chain.filter(exchange);
        }
        boolean auth = path.equals("/api/auth/login") || path.equals("/api/auth/register");
        InetSocketAddress remote = exchange.getRequest().getRemoteAddress();
        String key = (auth ? "auth:" : "all:") + (remote == null ? "?" : remote.getHostString());
        long minute = System.currentTimeMillis() / 60_000;
        if (windows.size() > 10_000) windows.values().removeIf(w -> w.minute() < minute);
        Window w = windows.merge(key, new Window(minute, 1),
                (old, one) -> old.minute() == minute ? new Window(minute, old.count() + 1) : one);
        if (w.count() > (auth ? authLimit : limit)) {
            exchange.getResponse().setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
            exchange.getResponse().getHeaders().set("Retry-After", "60");
            return exchange.getResponse().setComplete();
        }
        return chain.filter(exchange);
    }

    @Override
    public int getOrder() {
        return -200;   // before the JWT check
    }
}
