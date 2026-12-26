package ma.emsi.energytwin.meter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ma.emsi.energytwin.common.security.JwtTokenUtil;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MeterFlowTest {

    static final String SECRET = "dev-only-secret-change-me-dev-only-secret-change-me";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    String token(String... roles) {
        return "Bearer " + new JwtTokenUtil(SECRET).createAccessToken(UUID.randomUUID().toString(), "t", List.of(roles), 600);
    }

    @Test
    void importWithCausalImputationThenQueryAndWindow() throws Exception {
        String admin = token("USER", "ADMIN"), user = token("USER");

        mvc.perform(get("/api/buildings")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/buildings").header("Authorization", user).contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"B\",\"name\":\"Household\",\"stepMinutes\":60,\"unit\":\"kW\"}")).andExpect(status().isForbidden());

        String created = mvc.perform(post("/api/buildings").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"B\",\"name\":\"Household\",\"stepMinutes\":60,\"unit\":\"kW\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long id = json.readTree(created).get("id").asLong();
        mvc.perform(post("/api/buildings").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"B\",\"name\":\"Second house\",\"stepMinutes\":60,\"unit\":\"kW\"}")).andExpect(status().isCreated());

        // 02:00 has an empty value, 03:00 is absent: both must be forward-filled with 2.0 (never with the later 5.0)
        String csv = "timestamp,value\n2024-01-01T00:00:00,1.0\n2024-01-01T01:00:00,2.0\n2024-01-01T02:00:00,\n2024-01-01T04:00:00,5.0\n";
        var file = new MockMultipartFile("file", "b.csv", "text/csv", csv.getBytes());
        String job = mvc.perform(multipart("/api/data/import").file(file).param("buildingId", String.valueOf(id)).header("Authorization", user))
                .andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
        String jobId = json.readTree(job).get("jobId").asText();

        JsonNode j = null;
        for (int i = 0; i < 50; i++) {
            j = json.readTree(mvc.perform(get("/api/data/import/" + jobId).header("Authorization", user))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
            if (j.get("status").asText().equals("DONE") || j.get("status").asText().equals("FAILED")) break;
            Thread.sleep(100);
        }
        assertEquals("DONE", j.get("status").asText(), j.toString());
        assertEquals(4, j.get("rowsTotal").asInt());
        assertEquals(3, j.get("rowsImported").asInt());
        assertEquals(2, j.get("rowsImputed").asInt());

        JsonNode obs = json.readTree(mvc.perform(get("/api/observations").param("buildingId", String.valueOf(id)).header("Authorization", user))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("content");
        assertEquals(5, obs.size());
        assertEquals(2.0, obs.get(2).get("value").asDouble());
        assertTrue(obs.get(2).get("imputed").asBoolean());
        assertEquals(2.0, obs.get(3).get("value").asDouble());
        assertEquals(5.0, obs.get(4).get("value").asDouble());
        assertFalse(obs.get(4).get("imputed").asBoolean());

        mvc.perform(get("/api/buildings/" + id + "/quality").header("Authorization", user))
                .andExpect(jsonPath("$.observations").value(5)).andExpect(jsonPath("$.imputed").value(2));

        // window: last 3 values oldest first; 422 when more are requested than exist
        mvc.perform(get("/internal/buildings/" + id + "/window").param("w", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.values[0]").value(2.0)).andExpect(jsonPath("$.values[2]").value(5.0));
        mvc.perform(get("/internal/buildings/" + id + "/window").param("w", "10")).andExpect(status().isUnprocessableEntity());
        mvc.perform(get("/internal/buildings/9999/window").param("w", "3")).andExpect(status().isNotFound());

        // multi-column files keep every column as history for the forecaster
        String csv2 = "timestamp,Global_active_power,Voltage\n2024-02-01T00:00:00,1.5,240\n2024-02-01T01:00:00,2.5,\n2024-02-01T02:00:00,3.5,238\n";
        long id2 = json.readTree(mvc.perform(post("/api/buildings").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"H\",\"name\":\"H\",\"stepMinutes\":60,\"unit\":\"kW\"}")).andReturn().getResponse().getContentAsString()).get("id").asLong();
        mvc.perform(multipart("/api/data/import").file(new MockMultipartFile("file", "h.csv", "text/csv", csv2.getBytes()))
                .param("buildingId", String.valueOf(id2)).header("Authorization", user)).andExpect(status().isAccepted());
        Thread.sleep(800);
        mvc.perform(get("/internal/buildings/" + id2 + "/window").param("w", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.values[1]").value(2.5))                       // target = first column
                .andExpect(jsonPath("$.history.Global_active_power[2]").value(3.5))
                .andExpect(jsonPath("$.history.Voltage[1]").value(240.0))            // missing cell forward-filled
                .andExpect(jsonPath("$.history.Voltage[2]").value(238.0));

        // re-importing the same file adds nothing (existing timestamps are skipped)
        mvc.perform(multipart("/api/data/import").file(file).param("buildingId", String.valueOf(id)).header("Authorization", user))
                .andExpect(status().isAccepted());
        Thread.sleep(800);
        mvc.perform(get("/api/buildings/" + id + "/quality").header("Authorization", user)).andExpect(jsonPath("$.observations").value(5));

        // a file in Wh imported into a kW building (one reading per hour) is divided by 1000
        var wh = new MockMultipartFile("file", "wh.csv", "text/csv", "timestamp,value\n2024-03-01T00:00:00,1500\n".getBytes());
        mvc.perform(multipart("/api/data/import").file(wh).param("buildingId", String.valueOf(id)).param("unit", "Wh")
                .header("Authorization", user)).andExpect(status().isAccepted());
        Thread.sleep(800);
        mvc.perform(get("/api/observations").param("buildingId", String.valueOf(id)).param("from", "2024-03-01T00:00:00")
                .header("Authorization", user)).andExpect(jsonPath("$.content[0].value").value(1.5));
        mvc.perform(multipart("/api/data/import").file(wh).param("buildingId", String.valueOf(id)).param("unit", "litres")
                .header("Authorization", user)).andExpect(status().isBadRequest());

        // bad file -> FAILED job with a message
        var bad = new MockMultipartFile("file", "bad.csv", "text/csv", "foo\n1,2\n".getBytes());
        String badJob = json.readTree(mvc.perform(multipart("/api/data/import").file(bad).param("buildingId", String.valueOf(id)).header("Authorization", user))
                .andReturn().getResponse().getContentAsString()).get("jobId").asText();
        Thread.sleep(800);
        mvc.perform(get("/api/data/import/" + badJob).header("Authorization", user)).andExpect(jsonPath("$.status").value("FAILED"));
    }
}
