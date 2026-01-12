# SecureBox

[![License](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
[![Android](https://img.shields.io/badge/Android-8.0%2B-green.svg)](https://developer.android.com/about/versions/oreo)
[![Release](https://img.shields.io/github/v/release/dev3d427/SecureBox?include_prereleases)](https://github.com/dev3d427/SecureBox/releases)
[![Downloads](https://img.shields.io/github/downloads/dev3d427/SecureBox/total)](https://github.com/dev3d427/SecureBox/releases)
[![Ko-fi](https://img.shields.io/badge/Ko--fi-Support-ff5e5b?logo=ko-fi)](https://ko-fi.com/dev3d427)

A privacy-focused security toolkit for Android.

> **Beta Software** — This application is provided as-is without warranty of any kind.
> It has not been audited by security professionals. Use at your own risk.

## Features

| Feature | Description |
|---------|-------------|
| **File Encryption** | AES-256-GCM encryption for files of any size |
| **Text Encryption** | Encrypt text messages and clipboard content |
| **Password Vault** | Store passwords, API keys, and credentials securely |
| **Private Notes** | Encrypted markdown notes with folder organization |
| **2FA/TOTP** | Generate time-based one-time passwords (RFC 6238) |
| **Password Generator** | Customizable passwords with entropy analysis |
| **QR Scanner** | Scan and generate QR codes |
| **Private Share** | Anonymous file transfer via Tor hidden services |
| **App Lock** | PIN or biometric authentication |
| **Backup & Recovery** | Encrypted backups with 12-word recovery phrase |

## Security

### Cryptographic Standards

- **Encryption**: AES-256-GCM (authenticated encryption)
- **Key Derivation**: Argon2id (memory-hard, side-channel resistant)
- **Asymmetric**: RSA-4096 with OAEP-SHA256 padding
- **Database**: SQLCipher 4.x (256-bit AES)
- **Random**: `SecureRandom` for all cryptographic operations

### Privacy

- No analytics or tracking
- No network connections (except Private Share via Tor)
- No cloud sync or external services
- All data stored locally and encrypted

### App Protection

- Screenshot blocking in sensitive screens
- Root/Magisk detection
- Frida/Xposed detection
- Debugger detection
- App tampering detection

## Requirements

- Android 8.0 (API 26) or higher
- ~100 MB storage space
- Optional: Biometric hardware for fingerprint unlock

## Installation

### From Release

1. Download the latest APK from [Releases](https://github.com/dev3d427/SecureBox/releases)
2. Enable "Install from unknown sources" if prompted
3. Install and open the app

### Build from Source

```bash
# Clone the repository
git clone https://github.com/dev3d427/SecureBox.git
cd SecureBox

# Build debug APK
./gradlew assembleDebug

# Install on connected device
adb install app/build/outputs/apk/debug/app-debug.apk
```

## Usage

### First Launch

1. Set a master PIN (minimum 4 digits)
2. Optionally enable biometric unlock
3. Save your 12-word recovery phrase securely

### Password Vault

1. Tap "Password Vault" on home screen
2. Enter master password
3. Add entries with the + button
4. Long-press to copy passwords

### File Encryption

1. Tap "File Encryption"
2. Select file(s) to encrypt
3. Enter encryption password
4. Encrypted files saved with `.enc` extension

### Private Share

1. Tap "Private Share"
2. Select files to share
3. Start hosting (creates Tor hidden service)
4. Share the `.onion` link with recipient
5. Recipient needs Tor Browser or SecureBox to download

## Contributing

**Contributions are welcome!** This is an open-source project and we appreciate any help.

### How to Contribute

| Type | Description |
|------|-------------|
| **Bug Reports** | [Open an issue](https://github.com/dev3d427/SecureBox/issues/new) with steps to reproduce |
| **Feature Requests** | Suggest new features via [GitHub Issues](https://github.com/dev3d427/SecureBox/issues) |
| **Pull Requests** | Fork, code, and submit a PR - see [CONTRIBUTING.md](CONTRIBUTING.md) |
| **Translations** | Add new languages in `app/src/main/res/values-XX/strings.xml` |
| **Documentation** | Improve code comments, README, or add wiki pages |

### Good First Issues

New to the project? Look for issues labeled [`good first issue`](https://github.com/dev3d427/SecureBox/labels/good%20first%20issue).

See [CONTRIBUTING.md](CONTRIBUTING.md) for development setup and coding guidelines.

## Security Policy

See [SECURITY.md](SECURITY.md) for vulnerability reporting and security details.

## Changelog

See [CHANGELOG.md](CHANGELOG.md) for version history.

## License

This project is licensed under the MIT License - see [LICENSE](LICENSE) for details.

## Disclaimer

This software is provided for educational and personal use. The developers make no guarantees about the security of this application. Do not use for highly sensitive data without independent security review. The developers are not responsible for any data loss or security breaches.
