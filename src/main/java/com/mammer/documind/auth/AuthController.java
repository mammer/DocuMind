package com.mammer.documind.auth;

import com.mammer.documind.common.ConflictException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

@RestController
@RequestMapping("/api/auth")
class AuthController {

    record Credentials(@NotBlank @Email @Size(max = 254) String email,
                       @NotBlank @Size(min = 10, max = 72) String password) {
    }

    record TokenResponse(String accessToken, String tokenType, long expiresIn) {
    }

    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;
    private final JwtProperties props;

    AuthController(AppUserRepository users, PasswordEncoder passwordEncoder, JwtEncoder jwtEncoder, JwtProperties props) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
        this.props = props;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    TokenResponse register(@Valid @RequestBody Credentials credentials) {
        if (users.existsByEmailIgnoreCase(credentials.email())) {
            throw new ConflictException("An account with this email already exists");
        }
        var user = users.save(new AppUser(credentials.email().toLowerCase(), passwordEncoder.encode(credentials.password())));
        return issueToken(user);
    }

    @PostMapping("/login")
    TokenResponse login(@Valid @RequestBody Credentials credentials) {
        // Same error for unknown email and wrong password, so the endpoint does not reveal which accounts exist.
        var user = users.findByEmailIgnoreCase(credentials.email())
                .filter(u -> passwordEncoder.matches(credentials.password(), u.getPasswordHash()))
                .orElseThrow(() -> new BadCredentialsException("Invalid email or password"));
        return issueToken(user);
    }

    private TokenResponse issueToken(AppUser user) {
        var now = Instant.now();
        var claims = JwtClaimsSet.builder()
                .issuer(props.issuer())
                .subject(user.getId().toString())
                .issuedAt(now)
                .expiresAt(now.plus(props.ttl()))
                .claim("email", user.getEmail())
                .build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        var token = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new TokenResponse(token, "Bearer", props.ttl().toSeconds());
    }
}
