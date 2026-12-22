package ma.emsi.energytwin.threshold;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.emsi.energytwin.common.events.AlertRaised;
import ma.emsi.energytwin.common.events.ForecastCreated;
import ma.emsi.energytwin.common.security.JwtTokenUtil;
import ma.emsi.energytwin.threshold.dto.Dtos.AlertDto;
import ma.emsi.energytwin.threshold.events.AlertEventPublisher;
import ma.emsi.energytwin.threshold.service.AlertEvaluator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ThresholdFlowTest {

    static final String SECRET = "dev-only-secret-change-me-dev-only-secret-change-me";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AlertEvaluator evaluator;
    @Autowired ma.emsi.energytwin.threshold.service.AlertOutbox outbox;
    @Autowired ma.emsi.energytwin.threshold.repository.AlertRepository alerts;

    @MockBean AlertEventPublisher publisher;
    @MockBean SimpMessagingTemplate messaging;

    String token(String userId, String... roles) {
        return "Bearer " + new JwtTokenUtil(SECRET).createAccessToken(userId, "user", List.of(roles), 600);
    }

    @Test
    void thresholdCrudIdempotentEvaluationAcknowledgeAndErrorCases() throws Exception {
        String userA = UUID.randomUUID().toString();
        String userB = UUID.randomUUID().toString();
        String tokenA = token(userA, "USER");
        String tokenB = token(userB, "USER");

        // Unauthenticated requests are rejected with 401
        mvc.perform(get("/api/thresholds")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/alerts")).andExpect(status().isUnauthorized());

        // Create threshold as user A -> 201
        String createdBody = mvc.perform(post("/api/thresholds")
                        .header("Authorization", tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"buildingId\":\"1\",\"name\":\"Peak kW\",\"value\":2.5,\"unit\":\"kW\",\"level\":\"CRITICAL\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.buildingId").value("1"))
                .andExpect(jsonPath("$.value").value(2.5))
                .andExpect(jsonPath("$.level").value("CRITICAL"))
                .andExpect(jsonPath("$.createdBy").value(userA))
                .andReturn().getResponse().getContentAsString();
        long thresholdId = json.readTree(createdBody).get("id").asLong();

        // Duplicate threshold name on same building -> 409
        mvc.perform(post("/api/thresholds")
                        .header("Authorization", tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"buildingId\":\"1\",\"name\":\"peak kw\",\"value\":3.0,\"unit\":\"kW\",\"level\":\"WARNING\"}"))
                .andExpect(status().isConflict());

        // User B cannot update or delete user A's threshold -> 403
        mvc.perform(put("/api/thresholds/" + thresholdId)
                        .header("Authorization", tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"buildingId\":\"1\",\"name\":\"Peak kW\",\"value\":2.0,\"unit\":\"kW\",\"level\":\"WARNING\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/thresholds/" + thresholdId)
                        .header("Authorization", tokenB))
                .andExpect(status().isForbidden());

        // Missing threshold -> 404
        mvc.perform(get("/api/thresholds/999999").header("Authorization", tokenA)).andExpect(status().isNotFound());
        mvc.perform(put("/api/thresholds/999999")
                        .header("Authorization", tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"buildingId\":\"1\",\"name\":\"Missing\",\"value\":2.0,\"unit\":\"kW\",\"level\":\"WARNING\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/thresholds/999999").header("Authorization", tokenA)).andExpect(status().isNotFound());

        // User A updates own threshold -> 200
        mvc.perform(put("/api/thresholds/" + thresholdId)
                        .header("Authorization", tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"buildingId\":\"1\",\"name\":\"Peak kW\",\"value\":2.0,\"unit\":\"kW\",\"level\":\"CRITICAL\",\"active\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value").value(2.0));

        // Forecast below threshold creates 0 alerts
        UUID lowForecastId = UUID.randomUUID();
        List<AlertDto> none = evaluator.evaluate(new ForecastCreated(
                UUID.randomUUID(), lowForecastId, "1", LocalDateTime.of(2024, 3, 1, 12, 0),
                1.5, "kW", 1.1, 1.9, "xgboost-v1"));
        assertEquals(0, none.size());

        // Forecast above threshold creates 1 alert, publishes AlertRaised, and pushes via WebSocket
        UUID highForecastId = UUID.randomUUID();
        ForecastCreated highEvent = new ForecastCreated(
                UUID.randomUUID(), highForecastId, "1", LocalDateTime.of(2024, 3, 1, 13, 0),
                3.4, "kW", 2.8, 4.0, "xgboost-v1");
        List<AlertDto> raised = evaluator.evaluate(highEvent);
        assertEquals(1, raised.size());
        long alertId = raised.get(0).id();

        verify(publisher, times(1)).alertRaised(any(AlertRaised.class));
        verify(messaging, times(1)).convertAndSend(eq("/topic/alerts"), any(AlertDto.class));
        verify(messaging, times(1)).convertAndSend(eq("/topic/alerts/1"), any(AlertDto.class));

        // Replay the same ForecastCreated -> idempotent (still 1 alert, no extra event/WS push)
        List<AlertDto> replayed = evaluator.evaluate(highEvent);
        assertEquals(0, replayed.size());
        verify(publisher, times(1)).alertRaised(any(AlertRaised.class));

        mvc.perform(get("/api/alerts")
                        .param("buildingId", "1")
                        .param("status", "OPEN")
                        .header("Authorization", tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].status").value("OPEN"));

        // Reading is limited to the owner too: user B sees no limit and no alert of user A, an ADMIN sees them
        mvc.perform(get("/api/alerts").header("Authorization", tokenB))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(0));
        mvc.perform(get("/api/thresholds").header("Authorization", tokenB))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/thresholds/" + thresholdId).header("Authorization", tokenB)).andExpect(status().isNotFound());
        mvc.perform(get("/api/alerts").header("Authorization", token(userB, "ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(1));
        verify(messaging, times(1)).convertAndSendToUser(eq(userA), eq("/queue/alerts"), any(AlertDto.class));

        // A limit in kW is never compared with a forecast in Wh
        assertEquals(0, evaluator.evaluate(new ForecastCreated(UUID.randomUUID(), UUID.randomUUID(), "1",
                LocalDateTime.of(2024, 3, 1, 13, 30), 5000.0, "Wh", 4000.0, 6000.0, "xgboost-v1")).size());

        // Only the threshold's owner (or an ADMIN) may acknowledge: 403, then 200, then 409
        mvc.perform(patch("/api/alerts/" + alertId + "/ack").header("Authorization", tokenB))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/alerts/" + alertId + "/ack").header("Authorization", tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACKNOWLEDGED"))
                .andExpect(jsonPath("$.ackBy").value(userA));
        mvc.perform(patch("/api/alerts/" + alertId + "/ack").header("Authorization", tokenA))
                .andExpect(status().isConflict());

        // an ADMIN may acknowledge somebody else's alert
        long second = evaluator.evaluate(new ForecastCreated(UUID.randomUUID(), UUID.randomUUID(), "1",
                LocalDateTime.of(2024, 3, 1, 14, 0), 3.0, "kW", 2.5, 3.5, "xgboost-v1")).get(0).id();
        mvc.perform(patch("/api/alerts/" + second + "/ack").header("Authorization", token(userB, "ADMIN")))
                .andExpect(status().isOk());

        // broker down: the alert is kept and its event is sent later
        doThrow(new IllegalStateException("broker down")).when(publisher).alertRaised(any(AlertRaised.class));
        evaluator.evaluate(new ForecastCreated(UUID.randomUUID(), UUID.randomUUID(), "1",
                LocalDateTime.of(2024, 3, 1, 15, 0), 3.0, "kW", 2.5, 3.5, "xgboost-v1"));
        assertEquals(1, alerts.findTop100ByEventPendingTrueOrderByIdAsc().size());
        doNothing().when(publisher).alertRaised(any(AlertRaised.class));
        outbox.flush();
        assertEquals(0, alerts.findTop100ByEventPendingTrueOrderByIdAsc().size());

        mvc.perform(patch("/api/alerts/999999/ack").header("Authorization", tokenB))
                .andExpect(status().isNotFound());

        // User A deletes own threshold -> 204
        mvc.perform(delete("/api/thresholds/" + thresholdId).header("Authorization", tokenA))
                .andExpect(status().isNoContent());
    }
}

