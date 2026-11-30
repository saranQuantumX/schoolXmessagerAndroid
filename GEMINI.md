# SchoolX Engineering Operating Standards & Master Architecture Directives

> **CRITICAL DIRECTIVE FOR ALL AGENTS & SESSIONS:**
> Before proposing, editing, or executing ANY task in this workspace or related repositories (`schoolx-backend`, `New_androidmessager`, `schoolXmessanger`, `schoolXManagment`), you MUST read and enforce all principles specified in:
> **[MASTER_ARCHITECTURE_AND_BUSINESS_LOGIC.md](file:///Users/saranrajshanmugam/Downloads/schoolmanagx/MASTER_ARCHITECTURE_AND_BUSINESS_LOGIC.md)**

---

## 1. Zero-Compromise Senior Staff Principles (10+ Years Bar)
- **Zero Emojis**: NEVER use emojis in code, layout XML, strings, notifications, or commit messages. Always use crisp vector drawables (Android VectorDrawable / iOS SF Symbols) and clean enterprise typography.
- **Strict 1:1 Parity**: Any feature, business logic rule, or UX pattern introduced to Android MUST exist identically on iOS, Backend, and macOS Admin, and vice versa.
- **Universal Responsiveness & Auto-Constraints**:
  - All screens must gracefully adapt to compact mobiles (4.7"-5.5"), large modern phablets (6.5"-6.9"), foldables, and tablets (8"-12.9").
  - Use `NestedScrollView` with `fillViewport="true"`, `clipToPadding="false"`, and appropriate bottom padding (minimum 96dp) so no card or button is ever cut off or obscured.
  - Multi-column grids must dynamically adapt based on `screenWidthDp >= 600` (e.g. 4 columns on tablets, 2 on phones).
- **Rock-Solid Insets & Safe Area**:
  - Bottom navigation bar MUST NEVER be hidden behind, overlapped by, or jammed against system navigation buttons (3-button mode, gesture pill, or vendor-specific full-screen modes).
  - All navigation insets MUST be handled via `StatusBarUtils.setupBottomNavInsets()` anchored on `binding.root` to guarantee dispatch across all Android OEM ROMs (Xiaomi/HyperOS, Samsung OneUI, ColorOS, etc.).
  - Always enforce minimum safe bottom clearance (8dp) even when system reports 0 insets.
  - Touch targets for all interactive elements must be at least 48dp x 48dp (Android) / 44pt x 44pt (iOS).
- **Mandatory Keyboard "Done" Toolbar & Auto-Scroll Overlap Prevention (All Text Inputs)**:
  - Every `UITextField` / `UITextView` (iOS) and every `EditText` (Android, single-line & multiline) MUST ALWAYS provide a crisp **"Done"** button directly on/above the keyboard (`44pt` on iOS / `48dp` on Android) to dismiss the keyboard cleanly.
  - Whenever the keyboard opens or overlaps ANY text input—and continuously while the user types (including multiline height growth and newlines)—the enclosing scroll container MUST automatically expand bottom inset/padding and auto-scroll so the active input field and live typing cursor remain comfortably visible above the keyboard, with clean restoration on dismiss.
  - Non-scrollable fixed screens MUST automatically shift upward by the exact overlap amount while the keyboard is open and restore cleanly on dismiss.
  - Enforced globally via `KeyboardManager.shared.enable()` (iOS `Core/Utils/KeyboardManager.swift` + `UITextField/UITextView.addDoneButtonOnKeyboard()`) and `KeyboardAutoScrollManager.init(this)` (Android `core/utils/KeyboardAutoScrollManager.kt`), and MUST be verified on every new screen containing text inputs.
- **Mandatory Confirmation Prompt Before Every Post / Create / Submit / Delete / Cancel Action (All Modules)**:
  - Before executing ANY create, publish, send, broadcast, schedule, submit, update, cancel, or delete mutation across ANY module on iOS or Android, the app MUST ALWAYS display a clear confirmation dialog asking **"Are you sure you want to ...?"** (with key context such as title, recipient scope, date/time, or item name) with explicit **Cancel** and **Confirm** (destructive red style for Delete/Cancel/Emergency) actions.
  - Enforced via `UIViewController.confirmAction(...)` (iOS `Core/Utils/ConfirmationHelper.swift`) and `ConfirmationDialogHelper.confirmAction(...)` (Android `core/utils/ConfirmationDialogHelper.kt`). Never fire a mutating API call directly on button tap without user confirmation.
- **Universal In-App WebView Attachment Preview & Menu-Specific Folder Download Standard**:
  - Never throw unhandled external `Intent(ACTION_VIEW)` or external Safari URLs for attachment files (PDF, images, Word DOC/DOCX, spreadsheets).
  - All school-side attachments MUST open in `SchoolAttachmentPreviewActivity` (Android) / `SchoolAttachmentPreviewViewController` (iOS), and all parent-side attachments MUST open in `ParentAttachmentPreviewActivity` (Android) / `ParentAttachmentPreviewViewController` (iOS), powered by in-app `WebView` (Android) / `WKWebView` (iOS) with loading progress, zoom controls, and native share.
  - Runtime permissions MUST be verified and requested before picking files/media or downloading files (`AttachmentDownloadManager`).
  - Downloads MUST ALWAYS save into a dedicated menu-named folder under `schoolXmessenger`:
    - Android: `Downloads/schoolXmessenger/<MenuName>/<FileName>`
    - iOS: `Documents/schoolXmessenger/<MenuName>/<FileName>` (accessible directly in the iOS "Files" app under "On My iPhone -> schoolXmessanger").
  - Downloading MUST prompt user confirmation ("Are you sure you want to download <FileName> to schoolXmessenger/<MenuName>?") before writing to storage.

---

## 2. Global Authentication & Priority Hierarchy
- Global Standard Password for all accounts: `School@123` (fallback: `1234`).
- Priority Roles:
  - `p1`: Principal / Director (Full access to all 5 modules, all school broadcast channels).
  - `p2`: Teaching Staff (Class & subject specific communication, student attendance marking, personal biometric attendance).
  - `p3`: Office Administration / Accountant (Fee management, student records, certificates, campus geofencing).
  - `p4`: Student / Parent (View child dashboard, fee dues, attendance register, timetable, exam marks, AI question papers).
  - `p5`: Non-Teaching / Transport / Security Staff (Biometric attendance, bus tracking, maintenance).
  - `p6`: Super Admin / Platform Owner (Multi-school tenant provisioning, billing, feature toggles).

---

## 3. Verified Demo Accounts (Live Production Chain)
- **Principal (P1)**: Mobile `9876543210` | Dr. K. S. Ramanathan | St. Xavier International Academy
- **Staff (P2)**: Mobile `9876543223` | Mr. Karthik Raja (Std IX-A Class Teacher & Mathematics)
- **Student (P4)**: Mobile `9876543264` | Swetha Mythili (Std IX-A, Roll: 14, Adm: STU-2026-089)

---

## 4. Continuous Updating Protocol
Whenever a new feature, database schema modification, API route, or UI pattern is added, the agent is REQUIRED to update `MASTER_ARCHITECTURE_AND_BUSINESS_LOGIC.md` to reflect the change so future context windows remain 100% synchronized.

