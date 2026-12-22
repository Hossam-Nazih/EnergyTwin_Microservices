package ma.emsi.energytwin.auth.service;

import ma.emsi.energytwin.auth.dto.Dtos.*;
import ma.emsi.energytwin.auth.entity.RefreshToken;
import ma.emsi.energytwin.auth.entity.Role;
import ma.emsi.energytwin.auth.entity.User;
import ma.emsi.energytwin.auth.repository.RefreshTokenRepository;
import ma.emsi.energytwin.auth.repository.RoleRepository;
import ma.emsi.energytwin.auth.repository.UserRepository;
import ma.emsi.energytwin.common.security.JwtTokenUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class AuthService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository users;
    private final RoleRepository roles;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder encoder;
    private final JwtTokenUtil jwt;
    private final long accessTtl;
    private final long refreshTtl;

    public AuthService(UserRepository users, RoleRepository roles, RefreshTokenRepository refreshTokens,
                       PasswordEncoder encoder, JwtTokenUtil jwt,
                       @Value("${energytwin.jwt.access-ttl-seconds}") long accessTtl,
                       @Value("${energytwin.jwt.refresh-ttl-seconds}") long refreshTtl) {
        this.users = users;
        this.roles = roles;
        this.refreshTokens = refreshTokens;
        this.encoder = encoder;
        this.jwt = jwt;
        this.accessTtl = accessTtl;
        this.refreshTtl = refreshTtl;
    }

    @Transactional
    public UserDto register(RegisterRequest req) {
        if (users.existsByUsername(req.username()) || users.existsByEmail(req.email())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Username or email already used");
        }
        User u = new User(req.username(), req.email(), encoder.encode(req.password()));
        u.getRoles().add(roles.findByName("USER").orElseThrow());
        return toDto(users.save(u));
    }

    @Transactional
    public TokenResponse login(LoginRequest req) {
        User u = users.findByUsername(req.username())
                .filter(x -> encoder.matches(req.password(), x.getPasswordHash()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Bad credentials"));
        if (!u.isEnabled()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Account disabled");
        }
        return issueTokens(u);
    }

    /** Refresh tokens are single-use: the presented one is revoked and a new pair is returned. */
    @Transactional
    public TokenResponse refresh(RefreshRequest req) {
        RefreshToken rt = refreshTokens.findByTokenHash(sha256(req.refreshToken()))
                .filter(t -> !t.isRevoked() && t.getExpiresAt().isAfter(LocalDateTime.now()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid refresh token"));
        rt.revoke();
        User u = users.findById(rt.getUserId())
                .filter(User::isEnabled)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid refresh token"));
        return issueTokens(u);
    }

    /** Logout: the refresh token is cancelled on the server, so a copy of it can no longer be used. */
    @Transactional
    public void logout(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            return;
        }
        refreshTokens.findByTokenHash(sha256(refreshToken)).ifPresent(RefreshToken::revoke);
    }

    @Transactional(readOnly = true)
    public UserDto me(UUID userId) {
        return users.findById(userId).map(this::toDto)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }

    @Transactional(readOnly = true)
    public Page<UserDto> list(Pageable pageable) {
        return users.findAll(pageable).map(this::toDto);
    }

    @Transactional
    public UserDto setRoles(UUID id, Set<String> names) {
        User u = users.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        u.getRoles().clear();
        for (String n : names) {
            Role r = roles.findByName(n.toUpperCase())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown role " + n));
            u.getRoles().add(r);
        }
        return toDto(u);
    }

    /** Creates the first ADMIN account when a bootstrap password is configured. */
    @Transactional
    public void bootstrapAdmin(String password) {
        if (password == null || password.isBlank() || users.existsByUsername("admin")) {
            return;
        }
        User u = new User("admin", "admin@energytwin.local", encoder.encode(password));
        u.getRoles().add(roles.findByName("USER").orElseThrow());
        u.getRoles().add(roles.findByName("ADMIN").orElseThrow());
        users.save(u);
    }

    private TokenResponse issueTokens(User u) {
        List<String> roleNames = u.getRoles().stream().map(Role::getName).sorted().toList();
        String access = jwt.createAccessToken(u.getId().toString(), u.getUsername(), roleNames, accessTtl);
        byte[] raw = new byte[32];
        RANDOM.nextBytes(raw);
        String refresh = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        refreshTokens.save(new RefreshToken(u.getId(), sha256(refresh), LocalDateTime.now().plusSeconds(refreshTtl)));
        return new TokenResponse(access, refresh, "Bearer", accessTtl);
    }

    private UserDto toDto(User u) {
        return new UserDto(u.getId(), u.getUsername(), u.getEmail(),
                u.getRoles().stream().map(Role::getName).sorted().collect(Collectors.toList()), u.isEnabled());
    }

    private static String sha256(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
