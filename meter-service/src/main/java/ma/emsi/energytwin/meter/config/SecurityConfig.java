package ma.emsi.energytwin.meter.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import ma.emsi.energytwin.common.error.ErrorResponse;
import ma.emsi.energytwin.common.security.JwtBearerFilter;
import ma.emsi.energytwin.common.security.JwtTokenUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.util.stream.Collectors;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    JwtTokenUtil jwtTokenUtil(@Value("${energytwin.jwt.secret}") String secret) {
        return new JwtTokenUtil(secret);
    }

    @Bean
    SecurityFilterChain chain(HttpSecurity http, JwtTokenUtil jwt) throws Exception {
        http.csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(a -> a
                .requestMatchers("/error", "/actuator/health", "/actuator/info", "/actuator/prometheus", "/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").permitAll()
                .requestMatchers("/internal/**").permitAll()   // not reachable through the gateway
                .anyRequest().authenticated())
            .exceptionHandling(e -> e
                .authenticationEntryPoint((req, res, ex) -> write(req, res, 401, "Unauthorized", "Authentication required"))
                .accessDeniedHandler((req, res, ex) -> write(req, res, 403, "Forbidden", "Insufficient role")))
            .addFilterBefore(new JwtBearerFilter(jwt), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    static void write(HttpServletRequest req, HttpServletResponse res, int status, String error, String msg) throws IOException {
        res.setStatus(status);
        res.setContentType("application/json");
        res.getWriter().write("{\"timestamp\":\"%s\",\"status\":%d,\"error\":\"%s\",\"message\":\"%s\",\"path\":\"%s\"}"
                .formatted(java.time.Instant.now(), status, error, msg, req.getRequestURI()));
    }

    @RestControllerAdvice
    static class Errors {
        @ExceptionHandler(ResponseStatusException.class)
        ResponseEntity<ErrorResponse> status(ResponseStatusException e, HttpServletRequest r) {
            HttpStatus s = HttpStatus.valueOf(e.getStatusCode().value());
            return ResponseEntity.status(s).body(ErrorResponse.of(s.value(), s.getReasonPhrase(), e.getReason(), r.getRequestURI()));
        }

        @ExceptionHandler(MethodArgumentNotValidException.class)
        ResponseEntity<ErrorResponse> invalid(MethodArgumentNotValidException e, HttpServletRequest r) {
            String msg = e.getBindingResult().getFieldErrors().stream()
                    .map(f -> f.getField() + " " + f.getDefaultMessage()).collect(Collectors.joining("; "));
            return ResponseEntity.badRequest().body(ErrorResponse.of(400, "Bad Request", msg, r.getRequestURI()));
        }

        @ExceptionHandler(MaxUploadSizeExceededException.class)
        ResponseEntity<ErrorResponse> tooBig(HttpServletRequest r) {
            return ResponseEntity.status(413).body(ErrorResponse.of(413, "Payload Too Large", "File larger than 20 MB", r.getRequestURI()));
        }

        @ExceptionHandler(MissingServletRequestPartException.class)
        ResponseEntity<ErrorResponse> noPart(HttpServletRequest r) {
            return ResponseEntity.badRequest().body(ErrorResponse.of(400, "Bad Request", "Missing multipart part 'file'", r.getRequestURI()));
        }
    }
}
