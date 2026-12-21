package ma.emsi.energytwin.forecast;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ma.emsi.energytwin.common.events.ObservationsImported;
import ma.emsi.energytwin.common.security.JwtTokenUtil;
import ma.emsi.energytwin.forecast.client.AiInferenceClient;
import ma.emsi.energytwin.forecast.client.MeterClient;
import ma.emsi.energytwin.forecast.dto.Dtos.*;
import ma.emsi.energytwin.forecast.service.ForecastService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.verify;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ForecastFlowTest {

    static final String SECRET = "dev-only-secret-change-me-dev-only-secret-change-me";
    static final LocalDateTime LAST = LocalDateTime.of(2024, 3, 1, 10, 0);

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired ForecastService service;
    @MockBean MeterClient meter;
    @MockBean AiInferenceClient ai;
    @Autowired ma.emsi.energytwin.forecast.service.ForecastService forecasts;

    String auth() {
        return "Bearer " + new JwtTokenUtil(SECRET).createAccessToken(UUID.randomUUID().toString(), "t", List.of("USER"), 600);
    }

    MeterWindow window() {
        return new MeterWindow(7L, "B", 60, "kW", List.of(LAST.minusHours(1), LAST), List.of(1.0, 2.0),
                Map.of("Global_active_power", List.of(1.0, 2.0)));
    }

    AiResponse aiAnswer(double value) {
        return new AiResponse("B-bigru_attention-abc", LAST, LAST.plusHours(1), 60, value, "kW", List.of(value - 0.5, value + 0.5), false, 3.4);
    }

    String body(String s) { return s; }

    @Test
    void predictStoreCompareAndAccuracy() throws Exception {
        when(meter.window(anyLong(), anyInt())).thenReturn(window());
        when(ai.predict(any())).thenReturn(aiAnswer(2.5));

        mvc.perform(post("/api/predictions").contentType(MediaType.APPLICATION_JSON).content("{\"buildingId\":7}"))
                .andExpect(status().isUnauthorized());

        String res = mvc.perform(post("/api/predictions").header("Authorization", auth()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"buildingId\":7,\"model\":\"bigru_attention\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.predictedValue").value(2.5))
                .andExpect(jsonPath("$.intervalLow").value(2.0))
                .andExpect(jsonPath("$.alertRaised").value(false))
                .andExpect(jsonPath("$.model").value("bigru_attention"))
                .andReturn().getResponse().getContentAsString();
        String id = json.readTree(res).get("id").asText();

        mvc.perform(get("/api/predictions/" + id).header("Authorization", auth())).andExpect(status().isOk());
        mvc.perform(get("/api/predictions/" + UUID.randomUUID()).header("Authorization", auth())).andExpect(status().isNotFound());
        mvc.perform(get("/api/predictions").param("buildingId", "7").header("Authorization", auth()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(1));

        // unknown model -> 400
        mvc.perform(post("/api/predictions").header("Authorization", auth()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"buildingId\":7,\"model\":\"prophet\"}")).andExpect(status().isBadRequest());

        // compare: two different models on the same window
        when(ai.predict(any())).thenReturn(aiAnswer(2.5)).thenReturn(aiAnswer(3.0));
        mvc.perform(post("/api/predictions/compare").header("Authorization", auth()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"buildingId\":7,\"modelA\":\"bigru_attention\",\"modelB\":\"gru\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.differenceAbs").value(0.5));

        // the real value arrives (ObservationsImported) -> error computed, accuracy available
        when(meter.values(anyLong(), any(), any())).thenReturn(List.of(new MeterObservation(LAST.plusHours(1), 2.0)));
        int filled = service.fillActuals(new ObservationsImported(UUID.randomUUID(), UUID.randomUUID(), 7L, LAST, LAST.plusHours(2), 3, 0));
        assertEquals(3, filled);   // the 3 forecasts made for LAST+1h (one predict + two compare)
        mvc.perform(get("/api/predictions/" + id).header("Authorization", auth()))
                .andExpect(jsonPath("$.actualValue").value(2.0)).andExpect(jsonPath("$.absError").value(0.5));
        mvc.perform(get("/api/predictions/accuracy").param("buildingId", "7").header("Authorization", auth()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.n").value(3))
                .andExpect(jsonPath("$.byModel.bigru_attention.n").value(2)).andExpect(jsonPath("$.byModel.gru.n").value(1));
    }

    /** Building A needs 1009 steps (one week); a building with less, such as hourly B, is served with 169. */
    @Test
    void asksForTheLongWindowAndFallsBackToTheShortOne() {
        doThrow(new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Not enough observations"))
                .when(meter).window(1L, 1100);
        when(meter.window(1L, 169)).thenReturn(window());
        when(ai.predict(any())).thenReturn(aiAnswer(2.5));
        forecasts.predict(1L, "bigru_attention");
        verify(meter).window(1L, 1100);
        verify(meter).window(1L, 169);
    }

    @Test
    void downstreamErrorsKeepTheirStatus() throws Exception {
        doThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Building 99 not found")).when(meter).window(anyLong(), anyInt());
        mvc.perform(post("/api/predictions").header("Authorization", auth()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"buildingId\":99}")).andExpect(status().isNotFound());

        doThrow(new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Not enough observations")).when(meter).window(anyLong(), anyInt());
        mvc.perform(post("/api/predictions").header("Authorization", auth()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"buildingId\":7}")).andExpect(status().isUnprocessableEntity());
    }
}
