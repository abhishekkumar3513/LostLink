# ADR 003 · Revocable browser sessions

Accepted in Phase 2. A bearer JWT alone remains usable until expiration. LostLink requires immediate revocation on suspension, logout or password reset. Check a live refresh family and current roles in PostgreSQL after signature validation. This costs indexed reads and makes protected calls dependent on database availability. A server session would also work, but the selected JWT contract supports future non-browser clients.

Within a transaction, lock the user before consuming a one-time credential. This serializes rotation with password changes and suspension. A conditional update admits one consumer. A partial unique index prevents two live successors. A repeated refresh consumes no row, so revoke the family and return an empty result. Throwing a runtime exception inside the transaction would roll back that revocation. The controller translates the committed result to 401.

Keep BCrypt for low-entropy passwords and SHA-256 digests for uniformly random tokens. Access tokens stay in memory, refresh tokens in HttpOnly cookies. Use an explicit anti-CSRF header on cookie operations. Browser tabs coordinate through Web Locks. A failed rotation can require signing in again.

The approach follows [RFC 9700, section 4.14.2](https://www.rfc-editor.org/rfc/rfc9700.html#section-4.14.2) for rotation and replay response. See [OWASP CSRF guidance](https://cheatsheetseries.owasp.org/cheatsheets/Cross-Site_Request_Forgery_Prevention_Cheat_Sheet.html) for header-based protection.
