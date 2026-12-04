# FORGE 1.0.0 — build notes

- Application ID: `com.joel.forge`
- Android requirement: Android 9 / API 28 or newer
- Target: Android 15 / API 35; the APK can also install on newer compatible Android versions.
- Native Android platform UI, offline storage, no runtime third-party libraries.
- Sleep launcher: standard 36 dp app icons, 48 sp clock, minimum 48 dp emergency-exit control in the top corner.

## Completed verification

- `assembleDebug`: passed.
- `testDebugUnitTest`: 24 tests, zero failures/errors/skips.
- `lintDebug`: passed with zero errors. Remaining warnings concern intentional compatibility attributes and English-only interface text.
- APK signature verification: passed, one signer, APK Signature Scheme v2.
- ZIP alignment verification: passed.
- Manifest inspection confirmed the correct application ID, version and SDK levels, with no internet, contacts, phone-state, microphone or call-log permission.

## Testing limits

The software-only emulator did not finish booting during the build session. No successful emulator UI or real-device test is claimed. Test installation, incoming/outgoing calls, Android widgets, and background accessibility behaviour on the actual iQOO before relying on bedtime restrictions. The app never promises tamper-proof or enterprise-level blocking.

## Repository delivery

Source is maintained at `https://github.com/joelop22/Forge`. GitHub Actions runs unit tests, Android lint, and APK compilation on updates to main. The initial write-access issue was resolved before this project was synced.

## Update signing

The accompanying private signing-backup archive preserves the development key used for the delivered APK. Keep it separate from this source repository. Future APK updates need the same key; otherwise Android requires uninstalling the previous build. Export app data before uninstalling.
