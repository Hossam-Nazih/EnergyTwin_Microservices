package ma.emsi.energytwin.auth.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import ma.emsi.energytwin.auth.service.AuthService;
import ma.emsi.energytwin.common.security.JwtBearerFilter;
import ma.emsi.energytwin.common.security.JwtTokenUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.io.IOException;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    JwtTokenUtil jwtTokenUtil(@Value("${energytwin.jwt.secret}") String secret) {
        return new JwtTokenUtil(secret);
    }

    @Bean
    ApplicationRunner adminBootstrap(AuthService service, @Value("${energytwin.bootstrap-admin-password:}") String pwd) {
        return args -> service.bootstrapAdmin(pwd);
    }

    @Bean
    SecurityFilterChain chain(HttpSecurity http, JwtTokenUtil jwt) throws Exception {
        http.csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(a -> a
                .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/register", "/api/auth/refresh", "/api/auth/logout").permitAll()
                .requestMatchers("/error", "/actuator/health", "/actuator/info", "/actuator/prometheus", "/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").permitAll()
                .anyRequest().authenticated())
            .exceptionHandling(e -> e
                .authenticationEntryPoint((req, res, ex) -> writeError(req, res, 401, "Unauthorized", "Authentication required"))
                .accessDeniedHandler((req, res, ex) -> writeError(req, res, 403, "Forbidden", "Insufficient role")))
            .addFilterBefore(new JwtBearerFilter(jwt), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    static void writeError(HttpServletRequest req, HttpServletResponse res, int status, String error, String msg) throws IOException {
        res.setStatus(status);
        res.setContentType("application/json");
        res.getWriter().write("{\"timestamp\":\"%s\",\"status\":%d,\"error\":\"%s\",\"message\":\"%s\",\"path\":\"%s\"}"
                .formatted(java.time.Instant.now(), status, error, msg, req.getRequestURI()));
    }
}
