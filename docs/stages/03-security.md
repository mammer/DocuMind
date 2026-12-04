# Stage 3: security

Goal: accounts, stateless JWT authentication, and data that belongs to one user only.

- `POST /api/auth/register` and `POST /api/auth/login` return a signed JWT (HS256, 1 hour by default).
  Every other endpoint needs `Authorization: Bearer <token>`.
- Tokens are issued and checked with Spring Security's own OAuth2 resource server and Nimbus.
  No hand-written filter parses headers, and the issuer claim is validated along with the signature and expiry.
- Passwords are stored with BCrypt. Login answers the same way for an unknown email and a wrong password.
- The signing key comes from `DOCUMIND_JWT_SECRET` (base64, at least 32 bytes). If it is missing, the app
  generates a random key and logs a warning, so a local run works without a secret ever being committed.
- Knowledge bases now have an `owner_id`. Every query goes through `findByIdAndOwnerId`, and another
  user's data answers 404, not 403, so ids cannot be probed.
- Migration `V2` adds the column. Rows from stage 1 had no owner, and the migration deletes them on purpose;
  the comment in the SQL explains why.

Tests: register, login (case-insensitive email), duplicate email (409), wrong password vs unknown email
(identical body), forged token (401), short password (400), and a second user who cannot see the first
user's knowledge bases.
