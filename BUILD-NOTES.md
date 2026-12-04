# FORGE 1.2.0 — user-owned planning

Package `com.joel.forge`, versionCode 3. Sign with the original personal key to update 1.0.0 or 1.1.0 without deleting data.

New dates are empty except explicitly recurring activities. Migration disables automatic sample routines, preserves every stored day and repeat, and copies old inbox notes to independent to-dos once. Templates remain optional. Existing planned days are only reset through an explicit confirmation. New installations have Sleep Mode disabled until chosen.

The update adds dated/activity-linked to-dos, quick capture, reminders and actions, optional estimates/deadlines, current-time suggestions, capacity/buffer warnings, outing postponement, daily closing/priorities and a restart preserving completed work and history. No task-breakdown feature is added. Widget actions capture to-do IDs, independently of timetable completion.

Meal planning is usable offline with a built-in collection, daily/weekly review drafts, swaps/manual meals, shopping checklist, pantry preferences and treat-rule logging. It does not prescribe calories or clinical diets. AI is an explicit external-browser copy/paste workflow with strict date/JSON validation and review. Firebase was not connected; there is no automatic cloud integration or embedded API key. Free external AI availability and limits depend on the user's account.

Notification permission and precise-alarm access affect delivery. Reboot/time-change handling remains enabled; Android force-stop and OEM battery restrictions can delay scheduled work. All simultaneous due events are handled; a delivery ledger prevents replay. Reminders older than 24 hours are not replayed. Migration prevents historical notification floods.

Validation includes planner/meal/reminder logic, original schedule/guard logic, native Android 15 UI flows, actual widget clicks, notification Done/Snooze actions, migration/backup persistence and rendered screenshots. Physical iQOO background/call behaviour still needs real-device checks. Visual changes do not bypass Play Protect.

CI artifacts are unsigned; the final personal APK is signed locally using the existing private key outside the public repository.
