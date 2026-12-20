package ma.emsi.energytwin.threshold;

import ma.emsi.energytwin.common.security.JwtTokenUtil;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.messaging.converter.StringMessageConverter;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.stomp.*;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import java.lang.reflect.Type;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

/** /topic is server-to-client only: a logged-in user must not be able to inject alerts, and a token is mandatory. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class WebSocketSecurityTest {

    @LocalServerPort int port;
    @Autowired SimpMessagingTemplate server;

    private StompSession connect(String token) throws Exception {
        WebSocketStompClient client = new WebSocketStompClient(new StandardWebSocketClient());
        client.setMessageConverter(new StringMessageConverter());
        StompHeaders headers = new StompHeaders();
        if (token != null) headers.add("Authorization", "Bearer " + token);
        return client.connectAsync("ws://localhost:" + port + "/ws/alerts", new WebSocketHttpHeaders(), headers,
                new StompSessionHandlerAdapter() {}).get(5, TimeUnit.SECONDS);
    }

    private static String token() {
        return new JwtTokenUtil("dev-only-secret-change-me-dev-only-secret-change-me")
                .createAccessToken(UUID.randomUUID().toString(), "u", List.of("USER"), 600);
    }

    @Test
    void connectWithoutTokenIsRefused() {
        assertThrows(Exception.class, () -> connect(null));
    }

    @Test
    void clientsCannotPublishButReceiveServerAlerts() throws Exception {
        BlockingQueue<String> received = new LinkedBlockingQueue<>();
        StompSession listener = connect(token());
        listener.subscribe("/topic/alerts", new StompFrameHandler() {
            @Override public Type getPayloadType(StompHeaders headers) { return String.class; }
            @Override public void handleFrame(StompHeaders headers, Object payload) { received.add((String) payload); }
        });
        Thread.sleep(500);

        connect(token()).send("/topic/alerts", "FORGED");
        assertNull(received.poll(1, TimeUnit.SECONDS), "a client message reached the subscribers");

        server.convertAndSend("/topic/alerts", "REAL");
        assertEquals("REAL", received.poll(5, TimeUnit.SECONDS));
    }
}
