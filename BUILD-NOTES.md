# FORGE 1.1.0 — UI redesign

Application ID remains `com.joel.forge`; versionCode increases from 1 to 2. Existing schedules, focus records, rules, goals and backups use the same data model. Theme is an optional `theme` preference inside the same saved document; older backups follow System by default.

The redesign adds a three-destination floating capsule, a new native vector/adaptive logo, slate/lavender glass styling, Light/Dark/System appearance, redesigned native widgets and compact bedtime shortcuts. No new sensitive permission is added. The opt-in accessibility guard and calling exemptions are preserved.

Validation includes the original planning tests, theme/contrast checks, Android activity navigation and theme persistence checks, widget inflation and touch-target sizing, sleep-mode emergency exit, and actual rendered UI snapshots on a simulated Android 15 runtime. Real iQOO/OriginOS background and calling behaviour still requires device testing.

GitHub builds an unsigned release. The delivered personal APK is signed privately with the original FORGE key; private signing material is never uploaded to the public repository. The app remains subject to Android and Play Protect installation checks; the visual redesign does not remove those checks.
