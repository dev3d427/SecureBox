# Changelog

All notable changes to SecureBox will be documented in this file.

## [1.0.0-beta] - 2026-01-12

### Added
- AES-256-GCM encryption for files and text
- Password Vault with SQLCipher encryption
- Private Notes with Markdown support
- TOTP/2FA authenticator (RFC 6238)
- Password generator with strength analysis
- QR code generation and scanning
- Private Share - anonymous file transfer via Tor
- App lock with PIN and biometric support
- Encrypted backup with 12-word recovery phrase
- EXIF metadata viewer and stripper
- Multi-language support (English, German, French, Russian)

### Security
- AES-256-GCM with Argon2id key derivation
- SQLCipher 4.x for database encryption
- Secure memory handling
- Screenshot blocking option
- Clipboard auto-clear

---

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/).
