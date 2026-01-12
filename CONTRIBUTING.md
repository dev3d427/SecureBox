# Contributing to SecureBox

Thank you for your interest in contributing! SecureBox is an open-source project and we welcome contributions of all kinds.

## Ways to Contribute

### Code Contributions

We're looking for help with:

- **New Features**
  - Password breach checking (Have I Been Pwned integration)
  - Cloud backup (encrypted, optional)
  - Additional export formats (CSV, JSON)
  - Widgets for quick access

- **Improvements**
  - Performance optimizations
  - UI/UX enhancements
  - Additional unit tests
  - Code refactoring

- **Bug Fixes**
  - Check [open issues](https://github.com/dev3d427/SecureBox/issues) for bugs

### Non-Code Contributions

- **Translations** - Add a new language in `app/src/main/res/values-XX/strings.xml`
- **Documentation** - Improve README, code comments, or wiki
- **Testing** - Test on different devices and report issues
- **Design** - UI mockups, app icon improvements

## Development Setup

### Prerequisites

- Android Studio Hedgehog (2023.1.1) or newer
- JDK 17
- Android SDK 35

### Building

```bash
# Clone your fork
git clone https://github.com/YOUR_USERNAME/SecureBox.git
cd SecureBox

# Build debug APK
./gradlew assembleDebug

# Run tests
./gradlew test

# Run instrumented tests (requires device/emulator)
./gradlew connectedAndroidTest
```

### Project Structure

```
app/src/main/java/com/securebox/
├── crypto/          # Encryption (AES, RSA, TOTP, Argon2)
├── vault/           # Password vault (Room + SQLCipher)
├── notes/           # Private notes
├── secureshare/     # Tor-based file sharing
├── security/        # App security (root detection, etc.)
├── settings/        # App settings & backup
├── ui/              # Jetpack Compose UI
│   ├── screens/     # App screens
│   ├── components/  # Reusable components
│   └── theme/       # Colors, typography
└── logging/         # Logging system
```

## Code Style

- **Language**: Kotlin
- **Comments**: English only
- **Naming**:
  - Classes: `PascalCase`
  - Functions/variables: `camelCase`
  - Constants: `SCREAMING_SNAKE_CASE`
- **Documentation**: KDoc for public APIs
- **Formatting**: 4-space indentation, max 120 chars per line

## Pull Request Process

### 1. Fork & Branch

```bash
# Fork via GitHub, then:
git clone https://github.com/YOUR_USERNAME/SecureBox.git
cd SecureBox
git checkout -b feature/your-feature
```

### 2. Make Changes

- Keep changes focused (one feature/fix per PR)
- Write meaningful commit messages
- Add tests for new functionality
- Update documentation if needed

### 3. Test

```bash
# Build
./gradlew assembleDebug

# Run unit tests
./gradlew test

# Run on device
./gradlew installDebug
```

### 4. Submit PR

- Push to your fork
- Open Pull Request against `main`
- Describe your changes clearly
- Link related issues

### PR Checklist

- [ ] Code compiles without errors
- [ ] All tests pass
- [ ] No sensitive data in code
- [ ] Comments in English
- [ ] Follows code style guidelines

## Reporting Issues

### Bug Reports

Please include:
- Device model and Android version
- Steps to reproduce
- Expected vs actual behavior
- Screenshots/logs if applicable

Export logs: Settings > Debugging > Export Logs

### Feature Requests

- Describe the feature clearly
- Explain the use case
- Mockups/examples are helpful

## Security Vulnerabilities

**Do not open public issues for security vulnerabilities.**

See [SECURITY.md](SECURITY.md) for responsible disclosure.

## License

By contributing, you agree that your contributions will be licensed under the [MIT License](LICENSE).

## Questions?

Open a [GitHub Discussion](https://github.com/dev3d427/SecureBox/discussions) or create an issue.

---

Thank you for contributing to SecureBox!
