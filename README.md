# FORGE

A lightweight, offline Android day planner with daily essentials, weekly rules, focus sessions, flexible day exceptions, bedtime app restrictions, and two native home-screen widgets.

## Version 1.5 — reminder timing and stable Sleep Mode

- Bedtime, wake-up, outing, focus and emergency boundaries have independent immutable PendingIntents. The old shared boundary alarm is retired. Unchanged alarms are retained; edits cancel/re-register changed targets. Boot, app upgrade, time/time-zone changes and precise-alarm permission changes force a rebuild in the phone's local zone. Wake-up uses `setAlarmClock` when exact-alarm access is available; denied access uses a visibly labelled inexact fallback.
- Receivers verify registered identity, time, current schedule and a two-minute freshness window before showing a wake/sleep notice. Old 7 AM wake notices cannot replay at 11:30 AM. Activity start notices expire after two minutes; other planner notices expire after fifteen. Late delivery is suppressed rather than represented as on-time delivery.
- Saving a wake-up change also recalculates the end of an active manual sleep session; an older manual end time cannot silently override the newly selected wake-up. Turning the sleep schedule off ends a current manual session, with an explanation in the editor.
- The package-only accessibility guard debounces new foreground events, invalidates old observations on app/keyboard/system changes and never periodically reopens Sleep using a remembered package. The timer maintains sleep/widget state only. Selected bedtime apps take priority over focus/daily-limit rules during Sleep Mode. The current keyboard and document picker are exempt. The guard still retrieves no screen content and performs no gestures.
- Sleep's Settings entry opens a separate in-app management activity, so editing does not require Emergency Exit or pausing other-app restrictions.
- Optional **Settings → Sleep & allowed apps → FORGE Home mode** asks Android to let the user select FORGE as the default Home app. While sleep is active, the Home gesture routes to Sleep; otherwise it opens the previously selected/chosen usual launcher. The default Home role is not changed automatically at bedtime or wake-up. Emergency access allows the usual launcher. Android Home settings are always reachable; this is not kiosk/device-owner mode or a security lock.
- Settings is a short menu: Schedules, Meals, Sleep & allowed apps, Reminders and Appearance. Advanced contains focus/rule/backup options. Timing setup displays next reminder/wake-up, exact-alarm and notification access, battery guidance, local phone time and a 30-second delivery test. Origin OS background controls and gesture/delivery behaviour still require real-phone validation.

## Version 1.4 — your schedules, meal times and reminder actions

- **Profile → Settings → Schedules** creates empty routines, edits activities with start/end time pickers, assigns weekdays, duplicates, renames and deletes schedules. Weekdays, Weekend, Holiday and Busy day are empty starter names. Existing custom templates and saved days migrate without losing work.
- **Settings → Meal times** separately enables breakfast, lunch and dinner with chosen times, duration and reminders. Following schedules preload meals once; each meal can have a custom time or be removed from a schedule. No meal time is enabled or invented for you.
- **Today** has a schedule selector for a one-date override. Tapping a current meal opens that date's specific food plan, ingredients and optional preparation notes, or offers manual/AI meal planning when none is saved. Starting a meal does not enable focus restrictions.
- **Plan → Edit**, beside **+**, opens a private draft of the selected date's full plan. Apply activity edits, delete with Undo, then Save changes or Cancel. Structural edits are removed from timeline details. Permanent routines live in Settings; day overrides stay independent of subsequent template edits.
- **Settings → Activity reminders** chooses at-start or 5/10/15/30-minute advance alerts and lock-screen detail visibility. Activity/meal notifications have Start now/Start dinner, Skip and Change time. A single start event avoids an extra alert at the start boundary. Start and Skip target stable IDs in a private receiver; Change time opens a directly launched, unlock-required time picker, validates times/overlaps and changes only that date.
- Lock-screen visibility and action authentication respect Android and device policy. The app requests no keyguard bypass, overlay or extra lock-screen permission. Phone notification permission, lock-screen notification settings and exact-alarm access still affect delivery. Hardware/Origin OS behaviour requires a real-device check.
- Recorded/started work, completed meals and date-specific to-dos remain saved. Rebuilding a routine keeps stable IDs and linked work; stale notification clicks and concurrent day-editor saves cannot overwrite changed/completed activities. Deleting an activity from a day unlinks its to-dos but keeps them on that day.

## Optional in-app meal AI

- **Life → Meal planner → Use AI → Generate with AI** calls Gemini through Firebase AI Logic. The configured text model is `gemini-3.5-flash-lite` on the project's Spark/no-billing setup. Free quota and model availability are controlled by Google.
- Requests start only after a user tap. Android configuration is loaded lazily, App Check with Play Integrity is installed before AI requests, and the Firebase startup provider is removed. Token auto-refresh and default Firebase data collection are disabled; no Analytics or Crashlytics SDK is included.
- Prompts include generic food choice, cuisine, relative budget style, cooking time and requested dates. Names, health details, ingredient exclusions, pantry contents, timetable and history are not sent. Exclusions and dietary checks run locally on the response, and users must still review all ingredients.
- One-day/seven-day JSON drafts are validated before preview. A successful response never writes a meal or timetable activity by itself. The user explicitly saves the reviewed meal plan and separately chooses meal times.
- Cancellation, activity destruction, a 75-second timeout, invalid responses, quota, network and device-verification failures leave saved data unchanged. Offline collection and browser copy/paste remain available.
- The public `firebase_client.json` is an unconfigured placeholder. Private Firebase client configuration is inserted only into the personal APK after CI, before alignment/signing. No configured APK or client key is uploaded to public Actions artifacts. Firebase AI Logic keeps its Gemini credential server-side, and App Check enforcement remains enabled. Do not replace this file with a service-account key or add the Generative Language API to a public client key's allowlist.
- The private FORGE project was configured in Firebase: Spark, Gemini Developer API enabled, AI monitoring off, the original APK certificate registered, Play Integrity registration enabled for outside-Play distribution with device integrity required. A real, certified Android phone is required to establish whether attestation and live generation succeed; simulated responses only validate app behaviour.

## User-owned planning

- New dates start empty. Optional sample templates only apply when selected. Existing dates and explicitly recurring activities are preserved; bedtime is opt-in for new installs.
- Independent dated to-dos, activity-linked checklists, quick Inbox capture, optional category, time estimate, deadline and reminder. No new task-breakdown feature.
- Activity-start checklist reminders, end-of-block review, explicit to-do reminders with **Done / Remind later / Open**, simultaneous-event handling and a delivery ledger. Snooze is 15 minutes. A deadline alone does not schedule an extra alert.
- **What next?** uses estimates, current/free time, priorities and timetable boundaries. An unestimated suggestion is labelled rather than presented as a guaranteed fit.
- Capacity/overlap warnings, configurable buffer, optional daily closing reminder, tomorrow’s top three and a history-preserving restart that parks older unfinished to-dos in Inbox.
- Offline breakfast/lunch/dinner suggestions with Kerala/Indian/mixed cuisine preferences, vegetarian/egg/non-vegetarian choices, cooking-time and relative budget filters, ingredient exclusions and pantry ranking. Preview daily or weekly meals before saving. Meal times are explicitly added to Plan.
- Individual swaps, manual meals, persistent ingredient shopping checklists and once-only treat-rule logging. No calorie prescription or medical nutrition service. Ingredient lists and allergen tags require user review.
- Optional in-app AI now generates reviewed meal drafts. The browser copy/paste handoff remains an alternative; external account limits apply to it.
- Both widgets show an actionable next to-do and completion count when no focus timer is running; the main widget also has quick Add. Focus and bedtime controls are preserved.

## Visual design

- Three floating capsule destinations: **Today**, **Plan**, and **Life**.
- Slate/lavender/porcelain colors, restrained translucent surfaces, and a new adaptive ribbon-F icon.
- **Profile → Appearance → Light / Dark / System**. The choice is saved with app data and also drives widget colors.
- Today shows one current activity, the next activity and daily essentials. Morning/evening routines and recovery controls are in its overflow menu.
- Plan has a week selector and a compact timeline. Completed activities can be expanded; missed work stays visible. Tap the month to choose another date.
- Life groups rules, goals, weekly review, ideas and progress. Detailed editing and history are contextual rather than always displayed.
- Standard-sized bedtime app icons, a modest clock, full calling access and immediate corner Emergency Exit.
- Resizable focus and compact widgets, native running countdowns, and separate bedtime Phone / Open apps / Exit controls.

## Build

Requirements: JDK 17+, Android SDK platform 35 and build tools 35.0.0.

```sh
./gradlew testDebugUnitTest lintDebug assembleRelease
```

The CI artifact is intentionally **unsigned**: `app/build/outputs/apk/release/app-release-unsigned.apk`. It must be signed before installation. The APK delivered through ChatGPT is signed separately with the original FORGE development key so it can update the original 1.0.0 install. No signing key is committed to GitHub or placed in public Actions artifacts.

For local development, `./gradlew assembleDebug` produces an installable development APK. Reuse the original signing-backup key if you need to update an existing installation; a fresh Android environment otherwise creates a different debug key. Export your app backup before any uninstall.

GitHub Actions runs logic and Android UI tests, lint and release compilation on updates. Validation artifacts include actual rendered UI snapshots from Robolectric, rather than generated design concepts.

## First run

1. Enter your name; optionally enable a chosen bedtime and wake-up time.
2. Set optional Meal times and create regular routines in Profile → Settings → Schedules. Assign weekdays or choose a schedule manually from Today. Use Plan → Edit/+ for date-only changes; new dates stay empty until you enable meals or choose activities/routines. Existing dates are not erased by an update.
3. Mark up to three daily essentials.
4. In Settings → Sleep schedule & allowed apps, select the apps available at bedtime. Phone, contacts, alarms, system settings, and emergency services are exempt.
5. Enable notifications and precise alerts for timely reminders.
6. To restrict other apps, read the separate app-guard disclosure and enable FORGE's accessibility service. A sideloaded APK may require Android App info → three-dot menu → Allow restricted settings first. The exact location varies by phone.
7. Optionally enable usage access for daily app-minute limits. Manual habit and food logs do not need this permission.
8. Long-press your Android home screen → Widgets → FORGE. Choose the main or compact widget.

## Features

- Today screen with current task, true session state, next activity, and daily essentials.
- Date-specific schedules, duration/overlap validation, editable reusable routines, recurring custom tasks, and committed-plan history.
- Focus timer with pause/resume, five-minute small steps, planned breaks, and goal links. Historical activity checklists remain readable; no new breakdown is requested.
- Weekly/daily maximum-use rules, minimum-day goals, allowance history and correction.
- Optional daily screen-time rules for selected apps, based on Android usage events.
- Personal goals, milestones, and separate recorded effort/completion totals.
- Morning checklist, daily closing/reflection, weekly review, and Quick inbox. Old inbox ideas migrate once without deleting their original history.
- Outing preview: move, excuse, keep, or shorten affected activities. Cross-midnight outings are supported.
- Outing exceptions do not automatically change weekly rules or the usual bedtime. A one-night bedtime change is a separate choice.
- Recovery-plan preview and low-energy day; no false task completion or punishment for an adjusted day.
- Scheduled Sleep Mode and a normal-sized allowed-app launcher: 42–44sp clock, 32dp app icons, 48dp Emergency Exit control in the corner.
- Incoming and outgoing calls, dial pad, contacts, and normal Phone-app functionality remain available. FORGE does not replace the dialer.
- Immediate Emergency Exit pauses every FORGE restriction for 15 minutes, with an extension action and no discipline penalty. It does not bypass Android's lock screen.
- Full-size and compact resizable native widgets. Widget actions use saved task IDs and persistent data so stale clicks cannot complete a different task.
- Manual JSON backup/restore with validation. Core planning needs no account or connection; optional AI uses internet. No advertising or analytics SDK.

## Android restriction behaviour

The opt-in accessibility service receives **package-level window-change events only**. It cannot retrieve window contents or perform gestures. When an app violates a configured rule, it opens FORGE's allowed-app screen. This is a self-discipline guard, not enterprise app suspension, an OS lock, or tamper-proof parental control. You can disable the service, change settings, or uninstall the app.

- Rules are evaluated at app changes and periodically while the guard is alive. OEM battery management can delay or stop background components; test the guard on the actual phone.
- If accessibility is disabled, the launcher can still be previewed and used, but it cannot block other apps.
- Notification and exact-alarm permissions are optional. Without exact-alarm access, reminders may be delayed. Without notifications, reminder messages are not shown.
- The app does not enable Do Not Disturb, change ringer settings, terminate Spotify, read calls, read contacts, or access message content.
- Allowed apps are allowed in full. WhatsApp Status/Channels and websites inside allowed browsers are not separately filtered.
- Usage totals are based on Android's reported app activity. Multi-window and manufacturer event reporting can affect accuracy. Daily limits are grouped across the selected apps and reset at the local calendar day.
- Widget state refreshes on actions, schedule boundaries, and Android's periodic refresh. It does not wake the phone every second; a running widget session shows its expected finish time.
- Restoring data after a phone restart recalculates the schedule. Android force-stop can disable scheduled behaviour until the app is reopened.
- Bedtime adherence is not measured sleep quality.

## Privacy and data

All data is stored in a single atomically committed app-private preferences document. Manual exports are unencrypted JSON selected through Android's document picker. Android cloud backup is disabled. The public source contains an unconfigured Firebase placeholder, with no client key, Gemini API key or service-account credential. Default Firebase data collection is disabled. The optional AI handoff writes a generic request to the clipboard and opens an external browser only after a user tap; the app has internet permission for optional AI generation. It does not include names, health details, ingredient exclusions, pantry contents or timetable data. Review what you send to the external AI service; its terms apply.

## Structure

- `Engine.java`: Android-independent schedule, focus, rule, recovery, and backup validation logic.
- `Store.java`: atomic persistence shared by activities, widgets, and the guard.
- `Planner.java` / `PlannerUi.java`: independent to-dos, Inbox, priorities, planning capacity and restart.
- `Meals.java` / `MealUi.java`: local collection, meal drafts, ingredient lists and reviewed AI import.
- `MealAi.java` / `AiConfiguration.java`: lazy App Check-protected generation, bounded requests, cancellation and validated client identity.
- `ReminderPlan.java` / `PlannerNotifications.java`: event ledger, checklist reminders and notification actions.
- `MainActivity.java`: Today, Schedule, Rules, Goals, Progress, settings, and day adjustments.
- `SleepActivity.java`: compact allowed-app launcher and immediate exit.
- `GuardService.java` / `Apps.java`: opt-in app guard, calling exemptions, app selection, optional usage measurement.
- `Scheduler.java` / `ScheduleReceiver.java`: schedule-boundary reminders and rescheduling after boot/time changes.
- `ForgeWidget.java` / `CompactWidget.java` / `ActionReceiver.java`: native widgets and ID-specific actions.

The app uses Android platform views and Java 17, with no runtime UI framework. Optional AI adds Firebase, Play Integrity and their networking dependencies, so its APK is larger than the offline-only 1.2 build. The repository builds as a normal Android Gradle project.

## Verification

Unit tests cover overnight/daytime schedules, selected sleep nights, one-night exceptions, immediate override expiry, weekly resets, distinct-day habits, paused/resumed focus, duplicate starts, small-step accounting, moving tasks, completed-task preservation, overnight outings, recovery previews, backup validation, and recurring weekdays.

Real-device checks are still required for iQOO/Origin OS background behaviour, incoming calls, and installed third-party apps. An emulator cannot establish reliability on that device.
