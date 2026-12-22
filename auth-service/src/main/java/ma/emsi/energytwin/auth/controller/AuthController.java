package ma.emsi.energytwin.auth.controller;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import ma.emsi.energytwin.auth.dto.Dtos.*;
import ma.emsi.energytwin.auth.service.AuthService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.util.UUID;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    static final String COOKIE = "energytwin_refresh";

    private final AuthService service;
    private final boolean secureCookie;
    private final long refreshTtl;

    public AuthController(AuthService service,
                          @Value("${energytwin.cookie.secure:false}") boolean secureCookie,
                          @Value("${energytwin.jwt.refresh-ttl-seconds}") long refreshTtl) {
        this.service = service;
        this.secureCookie = secureCookie;
        this.refreshTtl = refreshTtl;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserDto register(@Valid @RequestBody RegisterRequest req) {
        return service.register(req);
    }

    /** The refresh token is also set as an HttpOnly cookie: a script in the page cannot read it. */
    @PostMapping("/login")
    public ResponseEntity<TokenResponse> login(@Valid @RequestBody LoginRequest req) {
        TokenResponse t = service.login(req);
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, cookie(t.refreshToken(), refreshTtl).toString()).body(t);
    }

    /** Reads the refresh token from the cookie (browser) or from the body (other clients). */
    @PostMapping("/refresh")
    public ResponseEntity<TokenResponse> refresh(@RequestBody(required = false) RefreshRequest req, HttpServletRequest http) {
        String fromCookie = cookieValue(http);
        String token = fromCookie != null ? fromCookie : req == null ? null : req.refreshToken();
        if (token == null || token.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid refresh token");
        }
        TokenResponse t = service.refresh(new RefreshRequest(token));
        // for a browser the new refresh token travels only in the cookie, never in the JSON a script could read
        TokenResponse body = fromCookie != null ? new TokenResponse(t.accessToken(), null, t.tokenType(), t.expiresIn()) : t;
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, cookie(t.refreshToken(), refreshTtl).toString()).body(body);
    }

    /** Cancels the refresh token on the server and deletes the cookie. */
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@RequestBody(required = false) RefreshRequest req, HttpServletRequest http) {
        String fromCookie = cookieValue(http);
        service.logout(fromCookie != null ? fromCookie : req == null ? null : req.refreshToken());
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie("", 0).toString()).build();
    }

    @GetMapping("/me")
    public UserDto me(Authentication auth) {
        return service.me(UUID.fromString(auth.getName()));
    }

    private ResponseCookie cookie(String value, long seconds) {
        return ResponseCookie.from(COOKIE, value).httpOnly(true).secure(secureCookie).sameSite("Strict")
                .path("/api/auth").maxAge(Duration.ofSeconds(seconds)).build();
    }

    private static String cookieValue(HttpServletRequest http) {
        if (http.getCookies() == null) {
            return null;
        }
        for (Cookie c : http.getCookies()) {
            if (COOKIE.equals(c.getName()) && !c.getValue().isBlank()) {
                return c.getValue();
            }
        }
        return null;
    }
}
