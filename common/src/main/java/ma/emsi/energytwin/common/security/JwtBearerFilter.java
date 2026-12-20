package ma.emsi.energytwin.common.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Defence in depth: every servlet-based service re-validates the JWT even though the gateway already did.
 * Principal = user id (JWT subject); authorities = ROLE_<role>.
 */
public class JwtBearerFilter extends OncePerRequestFilter {

    private final JwtTokenUtil jwt;

    public JwtBearerFilter(JwtTokenUtil jwt) {
        this.jwt = jwt;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String h = req.getHeader("Authorization");
        if (h != null && h.startsWith("Bearer ")) {
            try {
                Claims c = jwt.parse(h.substring(7));
                var authorities = JwtTokenUtil.roles(c).stream()
                        .map(r -> new SimpleGrantedAuthority("ROLE_" + r)).toList();
                SecurityContextHolder.getContext().setAuthentication(
                        new UsernamePasswordAuthenticationToken(c.getSubject(), null, authorities));
            } catch (JwtException | IllegalArgumentException ignored) {
                // stays unauthenticated -> entry point answers 401
            }
        }
        chain.doFilter(req, res);
    }
}
