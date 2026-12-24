# Security Policy

## Reporting a Vulnerability
If you discover a security issue in **iRemindMe**, please open a private security advisory on GitHub at [github.com/dheeraz101/iRemindMe/security](https://github.com/dheeraz101/iRemindMe/security) rather than posting exploit details publicly.

## Security Architecture Highlights
- Local-first offline storage with no analytics or third-party tracking.
- Versioned backup encryption using `AES-256-GCM` (`IRMB` header, 210,000-iteration `PBKDF2WithHmacSHA256`, random salt & 96-bit nonce, AAD-bound header).
- Release signing credentials are supplied exclusively via CI/environment variables (`IREMINDME_*`), never committed to source control.
