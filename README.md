# PantryPal

PantryPal is a local-first Android kitchen companion for pantry stock, meal planning, recipes, shopping lists, receipts, and budgets.

## What it does

- Keeps pantry inventory, expiry dates, low-stock prompts, and consumption history.
- Plans meals in a four-week rotation and turns meals into shopping items.
- Provides an in-store shopping checklist with quick add, history suggestions, sections, budgets, receipt review, and price history.
- Supports barcode scanning, recipe discovery/import, and on-device receipt text recognition.
- Lets two people share one live shopping list: each signs in with their own Google account, then creates or joins a household using a QR/invite.

Household sync is opt-in and shopping-list only. Pantry, meal plans, recipes, receipts, budgets, and backups remain local to each device.

## Project documentation

- [App overview](APP_OVERVIEW.md): user journeys, architecture, data model, Firebase sync and release status.
- [Database design](DATABASE_DESIGN.md)
- [Meal planner design](MEAL_PLANNER_DESIGN.md)
- [Recipe and data tools design](RECIPE_AND_DATA_TOOLS_DESIGN.md)
- [Firestore security rules](firebase/firestore.rules)

## Build and release

The build workflow publishes the normal debug APK and a separately signed **PantryPal Preview** APK (`pantrypal-preview-apk`). Preview installs alongside the current app with independent local data. See [side-by-side installation](docs/PREVIEW_INSTALLATION.md). **Release Android Bundle** creates the normal signed Android App Bundle and APK artifact.

Release signing is configured through GitHub Actions secrets. Never commit the keystore or its passwords. Google sign-in in a release build also requires the release signing SHA-1 to be registered in Firebase.

## Technology

Kotlin, Jetpack Compose, Material 3, Room, WorkManager, CameraX, ML Kit, Firebase Authentication, Cloud Firestore, and Credential Manager.

## Current scope

The app is designed for a private household. Real-time syncing is intentionally limited to shopping changes, with local-first queuing and retry behaviour for intermittent connectivity.
## Keep and voice shopping

In Google Keep, open a shopping checklist and use **Send → PantryPal**. PantryPal imports unticked lines into the selected shopping week, accepts `Milk x2`, `Bread (3)` and measured quantities, and ignores ticked checkboxes. Sharing recipe URLs still opens recipe import. Each incoming share is committed once across recreation or retry.

**Settings → Google Keep & voice shopping** offers optional read-only official Keep API imports. This requires an eligible Workspace account, administrator-approved Keep scopes, the Keep API enabled in Google Cloud, and an Android OAuth client for the app's package and signing certificate. A personal Gmail account cannot gain enterprise API access just by signing into PantryPal. Use the Share Target instead. Access tokens are obtained through Google Play services, used only in memory and never stored in preferences or WorkManager input. Imports run hourly and on request; denied access produces a settings status instead of repeated prompts. Notes containing “Shopping” in their title or named “Weekly Shop” are paginated, and unchanged lines are not added repeatedly. PantryPal does not modify or tick Keep notes.

Android App Actions declares `CREATE_ITEM_LIST` and `GET_ITEM_LIST` in `shortcuts.xml`. Direct insertion accepts `voice_item_names` as a string, string array or string list. It also supports `com.example.pantrypal.OPEN_SHOPPING`. Google Assistant availability requires Play distribution and App Actions approval; declaring capabilities does not guarantee that Google or a Nest speaker will invoke them.

The Android 16+ AppFunctions entry point is KSP-generated from `integration.PantryPalVoiceFunctions`, with `addShoppingItems(items, store)` and a permission-protected generated `PantryPalAgentService`. It accepts Tesco, Aldi or Either, and inherits saved store preferences if omitted. The service is disabled on older Android versions. Gemini discovery still depends on Google's agent rollout and account eligibility. To inspect registered functions on a supported device, use `adb shell cmd app_function list-app-functions` and find `com.example.pantrypal`.

### Shopping data compatibility

Room v10 extends the existing shopping table, retaining shopping IDs, sync IDs, weeks, sections, units and purchase tracking. `ShoppingListEntity` is the canonical entity; `ShoppingItemEntity` remains a Kotlin compatibility alias. Its stock foreign key references the existing `inventory.inventoryId` and uses `SET_NULL` on deletion. Product names/categories remain in the existing `items` catalogue; store preferences live both on stock batches and catalogue products so they survive an empty batch. Names are indexed and transactionally deduplicated amongst compatible unticked entries in the active week. A global unique name constraint would destroy valid entries in different weeks, sections or measures, so it is deliberately not applied.

**Complete Shop & Restock** completes only ticked purchases in the selected week/store view, archives them, updates local stock once (including receipt-linked purchases), and removes them. **Remove Ticked Only** retains the archive without adding stock. Either-store items appear in both Tesco and Aldi views. Swipe a pantry row towards the left to mark its batch empty, log consumption and add it to shopping; Undo restores all three changes atomically and refuses to overwrite subsequent edits.

Build requirements: Gradle 9.3.1, AGP 9.1.1 and compile SDK 37 support the current AppFunctions and Material 3 Expressive artefacts. AGP provides built-in Kotlin support; the Kotlin and Compose compiler plugins are aligned at 2.3.21, with KSP at 2.3.13. Minimum SDK 26 and target SDK 35 are unchanged. CI exercises Android 15 and Android 16, including share/voice activity recreation and permission-protected generated service metadata.

## Shopping trips and Android access

Shop → Start shop temporarily uses the selected shop’s aisle order and keeps the screen awake. Exit shop restores normal planning. The estimate covers ticked, unfinished purchases only. It uses the latest compatible GBP price in your own history, across retailers. Missing matches are excluded and the label reports coverage. The optional bell shows a count only, visible on the lock screen if Android permits it. It refreshes while Shop is active and expires after two hours without an update.

Long-press the launcher icon → Voice add to dictate one item, review the text and save to the active week. The widget’s quick add uses the same weekly list. The shopping tile can be added from Android’s Quick Settings editor. “Weekly Shop” is also accepted as an exact Keep checklist title for authorised Workspace imports. Personal accounts can share the list manually. Gemini invocation requires Google's developer registration and availability.

Settings → About includes optional last-tab restore and an Android 11+ device authentication prompt for Settings, Data and Household. This is a screen privacy feature. It does not encrypt backups or restrict the normal shopping list, widget or voice entry.

## Signed distribution

CI versions use `1.1.<workflow run number>` and code 1000 + run number, independently per package. Stable and Preview must retain their original signing keys. For stable releases push a v* tag or explicitly enable publish_update on Release Android Bundle. For a public prerelease select preview_apk and publish_update in Build Android APK. Ordinary PRs never publish installers. Use a fresh workflow run for each build. Download the APK directly from Releases. A debug-signed installation cannot be updated with a release key. Preserve an exported backup before changing signing channels.

On signed builds select Settings → About → Check for updates. The app inspects the latest 100 GitHub releases, filtering by channel. The downloaded file must match the GitHub asset SHA-256, package, version name, newer version code and installed signing certificate. Android controls approval. This installer is intended for direct distribution. Review install permission requirements before distributing via a store.

CI records emulator cold starts, resumes, memory and existing recipe scroll metrics. Reinstallation verifies package isolation and file retention alongside the Room migration tests. The starter baseline profile is hand-authored. Compare release performance on the same physical device before making latency claims.
