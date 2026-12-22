package ma.emsi.energytwin.threshold.config;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import ma.emsi.energytwin.common.security.JwtTokenUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

import java.util.regex.Pattern;

@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private static final Pattern ALERT_TOPIC = Pattern.compile("/topic/alerts(/[A-Za-z0-9_-]+)?");   // every alert: administrators only
    private static final String USER_QUEUE = "/user/queue/alerts";                                     // the alerts of my own thresholds

    private final JwtTokenUtil jwt;

    private final String[] allowedOrigins;

    public WebSocketConfig(JwtTokenUtil jwt,
                           @Value("${energytwin.ws.allowed-origins:http://localhost:3000,http://localhost:5173}") String[] allowedOrigins) {
        this.jwt = jwt;
        this.allowedOrigins = allowedOrigins;
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic", "/queue");   // server -> client only, see the inbound checks below
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws/alerts")
                .setAllowedOrigins(allowedOrigins);
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(new ChannelInterceptor() {
            @Override
            public Message<?> preSend(Message<?> message, MessageChannel channel) {
                StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
                if (accessor == null) {
                    return message;
                }
                StompCommand command = accessor.getCommand();
                if (StompCommand.SEND.equals(command)) {
                    throw new AccessDeniedException("Clients may only subscribe");
                }
                if (StompCommand.SUBSCRIBE.equals(command)) {
                    String destination = accessor.getDestination();
                    if (accessor.getUser() == null || destination == null) {
                        throw new AccessDeniedException("Subscription refused");
                    }
                    boolean admin = accessor.getUser() instanceof org.springframework.security.core.Authentication a
                            && a.getAuthorities().stream().anyMatch(x -> x.getAuthority().equals("ROLE_ADMIN"));
                    boolean ok = USER_QUEUE.equals(destination) || (admin && ALERT_TOPIC.matcher(destination).matches());
                    if (!ok) {
                        throw new AccessDeniedException("Subscription refused");
                    }
                }
                // STOMP is the protocol's alias of CONNECT and must be checked the same way
                if (StompCommand.CONNECT.equals(command) || StompCommand.STOMP.equals(command)) {
                    String auth = accessor.getFirstNativeHeader("Authorization");
                    if (auth == null) {
                        auth = accessor.getFirstNativeHeader("authorization");
                    }
                    if (auth == null || !auth.startsWith("Bearer ")) {
                        throw new AccessDeniedException("Missing bearer token in STOMP CONNECT");
                    }
                    try {
                        Claims claims = jwt.parse(auth.substring(7));
                        var authorities = JwtTokenUtil.roles(claims).stream()
                                .map(r -> new SimpleGrantedAuthority("ROLE_" + r))
                                .toList();
                        accessor.setUser(new UsernamePasswordAuthenticationToken(claims.getSubject(), null, authorities));
                    } catch (JwtException | IllegalArgumentException e) {
                        throw new AccessDeniedException("Invalid or expired JWT in STOMP CONNECT");
                    }
                }
                return message;
            }
        });
    }
}

