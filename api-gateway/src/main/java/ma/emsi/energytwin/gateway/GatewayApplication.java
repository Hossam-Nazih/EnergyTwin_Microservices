package ma.emsi.energytwin.gateway;

import ma.emsi.energytwin.common.security.JwtTokenUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class GatewayApplication {
    public static void main(String[] args) {
        SpringApplication.run(GatewayApplication.class, args);
    }

    @Bean
    JwtTokenUtil jwtTokenUtil(@Value("${energytwin.jwt.secret}") String secret) {
        return new JwtTokenUtil(secret);
    }
}
