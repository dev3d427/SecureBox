# Security Policy

## Supported Versions

| Version | Supported          |
| ------- | ------------------ |
| 1.0.x   | :white_check_mark: |

## Reporting a Vulnerability

If you discover a security vulnerability in SecureBox, please report it responsibly:

1. **Do NOT** open a public GitHub issue
2. Create a private security advisory via GitHub's Security tab
3. Or email details to the maintainer (if contact is available)

### What to Include

- Description of the vulnerability
- Steps to reproduce
- Potential impact
- Suggested fix (if any)

### Response Timeline

- Acknowledgment: within 48 hours
- Initial assessment: within 7 days
- Fix timeline: depends on severity

## Security Measures

SecureBox implements the following security measures:

### Encryption
- AES-256-GCM for symmetric encryption
- Argon2id for key derivation (memory-hard)
- RSA-4096 for asymmetric operations

### Database
- SQLCipher 4.x with AES-256
- Encrypted at rest

### Memory
- Sensitive data cleared after use
- No plaintext passwords stored

### Network
- Tor for anonymous file sharing
- No analytics or tracking
- No external network calls

## Disclaimer

This software is provided as-is without warranty. It has not been audited by professional security researchers. Use at your own risk.
