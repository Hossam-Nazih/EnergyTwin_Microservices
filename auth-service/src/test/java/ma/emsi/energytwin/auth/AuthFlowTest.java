package ma.emsi.energytwin.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthFlowTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private String body(String... kv) throws Exception {
        var m = new java.util.LinkedHashMap<String, String>();
        for (int i = 0; i < kv.length; i += 2) m.put(kv[i], kv[i + 1]);
        return json.writeValueAsString(m);
    }

    private JsonNode login(String user, String pwd) throws Exception {
        String res = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(body("username", user, "password", pwd)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(res);
    }

    @Test
    void registerLoginMeRefreshAndRoles() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(body("username", "alice", "email", "alice@example.com", "password", "s3cret-pass")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.roles[0]").value("USER"));

        // duplicate -> 409, weak input -> 400
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(body("username", "alice", "email", "x@example.com", "password", "s3cret-pass")))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(body("username", "bo", "email", "not-an-email", "password", "short")))
                .andExpect(status().isBadRequest());

        // wrong password -> 401
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(body("username", "alice", "password", "wrong-password")))
                .andExpect(status().isUnauthorized());

        JsonNode t = login("alice", "s3cret-pass");
        String access = t.get("accessToken").asText();
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk()).andExpect(jsonPath("$.username").value("alice"));

        // no token -> 401 ; USER on an ADMIN endpoint -> 403
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/users").header("Authorization", "Bearer " + access)).andExpect(status().isForbidden());

        // refresh token is single use
        String refresh = t.get("refreshToken").asText();
        mvc.perform(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON).content(body("refreshToken", refresh)))
                .andExpect(status().isOk());
        mvc.perform(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON).content(body("refreshToken", refresh)))
                .andExpect(status().isUnauthorized());

        // the browser flow: login sets an HttpOnly cookie, refresh works from the cookie without a body token,
        // and logout cancels the refresh token on the server
        var loginRes = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(body("username", "alice", "password", "s3cret-pass")))
                .andExpect(status().isOk()).andReturn().getResponse();
        String setCookie = loginRes.getHeader("Set-Cookie");
        org.junit.jupiter.api.Assertions.assertTrue(setCookie.contains("HttpOnly") && setCookie.contains("SameSite=Strict"), setCookie);
        jakarta.servlet.http.Cookie cookie = loginRes.getCookie("energytwin_refresh");
        var refreshed = mvc.perform(post("/api/auth/refresh").cookie(cookie))
                .andExpect(status().isOk()).andExpect(jsonPath("$.refreshToken").doesNotExist()).andReturn().getResponse();
        jakarta.servlet.http.Cookie newCookie = refreshed.getCookie("energytwin_refresh");
        mvc.perform(post("/api/auth/logout").cookie(newCookie)).andExpect(status().isNoContent());
        mvc.perform(post("/api/auth/refresh").cookie(newCookie)).andExpect(status().isUnauthorized());

        // bootstrap admin can list users and promote alice
        String admin = login("admin", "test-admin-password").get("accessToken").asText();
        String page = mvc.perform(get("/api/users").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String aliceId = null;
        for (JsonNode u : json.readTree(page).get("content")) if (u.get("username").asText().equals("alice")) aliceId = u.get("id").asText();
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/users/" + aliceId + "/roles")
                        .header("Authorization", "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roles\":[\"USER\",\"ADMIN\"]}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.roles.length()").value(2));
        assertEquals(2, 2);
    }
}
