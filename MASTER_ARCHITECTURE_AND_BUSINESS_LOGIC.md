# SchoolX Master Architecture, Business Logic & Engineering Guidelines
**Target Ecosystem:** Backend (`schoolx-backend`), Android (`New_androidmessager`), iOS (`schoolXmessanger`), macOS Admin (`schoolXManagment`)  
**Standard of Execution:** 10+ Years Senior Staff / Principal Mobile & Cloud Systems Engineer  
**Document Version:** 1.0.0 (Living Architecture Document - Continuously Maintained)  

---

## 1. Senior Staff Engineering Principles & Quality Standards

Every line of code, layout change, API design, and database schema across this ecosystem MUST adhere strictly to the following engineering standards:

### 1.1 Strict 1:1 Multi-Platform Parity
- Every feature implemented on Android (`New_androidmessager`) must have a corresponding, pixel-perfect, functionally identical implementation on iOS (`schoolXmessanger`), and vice-versa.
- Backend APIs must never cater to platform-specific hacks. Endpoints provide clean, normalized JSON responses consumed identically by Kotlin, Swift, and SwiftUI.

### 1.2 Zero-Emoji Policy
- **Strictly Forbidden:** No emojis are permitted anywhere in production code, layouts, strings, vector drawables, alert dialogs, titles, subtitles, or database seed entries.
- Use clean, scalable SF Symbols (iOS), Material Vector Drawables (Android), or custom SVG icons.

### 1.3 UI/UX Standards: Flawless, Responsive & Intuitive
- **Responsive Geometry:** UI must adapt seamlessly to all device form factors:
  - Compact smartphones (e.g., 4.7" - 5.5", 320dp width)
  - Standard smartphones (e.g., 6.1" - 6.7", 390dp - 420dp width)
  - Foldables & Tablets (e.g., 7" - 12.9", 600dp - 1024dp width)
- **Zero Collision Guarantee:**
  - Status bars and display cutouts (notches, dynamic islands, punch holes) must use window insets with safe-area fallback.
  - Bottom navigation bars must never overlap with system navigation bars (3-button navigation: Back, Home, Recents, or gesture navigation pills).
  - Bottom navigation height is fixed to standard **56dp** on Android (`Widget.MaterialComponents.BottomNavigationView`) and **50-56dp** on iOS (`UITabBarController`), with container-level padding for system insets.
- **Touch Ergonomics & Accessibility:**
  - Minimum touch target: `48dp x 48dp` (Android) / `44pt x 44pt` (iOS).
  - Clear visual feedback for touch events (ripple on Android, alpha highlight on iOS).
  - Monospaced numeric fonts for live timers, percentages, and financial numbers (`tabular-nums` / `monospacedDigitSystemFont`).
- **Global Keyboard "Done" Toolbar & Auto-Scroll Overlap Avoidance (Strict 1:1 Parity):**
  - Every `UITextField` / `UITextView` (iOS) and `EditText` (Android, both single-line and multiline) MUST present a crisp **"Done"** button directly on/above the keyboard (`44pt` toolbar on iOS, `48dp` floating accessory bar on Android) to dismiss the keyboard cleanly on tap.
  - Whenever the soft keyboard opens over any input field—and continuously as the user types or adds lines in multiline fields—the enclosing `UIScrollView` (iOS) / `NestedScrollView` or `ScrollView` (Android) MUST dynamically expand bottom inset/padding and auto-scroll to keep the active input and live caret rect cleanly visible above the keyboard with breathing clearance.
  - Fixed non-scrollable screens MUST shift upward by the exact overlap offset and animate back cleanly when the keyboard dismisses.
  - Never consume `WindowInsetsCompat` on Android's `android.R.id.content` root so `StatusBarUtils` top/bottom insets continue working without regression.
- **Mandatory Action Confirmation Dialog Standard (All Post / Create / Submit / Delete / Cancel Flows):**
  - Across EVERY module (Notice Board, Voice Broadcast & Scheduler, Text Message, Staff Leave, Student Attendance, Campus Geofence Locations, Certificate Requests, and all future modules), tapping any Post, Publish, Send, Schedule, Create, Save, Update, Submit, Cancel, or Delete action MUST present a confirmation alert (**"Are you sure you want to ...?"**) summarizing the action before dispatching the network request.
  - Standardized via [`ConfirmationHelper.swift`](file:///Users/saranrajshanmugam/Desktop/My_school/schoolXmessanger/schoolXmessanger/Core/Utils/ConfirmationHelper.swift) (`UIViewController.confirmAction`) on iOS and [`ConfirmationDialogHelper.kt`](file:///Users/saranrajshanmugam/Desktop/New_androidmessager/app/src/main/java/com/schoolx/schoolxmessenger/core/utils/ConfirmationDialogHelper.kt) (`ConfirmationDialogHelper.confirmAction`) on Android, using destructive red button styling for delete/cancel/emergency actions and zero emojis.
- **Universal In-App WebView Attachment Preview & Menu-Folder Storage Standard (Strict 1:1 Parity):**
  - All attachments (images, PDF documents, Word/DOCX files, spreadsheets) MUST be previewed inside the app using dedicated preview screens equipped with `WebView` (Android) / `WKWebView` (iOS), pinch-to-zoom, progress indicators, retry fallbacks, and native share:
    - **School Side:** [`SchoolAttachmentPreviewActivity.kt`](file:///Users/saranrajshanmugam/Desktop/New_androidmessager/app/src/main/java/com/schoolx/schoolxmessenger/feature/schoolside/preview/SchoolAttachmentPreviewActivity.kt) (Android) / [`SchoolAttachmentPreviewViewController.swift`](file:///Users/saranrajshanmugam/Desktop/My_school/schoolXmessanger/schoolXmessanger/Feature/Common/Preview/SchoolAttachmentPreviewViewController.swift) (iOS).
    - **Parent Side:** [`ParentAttachmentPreviewActivity.kt`](file:///Users/saranrajshanmugam/Desktop/New_androidmessager/app/src/main/java/com/schoolx/schoolxmessenger/feature/parentside/preview/ParentAttachmentPreviewActivity.kt) (Android) / [`ParentAttachmentPreviewViewController.swift`](file:///Users/saranrajshanmugam/Desktop/My_school/schoolXmessanger/schoolXmessanger/Feature/Common/Preview/ParentAttachmentPreviewViewController.swift) (iOS).
  - **Permission Model:** File picking requires media/storage permissions (`READ_MEDIA_IMAGES` / `READ_MEDIA_AUDIO` on Android 13+, `READ_EXTERNAL_STORAGE` on Android <= 12, `PHPhotoLibrary` on iOS). Downloading requires `POST_NOTIFICATIONS` / `WRITE_EXTERNAL_STORAGE` on Android, and photo library add permissions for images on iOS.
  - **Menu-Specific Storage Directory:** When downloading ANY file, the system MUST create and save into a folder named after the originating menu inside the root `schoolXmessenger` folder:
    - Android: `Downloads/schoolXmessenger/<MenuName>/<FileName>`
    - iOS: `Documents/schoolXmessenger/<MenuName>/<FileName>` (directly viewable in iOS Files app under "On My iPhone -> schoolXmessanger").
  - Downloading always requires prior user confirmation prompt stating the target folder destination.

### 1.4 Resiliency & Error Handling
- Never leave a user on a blank, frozen, or silent loading screen.
- Every asynchronous flow must implement:
  - Shimmer / skeleton loaders or centered progress indicators during fetch.
  - Distinct empty-state cards (icon + title + subtitle + refresh action) when data arrays are empty.
  - Non-intrusive toast or snackbar alerts for background actions, and clear modal alerts for mission-critical actions.
  - Pull-to-refresh (`SwipeRefreshLayout` on Android, `UIRefreshControl` on iOS).

---

## 2. Global Ecosystem Repositories & Tech Stack

```
/Users/saranrajshanmugam/
├── Downloads/schoolmanagx/
│   ├── schoolx-backend/          # Node.js + Fastify + Prisma + PostgreSQL (AWS RDS) + AWS S3 Voice CDN
│   ├── schoolXManagment/         # macOS / iPadOS SwiftUI Admin Portal (School Correspondent & Super Admin)
│   ├── MASTER_ARCHITECTURE_AND_BUSINESS_LOGIC.md # THIS MASTER SPECIFICATION FILE
│   └── GEMINI.md                 # Antigravity Automatic Context Ingestion Rule
└── Desktop/
    ├── New_androidmessager/      # Native Android App (Kotlin, MaterialComponents, ViewBinding, Retrofit2)
    └── My_school/schoolXmessanger/ # Native iOS App (Swift 5, UIKit, AutoLayout, URLSession, AVFoundation)
```

### 2.1 Backend Specifications (`schoolx-backend`)
- **Runtime:** Node.js 18+ / TypeScript / Fastify Framework.
- **ORM & Database:** Prisma ORM connected to AWS RDS PostgreSQL:
  `postgresql://postgres:quantumXschool131020@schoolx-dev-db.clayisgeexl7.ap-south-1.rds.amazonaws.com:5432/schoolx?sslmode=require`
- **Voice Storage & CDN:** AWS S3 + Organized disk fallback:
  Public URL format: `https://api.schoolqx.com/uploads/voice/{schoolId}/{schoolId}_{timestamp}.m4a`
- **Live Production Base URL:** `https://api.schoolqx.com/api/v1/`
- **Standard API Envelope:**
  ```json
  {
    "status": true,
    "message": "Human readable confirmation message",
    "data": [ ... ]
  }
  ```

### 2.2 Android Specifications (`New_androidmessager`)
- **Language & SDK:** Kotlin 1.9+, compileSdk 35, minSdk 26 (Android 8.0 Oreo), targetSdk 35 (Android 15).
- **Architecture:** MVVM with ViewBinding, Kotlin Coroutines, Retrofit 2, OkHttp 3, Gson.
- **Theme:** `Theme.Material3.DayNight.NoActionBar` as base, with `Widget.MaterialComponents.BottomNavigationView` for 56dp bottom bar.
- **Inset Handling:** `StatusBarUtils.initStatusBar()` for top insets; `ViewCompat.setOnApplyWindowInsetsListener` on `bottomNavContainer` for bottom insets.

### 2.3 iOS Specifications (`schoolXmessanger`)
- **Language & SDK:** Swift 5.9+, iOS 16.0 minimum deployment target.
- **Architecture:** MVC / MVVM with programmatic UIKit + XIBs, AutoLayout with NSLayoutConstraint, AVFoundation (`AVAudioRecorder`, `AVPlayer`, `AVAudioSession`).
- **White-Label Theme:** Centralized `AppTheme.swift` providing primary (`#1E3A8A`), accent (`#2563EB`), emergency red (`#DC2626`), and status colors.

---

## 3. Authentication, Multi-Tenant Hierarchy & Role Permissions

### 3.1 Unified Master Credentials & Authentication Flow
- **Global Ecosystem Password:** `School@123` (Uniform across all accounts; fallback: `1234`).
- **Standard Default OTP:** `123456` (Prefilled in 6-box OTP entry for seamless verification).

#### Complete Authentication Journey & Strict Business Routing:
1. **Entry Point (Mandatory Country Screen):**
   - Unauthenticated app launches (`isLoggedIn == false`) ALWAYS land on `CountryListActivity` (Android) / `CountryListViewController` (iOS).
   - User selects country (e.g., India `+91`, UAE `+971`, Singapore `+65`, USA `+1`, UK `+44`).
2. **Selected Country Input Constraints:**
   - Dial code displayed cleanly without emojis.
   - Mobile number input placeholder dynamically set to `country.mobileNoHint` (e.g. `10 Digit Mobile Number eg. 9876543210` or `9 Digit Mobile Number eg. 501234567`).
   - Maximum length strictly constrained via `InputFilter.LengthFilter(country.mobileNumberLength)`.
   - Validation requires `mobile.length == country.mobileNumberLength`.
3. **Password & OTP Screen:**
   - Entering valid mobile and password directs user to `OtpActivity` (Android) / `OTPViewController` (iOS).
   - The 6 OTP input boxes are pre-filled with default code `123456`.
   - Countdown timer (60s) with resend capability.
4. **Post-OTP Business Role Routing:**
   Upon tapping "Verify OTP", the application computes:
   - `totalStaffCount` = `staff_details.size` + count of unique `principal_schools` whose `school_id` is not already in `staff_details` (exact 1:1 match with Role Selection cards).
   - `childCount` = `child_details.size`.
   Routing rules:
   - **Case 1 ($S > 1$):** `totalStaffCount > 1` $\rightarrow$ Show Role Selection screen (`RoleSelectionActivity` / `RoleSelectionViewController`).
   - **Case 2 ($C > 1$):** `childCount > 1` $\rightarrow$ Show Role Selection screen (`RoleSelectionActivity` / `RoleSelectionViewController`).
   - **Case 3 ($S \ge 1 \text{ and } C \ge 1$):** Both staff/principal and child profiles exist $\rightarrow$ Show Role Selection screen.
   - **Case 4 ($S == 1 \text{ and } C == 0$):** Exactly 1 staff/principal entry, 0 children $\rightarrow$ Auto-select staff/principal profile & go straight to School Dashboard (`SchoolMainActivity` / `SchoolTabBarController`).
   - **Case 5 ($C == 1 \text{ and } S == 0$):** Exactly 1 child entry, 0 staff $\rightarrow$ Auto-select child profile & go straight to Parent Dashboard (`ParentMainActivity` / `ParentTabBarController`).
   - **Case 6 ($S == 0 \text{ and } C == 0$):** Fallback routing based on priority role code (`p1`-`p5`).

### 3.2 Granular User Roles & Priority Hierarchy
The system uses priority codes to differentiate access and capabilities:

| Role Code | Role Name | System Authority & Scope |
| :---: | :--- | :--- |
| **`p6`** | **Super Admin / Management Trustee** | Multi-school correspondent. Can create schools, enable/disable module packages, audit financial and campus records. |
| **`p1`** | **Principal / Head of Institution** | Complete campus administrative authority. Full-school emergency broadcasts, staff leave approvals, live attendance and headcount analytics. |
| **`p2`** | **Teaching Staff / Class Teacher** | Classroom level authority. Marks student attendance, broadcasts to assigned standards/sections, applies for staff leaves, assigns homework. |
| **`p3`** | **Office Admin** | Manages student enrollment records, fee collections, certificate issuances, and official circulars. |
| **`p5`** | **Non-Teaching Staff** | Support staff (Librarian, Lab Assistant, Transport). Shift-based biometric attendance punch. |
| **`p4`** | **Student / Parent** | Read-only communication receiver (voice + text notices), applies for student leaves, views daily attendance, marks, and timetable. Multi-child sibling switching. |

### 3.3 Active Verified Demo Accounts

#### School 1: Oakridge International Global School (`sch001`)
- **Principal (`p1`):** `9876543210` \| Password: `School@123` (Dr. K. S. Ramanathan - Full School)
- **Staff (`p2`):** `9876543223` \| Password: `School@123` (Mr. Karthik Raja - Class Teacher of Std IX-A)
- **Student (`p4`):** `9876543264` \| Password: `School@123` (Swetha Mythili - Student in Std IX-A)
- **Verified Link:** Principal posts to Entire School OR Staff posts to Std IX-A $\rightarrow$ Instantly received by Swetha Mythili.

#### School 2: St. Xavier International Academy (`sch002`)
- **Principal (`p1`):** `9876544210` \| Password: `School@123` (Dr. Arumugam Pillai)
- **Staff (`p2`):** `9876544221` \| Password: `School@123` (Mr. Balaji Srinivasan)
- **Student (`p4`):** `9876544261` \| Password: `School@123` (Manoj Anandhan - Std VIII-A)

---

## 4. The 5 Core Commercial Modules & Detailed Business Logic

Every school in `schoolXManagment` can have any combination of the following 5 commercial modules enabled or disabled. When a module is enabled, its specific menus appear on the dashboard returned by `GET /dashboard/details?school_id={id}`.

```
========================================================================================
                          5 CORE COMMERCIAL MODULES (SchoolX)
========================================================================================
  [01. Communication]     [02. Attendance & Bio]     [03. Leave Management]
     - Emergency Voice        - GPS Geofenced Punch      - Staff Quota Allocation
     - Text Announcements     - Student Roll-Call        - Principal Approval
     - Digital Notices        - Live Absentee Alerts     - Parent Leave Request
     - School Events          - Campus Attendance %      - Audit Log & History
     - Homework Tracking      - Section Reports
----------------------------------------------------------------------------------------
  [04. Academics & Exams]                            [05. Admin & Analytics]
     - Dynamic Timetable                                - Live Campus Strength
     - Exam Schedules & Hall Tickets                    - Student & Sibling Directory
     - Marks & Digital Report Cards                     - Staff Profile Registry
     - AI Question Paper Generator                      - Master Academic Calendar
     - Certificate Request (TC / Bonafide)              - Performance Analytics
========================================================================================
```

---

### Module 01: Communication Suite
- **Commercial Package ID:** `communication` (Accent: Blue `#2563EB`)
- **Slugs:** `emergency_voice_message`, `text_message`, `notice_board`, `event`, `homework`

#### 1. Emergency Voice Broadcast & Multi-Date Scheduled Voice Delivery
- **Business Logic:**
  - **Principal Exclusive:** Can toggle `isEmergency = true` for high-priority red advisories. Can broadcast to **Entire School**, specific Standards, Sections, Staff Groups, or Individual Students.
  - **Staff Access:** Can broadcast normal voice announcements to their assigned Standard/Section or subject groups. Cannot toggle full-school emergency without Principal delegation.
  - **Audio Engine:** 2-minute recording limit or device audio file picker (MP3/M4A/WAV). Recorded audio is transcoded to AAC/M4A, uploaded once via multipart to backend, stored on AWS S3 (`uploads/voice/{schoolId}/...`), and returned with public URL and waveform metadata.
  - **Multi-Date Scheduled Voice Broadcasts (`Send Now` vs `Schedule Voice`):**
    - Users can switch Delivery Timing from `Send Now` to `Schedule Voice`, pick **multiple future dates** (multi-select removable chips, past dates disabled) and a **Delivery Time** strictly beyond current time (inline validation blocks past/current timestamps).
    - Backend (`POST /voice/send-voice` & `/voice/schedule`) accepts `is_scheduled`, `scheduled_dates` (ISO-8601 array), and `scheduled_time`, uploads the audio file once, and creates one `VoiceMessage` record per scheduled date with `status = 'scheduled'` and `scheduledAt = <targetTimestamp>`.
    - **Exact-Time Delivery Engine (`voice-scheduler.ts`):** Background worker polls every 15 seconds (plus immediate lazy-dispatch on feed reads) to promote due records (`status = 'scheduled' AND scheduledAt <= now`) atomically to `status = 'sent'`, stamps `createdAt = scheduledAt`, and emits `Notification` records.
    - **Zero Early Leak Guarantee:** Student/Parent endpoints (`GET /voice/get-voice-history`, `GET /dashboard/details`, `GET /communication/history`) strictly exclude `status = 'scheduled'` and `scheduledAt > now` rows, ensuring scheduled voice messages appear in student/parent apps only at the exact scheduled date and time.
    - **Sender History & Cancellation:** Sender's Voice History tab passes `include_scheduled=true`, displaying pending items with a `SCHEDULED` badge, scheduled delivery timestamp, and a `Cancel Schedule` button (`DELETE /voice/schedule/:id` / `POST /voice/cancel-schedule`).
  - **Playback Engine:** Interactive seek bar / slider with real-time scrub, duration display, and play/pause state synchronization.
  - **Dual Entry Point:**
    - Floating Red Mic button on Dashboard $\rightarrow$ Opens quick recording bottom sheet modal.
    - Quick Action "Voice Message" $\rightarrow$ Opens full-screen `VoiceBroadcastActivity` (Android) / `VoiceBroadcastViewController` (iOS) with "Send Voice" (including Multi-Date Scheduler) and "Voice History" tabs.

#### 2. Official Text Broadcast
- **Business Logic:**
  - Standard text announcements with title, multiline description, and priority tags.
  - Supports recipient selection targeting: Entire School, Selected Standards, Individual Sections, Staff-only, or Specific Students.
  - Delivered instantly to recipient dashboards, notifications, and text message inbox.

#### 3. Notice Board (Principal-Only Creation, Up to 10 Attachments, From-To Visibility Window, Role Report & Creator-Only Delete)
- **Business Logic:**
  - **Strict Principal-Only Creation (`p1` / `p6`):** Only Principal / Super Admin can create Notice Board posts (`POST /notice-board/send-notice` & `/notice-board/create`, HTTP 403 for non-Principals). Principal sees 2 tabs (`Create Notice` | `Notice Report`); Staff opens directly in `Notice Report` (Create tab hidden).
  - **Notice Creation Fields:**
    - `title` (required) & `description` (required, multiline).
    - **From Date & To Date (`visible_from`, `visible_to`):** Controls exact notice visibility window (`visible_from <= today <= visible_to`, validated `to_date >= from_date`).
    - **Recipient Flow (`intended_for`):** Exactly 3 target scopes:
      - `all` — **Entire School (All: Staff, Students & Parents)**
      - `staff` — **Staff Only**
      - `student` — **Students & Parents Only**
    - **Up to 10 Attachments in a Single Post:** Supports **Images** (`JPG`, `PNG`, `WEBP`, `HEIC`), **PDF** (`.pdf`), and **Word** (`.doc`, `.docx`) up to **10 files** per notice, uploaded via multipart to `uploads/notices/{schoolId}/...` and stored as structured JSON metadata inside `NoticeBoard.filePath` alongside `posted_by_user_id` & `posted_by_name`.
  - **Role-Targeted & Date-Window Filtered Notice Report (`GET /notice-board/get-notice`):**
    - **Principal:** Views all notices for the school with live status badges (`ACTIVE`, `UPCOMING`, `EXPIRED`), recipient audience badges (`STAFF ONLY`, `STUDENTS ONLY`, `ENTIRE SCHOOL`), and created date & time (`dd MMM yyyy • hh:mm a` in IST).
    - **Staff (`p2`, `p3`, `p5`):** Views ONLY `ACTIVE` notices (`visible_from <= today <= visible_to`) targeted to `all` or `staff`. Student-only notices are strictly excluded. The audience status badge (`STAFF ONLY` / `ENTIRE SCHOOL`) is strictly **hidden** for staff. Full creation date and time (`dd MMM yyyy • hh:mm a` in IST) is displayed on every card.
    - **Students / Parents (`p4`):** Views ONLY `ACTIVE` notices (`visible_from <= today <= visible_to`) targeted to `all` or `student` in Parent Circulars / Notice Board with clickable attachment preview and created date & time. Staff-only notices are strictly excluded.
  - **Creator-Only Delete (`DELETE /notice-board/:id` & `POST /notice-board/delete`):**
    - Backend computes `can_delete: true` strictly when `posted_by_user_id === currentUser.id` (with Principal fallback for legacy rows). Delete button is shown ONLY to the user who posted the notice.
  - **Screens:** `NoticeBoardActivity` & `ParentCircularsFragment` (Android) / `NoticeBoardViewController` & `ParentCircularsViewController` (iOS).

#### 4. Events
- **Business Logic:**
  - Categorized school events (Academic, Holiday, Examination, Sports, Cultural) with Upcoming / Today / Completed filters.

#### 4. Homework & Assignments
- **Business Logic:**
  - Teachers post subject-wise daily homework with submission deadlines.
  - Parents view pending homework with status badges (`Due`, `Submitted`, `Verified`).

---

### Module 02: Attendance & Biometric Module
- **Commercial Package ID:** `attendance_biometric` (Accent: Teal `#0D9488`)
- **Slugs:** `biometric_attendance`, `student_attendance_marking`, `attendance_report`, `absentees_report`, `student_absentees_report`

#### 1. Staff GPS Geofenced Biometric Attendance
- **Business Logic:**
  - Campus GPS coordinates (Latitude, Longitude) and radius (e.g., 250 meters) configured in `schoolXManagment` or Principal app.
  - **Staff Menu Visibility:** If the Attendance module is enabled for a school, Teaching and Non-Teaching Staff (`p2` & `p5`) must always have the 'Biometric Attendance' (`biometric_attendance`) quick action visible on their dashboard.
  - **Unconfigured Location Fallback (Zero Campus Boundaries):**
    - If the School Principal / Management has not yet registered any campus geofence location (`allCampusLocations.isEmpty`), the app disallows punch actions and explicitly presents:
      > **"Your management location not added. Please contact your school management."**
    - The Punch button is securely hidden or disabled, and attempting to punch triggers an alert dialog with this exact message.
    - Staff can still switch to the "Attendance Report" tab to view their personal punch history, shift duration, and monthly summary.
  - When campus boundaries exist:
    - Mobile device verifies hardware GPS coordinates against all registered campus boundaries.
    - If inside radius: punch succeeds with timestamp and status (`On-Time`, `Late`).
    - If outside radius: punch is rejected with distance deviation alert.
    - **Distance Formatting Requirement:** NEVER display raw meter numbers (such as `13988078m`). Always format distance via `formatDistance`:
      - Under 1,000 meters: `Xm` (e.g. `42m`)
      - 1,000 to 10,000 meters: `%.1f km` (e.g. `2.4 km`)
      - Over 10,000 meters: `%,d km` (e.g. `13,988 km`)
    - **Consolidated Hierarchy & Card Compactness:**
      - Never duplicate management cards for Principal. Single clean campus geofence card with `Manage Zones (N)` button in header.
      - Compact GPS proximity badge (`bg_card_rounded`) with vector indicator and neat 1-line or 2-line layout.
      - Hero Punch card remains directly visible on compact screens without requiring the user to scroll past giant cards.
    - **Bottom Navigation Bar & Safe Insets Architecture:**
      - Material 3 Active Indicator pill MUST have `0dp` width/height via `@style/App.BottomNav.Indicator.Transparent` so active icons never drop down or overlap labels.
      - Direct `ViewCompat.setOnApplyWindowInsetsListener` on `bottomNavContainer` with minimum 8dp clearance ensures bottom nav bar is never hidden behind 3-button system bars or gesture pills across any OEM ROM.
  - Shift timings: Teaching (`08:30 AM - 04:30 PM`) vs Non-Teaching (`08:00 AM - 05:00 PM`).

#### 2. Classroom Student Attendance Taking
- **Business Logic:**
  - Class teachers select their standard & section.
  - Fast single-tap roll-call: default all students to `Present`, tap to toggle `Absent` or `On-Duty`.
  - On submission: backend calculates attendance percentage and triggers instant automated SMS / push alerts to parents of absent students.

#### 3. Live Headcount & Absentee Analytics
- **Business Logic:**
  - Principal dashboard displays real-time campus attendance ratio (e.g., `94.2% Present`, `58 Absent`).
  - Class-wise absentee drill-down reports showing student names, parent phone numbers, and absentee reason.

---

### Module 03: Leave Management Module
- **Commercial Package ID:** `leave_management` (Accent: Purple `#7C3AED`)
- **Slugs:** `staff_leave_request`, `student_leave_request`

#### 1. Staff Annual Leave Quota Allocation & Approvals
- **Business Logic:**
  - Every staff member receives an allocated annual leave bucket at school year start:
    - **Casual Leave (CL):** e.g., 12 days
    - **Sick Leave (SL):** e.g., 10 days
    - **On-Duty (OD):** e.g., 5 days
    - **Privilege / Personal Leave (PL):** e.g., 10 days
    - **Compensatory Off (Comp-Off):** Earned through weekend duties
  - **Application Flow:** Staff selects leave category, start date, and end date. App automatically calculates working days (excluding Sundays). Staff enters reason and submits.
  - **Approval Workflow:** Request appears in Principal's "Staff Leave Approvals" inbox. Principal reviews balance and taps **Approve** or **Reject**.
  - **Automatic Quota Deduction:** Upon approval, the backend automatically deducts the approved days from that staff member's specific leave balance.

#### 2. Student Leave Requests (Parent Portal)
- **Business Logic:**
  - Parents apply for student leave directly from the mobile app (from date, to date, medical or personal reason).
  - Class teacher and Principal receive notification to approve or reject. Status is reflected live on the parent dashboard.

---

### Module 04: Academics & Examination Module
- **Commercial Package ID:** `academics_examination` (Accent: Orange `#EA580C`)
- **Slugs:** `timetable`, `exam_timetable`, `exam_marks`, `assignment`, `ai_question_paper_generation`, `certificate_request`

#### 1. Dynamic Timetables & Routines
- **Business Logic:**
  - Teachers view their daily teaching schedule (Period 1 to Period 8, subject, classroom).
  - Students view their section-specific weekly routine.

#### 2. Examination Schedules & Digital Marks
- **Business Logic:**
  - Term exam timetables (Mid-term, Quarterly, Half-yearly, Annual) with date, session, subject, and syllabus portions.
  - Teachers enter subject marks with maximum marks and pass criteria.
  - Parents view digital report cards with percentage, grade (A1, A2, B1), class rank, and teacher remarks.

#### 3. AI Question Paper Generation Tool
- **Business Logic:**
  - Teachers select subject, grade level, difficulty level (Easy, Medium, Hard), and blueprint distribution (MCQs, short answer, long essay).
  - AI engine drafts balanced question paper with answer keys, exportable to PDF for printing.

#### 4. Official Certificate Requests
- **Business Logic:**
  - Parents request Transfer Certificate (TC), Bonafide Certificate, or Conduct Certificate from the app.
  - School office processes, generates official reference numbers, and uploads signed digital copies.

---

### Module 05: Administration & Analytics Module
- **Commercial Package ID:** `admin_analytics` (Accent: Sky Blue `#0284C7`)
- **Slugs:** `school_strength`, `student_report`, `online_progress`, `school_calendar`

#### 1. Live Campus Strength Analytics
- **Business Logic:**
  - Total campus headcount breakdown: Total Boys, Total Girls, Standard-wise enrollment (LKG to XII).
  - New admission tracking, withdrawal statistics, and student-teacher ratio.

#### 2. Sibling Mapping & Multi-Child Portal
- **Business Logic:**
  - Single parent phone number mapped to multiple enrolled siblings (e.g., Harish in Std I-A and Varun in Std IV-A).
  - 1-tap sibling switcher in parent header switches context seamlessly without logging out.

---

## 5. Commercial Pricing & White-Label App SLA Rules

### 5.1 Annual Subscription Packages (Yearly Billing)

| Package | Annual Rate | Target Institution | Included Features |
| :--- | :---: | :--- | :--- |
| **SchoolX Connect** | **₹25,000 / Year** | Budget / Small Schools | Full Communication Suite (Voice Broadcast, Text Circulars, Notice Board, Homework, Events). |
| **Smart Campus** | **₹45,000 / Year** | Mid-size Institutions *(Most Popular)* | Everything in Connect + GPS Biometric Attendance + Student Roll-Call + Absentee Alerts + Staff Leave Quotas & Approvals. |
| **Enterprise All-In-One** | **₹65,000 / Year** | Large Campuses / K-12 Groups | Everything in Smart Campus + Dynamic Timetables + Exam Marks & Report Cards + AI Question Paper Generator + Certificate Requests + Headcount Analytics. |

### 5.2 White-Label Custom Branded App Add-On (User's Business Specification)
- **One-Time Custom Setup & Store Deployment Fee:** **+₹20,000 Extra** (Added to chosen annual plan).
  - Custom School Name published directly on Google Play Store & Apple App Store.
  - School's official logo, custom splash screen, brand color palette, and crest.
  - Dedicated Firebase push notification channel and custom domain.
- **Mandatory Maintenance & Cloud OS Support:** **₹20,000 payable 2 times per year (Semi-Annually)** *(₹40,000 total yearly)*.
  - Required for maintaining Apple Developer & Google Play Store OS compliance (mandatory annual API level upgrades: Android 15+, iOS 18+).
  - AWS Voice CDN storage and streaming bandwidth, daily automated cloud backups, SSL security certificate renewals, and dedicated priority support.

---

## 6. Common Architecture Files & Shared Patterns

### 6.1 Android Shared Patterns (`New_androidmessager`)
- **Theme Root:** `app/src/main/res/values/themes.xml` $\rightarrow$ Base `Theme.Material3.DayNight.NoActionBar`.
- **Bottom Navigation Style:** `Widget.App.BottomNavigationView` inherits from `Widget.MaterialComponents.BottomNavigationView`.
  - Icon size: `24dp`
  - Text typography: `11sp`, `includeFontPadding = false`
  - Insets handling: Insets applied ONLY to parent `bottomNavContainer`, listener neutralized on `bottomNav`.
  - Layout height: Fixed `56dp` with `paddingBottomSystemWindowInsets="false"`.
- **Status Bar Isolation:** `StatusBarUtils.initStatusBar(activity, headerView)` applies status bar insets directly to header, isolating decor view.
- **Global Keyboard Done Bar & Auto-Scroll Engine:** `core/utils/KeyboardAutoScrollManager.kt` initialized in `SchoolXApplication.kt` attaches an `ActivityLifecycleCallbacks` listener across all screens, showing a 48dp floating **"Done"** accessory bar directly above the soft keyboard via `WindowInsetsCompat.Type.ime()`, configuring `IME_ACTION_DONE` for single-line fields, dynamically expanding enclosing `NestedScrollView`/`ScrollView` bottom padding, and smoothly auto-scrolling on focus and every keystroke so multiline inputs never get overlapped by the keyboard.
- **Session Management:** `SessionManager.kt` persists user token, selected school, active profile, and country configuration.

### 6.2 iOS Shared Patterns (`schoolXmessanger`)
- **Theme Palette:** `AppTheme.swift` centralizes primary navy, royal blue, emergency red, and neutral grays.
- **Header Standards:** `SchoolHeaderToolbar.swift` provides reusable navigation header with school branding and back navigation.
- **Global Keyboard Done Toolbar & Auto-Scroll Engine:** `Core/Utils/KeyboardManager.swift` enabled in `AppDelegate.swift` + `UITextField/UITextView.addDoneButtonOnKeyboard()` (`UITextField+Extensions.swift`) automatically attaches a 44pt translucent **"Done"** `inputAccessoryView` to every text field/view, expands enclosing `UIScrollView` bottom `contentInset`/`verticalScrollIndicatorInsets` (or shifts non-scrollable VCs via `view.transform`), continuously scrolls to the active caret rect during multiline typing, and restores cleanly on keyboard hide.
- **Audio Architecture:** `VoiceBroadcastViewController.swift` combines `AVAudioRecorder` for mic input and `AVPlayer` for streaming playback with scrubber delegate.
- **Session & Network:** `APIService.swift` (singleton HTTP client) and `SessionManager.swift` (user credentials and active school selection).

### 6.3 Backend Shared Patterns (`schoolx-backend`)
- **Authentication Plugin:** `src/plugins/auth.ts` validates JWT bearer tokens, attaches user persona, priority type, school ID, and staff ID to `request.user`.
- **Routes Architecture:** Modular routes in `src/modules/{communication, attendance, auth, dashboard}`.
- **Prisma Schema:** `prisma/schema.prisma` defines models for `School`, `User`, `Staff`, `Student`, `SchoolMenu`, `TextMessage`, `VoiceMessage`, `AttendanceRecord`, `StaffLeave`, `StudentLeave`.

---

## 7. Continuous Maintenance Protocol

> [!IMPORTANT]
> **Mandatory Agent Guideline:**
> Whenever a new feature, menu, bug fix, or business logic rule is requested:
> 1. **Consult This File First:** Read this specification before modifying code to maintain architectural integrity.
> 2. **Apply 10-Year Senior Standards:** Maintain strict 1:1 parity, zero emojis, responsive layouts, and proper inset isolation.
> 3. **Update This File:** Immediately record any newly introduced menu, route, data model, or business rule in this document.

