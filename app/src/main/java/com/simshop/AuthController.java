package com.simshop;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Locale;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
class AuthController implements ApplicationRunner {

    // BCrypt reads at most 72 bytes, so longer passwords are refused rather than cut.
    record Registration(@NotBlank @Email @Size(max = 254) String email,
                        @NotNull @Size(min = 8, max = 64) String password) {
    }

    record Login(@NotBlank String email, @NotBlank String password) {
    }

    record Token(String token, String email, String role, Instant expiresAt) {
    }

    record User(long id, String email, String passwordHash, String role) {
    }

    private final JdbcClient db;
    private final PasswordEncoder passwords;
    private final JwtEncoder jwt;
    private final SimShopProperties props;
    private final String dummyHash;

    AuthController(JdbcClient db, PasswordEncoder passwords, JwtEncoder jwt, SimShopProperties props) {
        this.db = db;
        this.passwords = passwords;
        this.jwt = jwt;
        this.props = props;
        this.dummyHash = passwords.encode("no-such-user");
    }

    /** Creates the admin account, or resets its password to the configured one. */
    @Override
    public void run(ApplicationArguments args) {
        db.sql("""
                INSERT INTO users (email, password_hash, role) VALUES (:email, :hash, 'ADMIN')
                ON CONFLICT (email) DO UPDATE SET password_hash = excluded.password_hash, role = 'ADMIN'
                """)
                .param("email", normalise(props.adminEmail()))
                .param("hash", passwords.encode(props.adminPassword()))
                .update();
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    Token register(@Valid @RequestBody Registration body) {
        if (body.password().getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Password is too long");
        }
        String email = normalise(body.email());
        try {
            long id = db.sql("INSERT INTO users (email, password_hash, role) VALUES (?, ?, 'CUSTOMER') RETURNING id")
                    .params(email, passwords.encode(body.password()))
                    .query(Long.class).single();
            return issue(id, email, "CUSTOMER");
        } catch (DuplicateKeyException e) {
            throw ApiException.conflict("EMAIL_TAKEN", "An account with this email already exists");
        }
    }

    @PostMapping("/login")
    Token login(@Valid @RequestBody Login body) {
        var user = db.sql("SELECT id, email, password_hash, role FROM users WHERE email = ?")
                .param(normalise(body.email())).query(User.class).optional().orElse(null);
        // Always check a hash, so response time does not reveal which emails are registered.
        boolean matches = passwords.matches(body.password(), user == null ? dummyHash : user.passwordHash());
        if (user == null || !matches) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "BAD_CREDENTIALS", "Email or password is incorrect");
        }
        return issue(user.id(), user.email(), user.role());
    }

    private Token issue(long id, String email, String role) {
        Instant now = Instant.now();
        Instant expires = now.plus(props.tokenTtl());
        var claims = JwtClaimsSet.builder()
                .subject(Long.toString(id)).claim("role", role).issuedAt(now).expiresAt(expires).build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        return new Token(jwt.encode(JwtEncoderParameters.from(header, claims)).getTokenValue(), email, role, expires);
    }

    private static String normalise(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }
}
