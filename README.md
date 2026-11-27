# PlaceHub: College Placement Management & Career Dashboard

One portal for every placement drive, internship, application, document and result at the college.

- **backend/**: Java 17, Spring Boot 3.3 REST API (JWT auth, role-based access, JPA, H2 for development and MySQL for production)
- **frontend/**: React 18 with Vite and Tailwind CSS (responsive, with bottom navigation on mobile)
- **deploy/**: Docker setup for going live on HTTPS with MySQL and encrypted backups (see `deploy/DEPLOY.md`)

---

## 1. Run it locally

### Prerequisites
- **JDK 17 or newer** (`java -version`)
- **Node.js 18 or newer** (`node -v`)
- You do not need to install Maven. The project includes the Maven wrapper (`mvnw`, `mvnw.cmd`).

### Start the backend (port 8080)
```bash
cd backend
# Windows
mvnw.cmd spring-boot:run
# macOS / Linux
./mvnw spring-boot:run
```
The first run downloads dependencies, which takes a few minutes. It then creates `backend/data/` (H2 database) and `backend/storage/` (encrypted documents and logos), and seeds demo data.

You can also open the `backend` folder in IntelliJ IDEA or Eclipse and run `PlacementApplication`.

### Start the frontend (port 5173)
```bash
cd frontend
npm install
npm run dev
```
Open **http://localhost:5173**. The dev server forwards `/api` to the backend.

### Demo accounts
| Role | Login | Password |
|---|---|---|
| Student (Mechanical, has an offer waiting for an answer) | `23ME1001` | `student123` |
| Student (Civil, on the debarment list) | `23CV1007` | `student123` |
| Student (Computer, shows the email-verification step) | `23CE1001` | `student123` |
| Placement cell admin | `admin` | `admin123` |
| Placement officer limited to one college (PCCOE&R) | `pccoer.admin` | `admin123` |
| Recruiter (CloudPeak Software HR) | `hr@cloudpeak.example.com` (Company tab) | `recruit1234` |
| Department coordinator (Mechanical) | `coord.mech` | `coord123` |

Staff accounts must set up an authenticator app (Google Authenticator / Microsoft Authenticator) at their first login: scan the QR code, type the 6-digit code, and save the 10 backup codes. After that, every staff login asks for a code from the app.

In demo ERP mode, every seeded student PRN works with `student123`. All companies and people in the seed data are fictional.

To reset the demo data, stop the backend and delete `backend/data/` and `backend/storage/`.

---

## 2. What's in the MVP

| # | Feature | Where |
|---|---|---|
| 1 | Student login through college ERP (pluggable connector) | `erp/ErpClient`, Login page |
| 2 | Admin / coordinator login | `/api/auth/login` |
| 3 | Student profile synced from ERP | Profile |
| 4 | Placement opportunities as cards with a deadline countdown | Opportunities |
| 5 | Company information and placement history | Companies |
| 6 | Automatic eligibility check that explains failed criteria | `EligibilityService`, Opportunity page |
| 7 | Registration with resume selection | Register button |
| 8 | Application tracking with a progress timeline | My Applications |
| 9 | Internship section (season, paid/unpaid, duration filters) | Internships |
| 10 | Private, encrypted document vault (resumes, marksheets, certificates) | My Documents |
| 11 | Placement status and offers | My Placements |
| 12 | Admin dashboard, notice creation (draft, preview, publish, schedule) | Admin |
| 13 | Placement analytics with filters and Excel/CSV/PDF export | Analytics |
| 14 | Poster generator: 5 templates, PNG/JPG/PDF, batch ZIP from CSV | Posters, My Placements |
| 15 | Email / WhatsApp import with admin verification pipeline | Email Import, WhatsApp Import |

Also included:
- Calendar (day, week and month views)
- Notification centre, with optional email
- Automatic deadline reminders at 7 days, 3 days, 24 hours and 2 hours, sent only to eligible students who haven't registered
- Placed Students gallery
- Department coordinator views
- Results upload from CSV
- Audit log
- Plain-English search, for example *"mechanical internships in Pune with stipend above 15000"*

### Importing placement-cell messages (WhatsApp / email)
Open **WhatsApp Import** or **Email Import**, then paste one message or a whole batch, or upload a WhatsApp **Export chat** `.txt` file.
The importer is tuned for the Central Placement Cell's message format (bold `*headline*` with `||` / `II` separators, "Greetings from…", signature):

- **Splitting:** each message is separated automatically, whether numbered (`12)*…*`), unnumbered bold headlines, messages without a headline, or WhatsApp export timestamps.
- **Duplicates:** forwards with identical text are stored once. In the full sample file, 102 messages became 89 unique items.
- **Cleaning:** the greeting and signature are ignored, so "PCCOE, PCCOE&R, NMIET…" in the greeting and the venue "at PCCOE, Nigdi" no longer restrict eligibility.
- **Message types:** New drive, Update (reminders, postponements, test links), Shortlist, Selection, Event, Scholarship, Volunteers, Notice. The admin can change the type.
- **Fields extracted:**
  - company, role, salary ranges (`3.5 - 5.5 LPA`, `INR 5,50,000 per annum`, `16 Lakhs`), stipend, PPO package
  - branches (`CS/IT/EnTC/Mech`, `All Branches`) and batches (`2026 and 2027`)
  - "only unplaced", female-only, bond terms, minimum percentage
  - drive date, registration deadline (`04-09-2026 till 11:00 AM`), test and interview dates
  - college and company registration links, contact person
  - names and emails from shortlist and selection lists
- **Warnings:** the reviewer is warned about likely date typos (e.g. 2028 instead of 2026), attachments that weren't imported, bonds and salary ranges.

Each type has its own review action. Nothing reaches students until an admin acts.

| Type | Admin action |
|---|---|
| New drive | Edit fields → **Verify and create draft** → **Publish** (eligible students notified) |
| Update | Pick the drive (matched by company name) → new dates are applied → registered students notified |
| Shortlist / Selection | Names are matched to student accounts (by email, then name) → status updated; selection records a placement and poster |
| Event / Scholarship / Volunteers / Notice | Edit the text, pick departments, batches and colleges → **Send announcement** |

Review **new drives first** (the queue is oldest first). Later updates, shortlists and selections then attach to those drives automatically.
Students not yet in the system (they haven't logged in via ERP) show as "No match". They are matched once their accounts exist.

The extractor is offline and rule-based (`RuleBasedNoticeExtractor`, tested in `PlacementMessageTest`). Phase 2 can add an LLM-backed `NoticeExtractor` behind the same interface.

The PCCOE logo is bundled and installed as the default college logo for posters. Change it in **Settings → College**.

### Connecting the college inbox (automatic email import)
Go to **Settings → College inbox**:
1. Enter the mailbox address, e.g. `placement.cell@pccoepune.org`, or your own college email, which also receives the notices.
2. Enter an **app password**: Google Account → Security → 2-Step Verification → App passwords. This is not the normal password.
3. Set the server to `imap.gmail.com`, port 993, SSL on.
4. Optionally restrict senders (e.g. `s.rawandale@gmail.com, pccoepune.org`) or use a Gmail label as the folder.
5. **Test connection**, then **Save and start syncing**.

How sync behaves:
- **Read-only:** the inbox is checked every few minutes (configurable). The app never marks mail as read, moves it or deletes it.
- **No repeats:** each email is processed once (IMAP UID tracking plus content de-duplication).
- **Filtering:** non-placement mail is skipped.
- **Review:** new notices appear in **Email Import** for review.
- **Password safety:** the app password is stored AES-encrypted and can be removed with **Disconnect**.

If "App passwords" isn't available on a @pccoepune.org account, the college's Google Workspace admin has disabled it. Ask them to allow IMAP and app passwords, or auto-forward placement mail to a Gmail account and connect that.

### Student college-email verification (@pccoepune.org only)
After a correct ERP login, a student who hasn't verified yet is **not logged in**. They must either:
- click **Continue with Google** and pick their @pccoepune.org Google account (when Google sign-in is set up), or
- enter a college email (only `app.auth.allowed-email-domains`, default `pccoepune.org`) and type the 6-digit code emailed to it

Then they're logged in, and the verified address is used for notifications.

How the codes are protected:
- **Storage and lifetime:** codes are hashed, expire after 10 minutes and allow 5 attempts.
- **Rate limit:** at most one code per minute and six per hour.
- **One account per address:** an email can be linked to only one student.
- **Verification sessions:** the token is short-lived and can't be used as a login.
- **Two-step login:** set `app.auth.code-on-every-login: true` to require a code on every student login.

For real emails, configure SMTP in `application.yml` (`spring.mail.*`), e.g. `smtp.gmail.com:587` with the placement account and an app password. Set `APP_DEV_SHOW_CODE=false` in production.
Without SMTP (development), the code is shown on screen and in the server log.

### Sign in with Google (college accounts only)
Students and staff can log in with their college Google account. Personal Gmail and other domains are rejected on the server: the ID token must be signed by Google, issued for your client ID, have a verified email, and have `hd` = `pccoepune.org`.

Set up (10 minutes, free):
1. Go to Google Cloud Console → **APIs & Services → OAuth consent screen**. Choose **Internal** if the project is in the pccoepune.org Google Workspace (only college accounts can sign in), otherwise External.
2. **Credentials → Create credentials → OAuth client ID → Web application.**
3. Under **Authorized JavaScript origins** add `http://localhost:5173` (development) and your real site, e.g. `https://placements.pccoepune.org`. No redirect URI is needed.
4. Copy the client ID and start the backend with it:
   ```bat
   set GOOGLE_CLIENT_ID=1234567890-abc.apps.googleusercontent.com
   mvnw.cmd spring-boot:run
   ```
The Google button then appears on the login page. A student's first login must still be the ERP login (it links the PRN). Staff link Google from **Account security**. Staff still need their authenticator code after Google.

### Account security page
Everyone has **Account security** in the menu:
- **Where you're logged in:** every device with its browser, IP address and last activity. You can log out one device or everywhere else.
- **Two-step login (staff):** status, how many backup codes are left, and a button to make new codes.
- **Sign in with Google:** link your college Google account.
- **Password (staff):** at least 10 characters with letters and numbers. Changing it logs out your other devices.

---

### Drive registration forms and resume books
- **Registration form builder.** In **Opportunities → Edit → Registration form**, add the extra questions a company asks for. The types are short answer, paragraph, number, yes/no, pick one, https link and date. Each question can be required, and common ones can be added from a list. Students' name, PRN, branch, CGPA, backlogs, email, phone and resume are sent automatically, so they never retype them.
- **Registering.** Students register inside PlaceHub. The server checks every answer (required answers present, valid option, number or https link) and stores only answers to the drive's own questions.
- **Applicant exports.** The Excel, CSV and PDF exports include mobile, percentage, backlogs and one column per question. Click **Answers** on a row to see one student's answers.
- **Resume book.** Download one ZIP to send to the company. It holds every resume, named `PRN_Name.pdf`, plus `registrations.csv` with profile details and answers. It uses the status filter, or the ticked rows if you selected any. Formulas typed by students are neutralised in the CSV, and each download is written to the audit log.

### Offers, placement policy and debarment
**Offers.** When you mark an application *Selected*, the student gets an offer instead of an instant placement.
- The student accepts or declines it in **My Offers** before the deadline (default 3 days, ending 11:59 pm).
- A reminder goes out a day before the deadline. An unanswered offer expires automatically.
- Only an **accepted** offer creates the placement record and the poster.
- In **Offers**, the placement cell can:
  - upload the offer letter (stored encrypted; the student is notified)
  - change the deadline
  - record an answer the student gave on paper (a note is required and goes to the audit log)
  - withdraw an offer (this removes its placement)
- Marking an application *Joined* records the acceptance automatically.

**Placement policy** (Settings → Placement policy), the usual "one student, one job" rule:
- **Tiers:** a job is Regular, Dream (from 8 LPA) or Super Dream (from 15 LPA). The tier comes from the package, and you can override it on any drive (**Edit → Policy tier**).
- **After accepting an offer,** a student can only register for **higher-tier** jobs, and can accept at most 2 offers.
- **Same-tier offers close:** other unanswered offers at the same tier or lower close automatically.
- **Declined and expired offers count too** (on by default), so students can't collect and decline offers.
- **Internships are exempt** (on by default).
- **Students see the reason:** blocked students see it in the Eligibility table (e.g. "Accepted Regular offer from Indrayani…"), and the server refuses their registration.

**Debarment list** (Debarred):
- **Debarred students** can't register for any drive. They see the reason on their dashboard and in Eligibility.
- **Manual debarment:** debar a student by PRN, until a date or until you lift it.
- **Automatic debarment:** a student marked *Appeared: No* for 2 drives (configurable) is debarred for 30 days (configurable). Only no-shows after their last debarment count.
- **Lifting:** a debarment can be lifted early; you must give a reason, and the student is notified.

### Profile and resume builder
**Profile & resume → Resume profile:**
- **What students add:** a headline and summary, skills, projects, internships, certifications, achievements, 10th/12th/diploma marks and profile links. Links must be https.
- **Completeness meter:** shows a score and what is still missing.
- **College-format resume:** **Download college-format resume** builds an A4 PDF in the college format. It includes the logo, the ERP details (name, PRN, branch, CGPA, contact) and the education table.
- **Save to My Documents** stores the PDF as a resume, so students can pick it when registering for a drive.

**Verification:** the placement cell opens a student under **Students** and clicks **Mark verified** on school marks, projects, internships, certifications or achievements.
- A verified section is **locked**, and the server refuses any change to it. Students see a "Verified by …" badge.
- **Reopen** unlocks the section again.

### Drive day: QR check-in, slots, live status, calendar
- **Drive pass (students):** **My Applications → Drive pass** shows a QR code.
  - The code is a signed token for that registration and expires a day after the drive's last event. It can't be used to log in.
- **Check-in (staff):** **Drive check-in** (admin and coordinators) turns the phone or laptop camera into a scanner.
  - Each scan marks the student **checked in** and **Appeared: Yes**.
  - Duplicate scans and students not in the current round show an amber warning.
  - Students without a phone can be checked in by PRN.
  - Coordinators can only check in students from their own department.
  - The camera needs HTTPS (or localhost).
- **Without internet (offline check-in):** venue Wi-Fi often fails on drive day. Before the drive, tap **Keep** under **Keep on this phone** on the check-in page to save that drive's student list on the scanner phone (only the students that staff member may check in). If the connection drops, scanning and PRN check-in carry on from the saved list: the phone reads the registration inside the pass, shows the student and their round, warns about repeat scans, and keeps the check-in on the phone ("2 waiting to upload"). The page even opens from the phone with no connection. When the internet is back, the check-ins upload by themselves (or with **Upload now**) with the time they were scanned. The server checks each pass's signature at that point; a forged or expired pass, or a student the staff member may not check in, is refused and listed under **Check-ins the server refused** so it can be checked by hand. Saved lists are deleted after 36 hours and at logout; check-ins still waiting to upload are kept until they upload.
- **Interview / GD slots:** in **Opportunities → a drive → Drive day → Manage slots**, the placement cell creates a set of slots for a round (start time, minutes each, number of slots, seats, venue).
  - Students in that round see **Book a slot** and can switch until an hour before the slot starts.
  - Seats can't be overbooked, even when two students book at the same moment.
  - Deleting a slot notifies the students booked into it.
- **Live status:** a line such as "Round 2 in progress, Lab 3" is posted from the same panel, optionally with a notification. Registered students see it on My Applications and on the drive page.
- **Calendar:** each event has a **+ Google** link (opens Google Calendar with the details filled in), and **Download .ics** exports all upcoming events, with a reminder a day before each deadline, for Google Calendar, Outlook or a phone.

### Installable app, push notifications and email alerts
- **Install as an app:**
  - On Android and desktop Chrome/Edge, **Notifications → Install app** (or the browser's install icon) adds PlaceHub to the home screen or start menu. It opens full-screen like an app.
  - On iPhone: Share → **Add to Home Screen** (iOS 16.4+).
- **Offline:** the app shell loads offline, and a "You're offline" screen appears instead of the login page. Private data (`/api`) is never cached.
- **Push notifications:** students tap **Turn on** under **Notifications** and get alerts like a message, even when the portal is closed. Tapping a notification opens the right page, for example the offer.
  - The server uses the standard Web Push protocol (RFC 8291 encryption with VAPID keys, built on Java's own crypto, with no extra library).
  - Keys are generated on first start and stored encrypted. To use your own, set `APP_VAPID_PUBLIC_KEY` and `APP_VAPID_PRIVATE_KEY`.
  - Only the browsers' official push services (Google, Mozilla, Microsoft, Apple) are accepted as addresses, so the server never sends requests anywhere else.
  - Devices that uninstall the app are removed automatically.
  - Push needs **HTTPS** (or localhost).
- **Email alerts:** every notification is also emailed to the student's verified college email when SMTP is configured, with a link back to the portal. Set `APP_PUBLIC_URL` to the real address so the links work. Emails and pushes are sent in the background, so publishing a drive to 1,000 students doesn't slow down.
- **Daily email summary:** by default, new drives, deadline reminders and announcements reach students as **one email a day** (7:30 am, `APP_MAIL_DIGEST_TIME`). Offers, interview rounds and account messages are always emailed at once. Students can switch to "each one straight away" under **Notifications**. In-app and push notifications are always instant.
- **Email budget:** the portal counts every email over a rolling 24 hours and stays under `APP_MAIL_DAILY_LIMIT` (default 1,800, for Google Workspace's ~2,000/day). Less important mail stops first: instant alerts at 70% (they move to the next summary instead), summaries at 85% (the rest go out over the next hours), offers/rounds at 95%. Login and verification codes are never held back. The count survives restarts.
  - **Settings → Email sending** shows the last 24 hours by type and how many updates are waiting for the next summary.
- **Student settings:** in **Notifications**, students choose push and/or email and can mute topics (new drives, deadlines, rounds, announcements). Offers and account notices can't be muted. Everything still appears in the in-app list.

### Preparation hub and help desk
- **Prep hub (students)** has three tabs:
  - **Papers & notes:** links and uploaded files (stored privately), filterable by company.
  - **Mock tests:** timed tests. Questions reach the browser without answers, the clock runs on the server, and progress is saved as students answer. When time runs out, only answers saved before the deadline count. The answers and explanations appear after submitting, and students see their best score.
  - **Interview experiences:** seniors share how the rounds went, optionally without their name. Nothing is shown until the placement cell approves it.
- **Prep hub (admin):** **Prep hub** in the admin menu is where you add material and build mock tests (questions, 4 options, correct answer, explanation; publish or keep as a draft). You also review experiences there: publish them, or send them back with a note (for example, if one reveals confidential questions).
- **Help desk:** students raise a query by topic (drive, eligibility, documents, offer, account) and keep the whole conversation in one place.
  - Staff reply from **Help desk**, and the student gets a notification (email/push) for each reply.
  - Coordinators see only their own department's queries. The "Waiting for reply" filter shows what's pending.
  - Each student can have at most 5 open queries.

### Public website pages
Anyone can open these without logging in, from the header on the home page:
- **Placement record** (`/record`): figures for each pass-out batch.
  - Students placed and placement %, highest, median and average package, offers and number of companies.
  - A branch-wise chart and table, and a year-on-year trend.
  - Each student counts once, at their best full-time offer. Students who chose higher studies or opted out aren't counted.
  - When a batch has no student list, the % shows "—" instead of a misleading 100%.
  - It opens on the latest graduated batch; the current batch is marked *in progress*.
- **Our recruiters** (`/recruiters`): companies that hired or ran drives, with how many students they hired.
- **Placed students** (`/placed`): only students who turned on **My Placements → Show me on the college website**.
  - It shows their name, branch, company and role. It never shows packages, PRNs or contact details.
  - Students can turn this off at any time.
- **Recruit from PCCOE** (`/recruit`): headline numbers, why recruit, a contact form and a link to recruiter sign-up.
  - The form has spam protection (a hidden field and at most 5 messages per hour from one network).
  - Messages arrive in **Recruiters → Website enquiries**, where you mark them contacted or closed.
- **Home page:** now shows the latest batch at a glance and recruiter names. The record pages are cached for 5 minutes.

### Multi-college, reports, matching, alumni, privacy (Step 10)
- **Several PCET colleges:**
  - Every staff account can be limited to one college under **Settings → Staff accounts**. A college-limited officer (demo: `pccoer.admin`) only sees that college's students, applications, offers, placements, documents, debarments, help-desk queries, data requests and analytics. Other colleges' records return "not found".
  - Drives and companies stay shared.
  - Policy, mailbox, college settings and staff accounts need a group-level (all colleges) admin.
  - Group admins also get **Reports → College comparison**.
- **NAAC / NIRF reports** (**NAAC / NIRF reports** in the admin menu), for each batch and college, each with Excel export:
  - **NIRF:** "Graduation Outcome" per programme: students graduating, placed, median salary in rupees, higher studies.
  - **NAAC 5.2.1:** students placed, with programme, employer, employer contact and package.
  - **NAAC 5.2.2:** students marked *Higher studies*, with columns to fill in for the institution and programme.
- **Match score:**
  - Each open drive shows **Your profile match**: the skills found in the notice compared with the skills in the student's resume profile, listing matched and missing skills. It is plain keyword matching, not AI, and no data leaves the server.
  - Drives that don't list skills show *Eligible* instead of a made-up percentage.
  - The dashboard shows **Recommended for you**: open drives the student is eligible for and hasn't registered for, best match first.
- **Alumni referrals:**
  - Graduated students post openings at their companies. The placement cell approves them (**Prep hub → Alumni referrals**).
  - Students click **Ask for a referral** and choose whether to share their resume. The alumnus sees name, branch, batch and college email, and can download the resume only if it was shared.
- **DPDP Act 2023:**
  - Students see a privacy notice at first login, and again whenever it changes. The only optional choice is appearing on the public page; it starts at their current setting.
  - **My data & privacy** lets students download everything as one JSON file and request erasure.
  - The placement cell handles erasure requests in **Settings → Privacy requests**. Erasure deletes documents, the resume profile, contact details, notifications and devices, keeps placement records only as anonymous statistics, and disables the login.
  - Every night, old verification codes (30 days), old sessions (90 days) and notifications (400 days) are deleted.
- **WhatsApp alerts:** ready, but off until configured. Set `APP_WHATSAPP_SEND_ENABLED=true`, `APP_WHATSAPP_PHONE_NUMBER_ID`, `APP_WHATSAPP_ACCESS_TOKEN` and an approved template (`APP_WHATSAPP_TEMPLATE`, two variables: title and message) from Meta's WhatsApp Business Cloud API. Students then see a WhatsApp switch under Notifications. Messages go only to students who turn it on.
- **DigiLocker:** not built yet. The college must first register as a DigiLocker *Requester* (partners.digilocker.gov.in) to get API access and documentation. The settings are already in `application.yml` (`app.digilocker.*`); once the credentials and API documents arrive, the fetch-marksheet flow can be added on top. Until then, the placement cell verifies marks against the ERP and the uploaded marksheets.

### Marathi and Hindi (मराठी / हिंदी)
- **Choosing:** students pick English, मराठी or हिंदी on the login page or at the bottom of the menu. The choice is saved on their account, so it follows them to other devices, and staff screens always stay in English.
- **Translated screens:** login, menus, dashboard, opportunities, drive details (including the eligibility table), applications, offers, notifications and their settings, training and attendance. Dates use Marathi/Hindi month names with 0–9 digits. The coding practice pages are translated too. Other pages (documents, profile and resume builder, the rest of the prep hub, help desk, referrals, privacy) are still English and can be added the same way.
- **Notifications in their language:** the portal's automatic messages (new drives, deadline reminders, registration, status changes, offers and their reminders, selection, training, debarment, slot changes, live drive updates, help-desk replies) are written from a message catalogue in all three languages. Each student gets the in-app text, the email, the phone notification and the daily summary in their language. Text typed by staff (announcements, notes, reasons) is sent as written. Staff views and exports keep the English text.
- **Where the wording lives:** screens in `frontend/src/locales/mr.js` and `hi.js` (keyed by the English text; anything missing simply shows in English); notifications and emails in `backend/.../i18n/Messages.java` (a test fails if a message lacks Marathi or Hindi). Marathi and Hindi use the Noto Sans Devanagari font.

### Coding practice and coding tests
- **For students:** **Prep hub → Coding**. Practice problems with a statement, sample tests and an editor for C, C++, Java (class `Main`) and Python 3. **Run** tries the code on the samples or on your own input; **Submit** checks it on the samples plus hidden tests and records the verdict (Accepted, Wrong answer, Time/Memory limit, Runtime or Compile error). Only the samples' output is shown; hidden tests report pass/fail only. Code is kept as a draft in the browser per problem and language. Solved problems get a tick.
- **Timed coding tests:** listed above the problems for the branches and batch they're for. The timer starts when the student clicks **Start test** and is kept by the server, so closing the page doesn't stop it; the deadline is the duration or the test's closing time, whichever comes first. Each problem scores 0–100 by the share of tests passed by the student's best submission. Submissions after the deadline are refused.
- **For the placement cell:** **Prep hub → Coding problems** (statement, formats, constraints, sample and hidden tests, time limit; "Only for tests" keeps a problem out of practice) with **Save and check**, which runs a reference solution on every test so wrong expected outputs are caught before students see them. **Prep hub → Coding tests** sets the problems, window, duration, branches and batch, and **Results** ranks students with per-problem points, Excel export and the code behind each score (useful for spotting copied code).
- **Where code runs:** never in the backend. A separate `runner` container (`runner/`) compiles and runs each submission as a throw-away user with CPU-time, wall-time, memory, process and output limits, on a network with no internet access, with a read-only image and all Linux capabilities dropped except the few it needs to switch users. Students may run code at most once every 3 seconds and 150 times an hour. Without `APP_CODE_RUNNER_URL` the pages still show problems but Run/Submit are disabled.
- **Local development:** `docker build -t placehub/runner runner` then
  `docker run -d -p 127.0.0.1:8090:8090 -e RUNNER_TOKEN=dev-token --read-only --tmpfs /sandbox:rw,exec,size=256m,mode=0711 --cap-drop ALL --cap-add SETUID --cap-add SETGID --cap-add KILL --cap-add CHOWN --cap-add DAC_OVERRIDE --security-opt no-new-privileges --memory 1g --pids-limit 512 placehub/runner`
  and start the backend with `APP_CODE_RUNNER_URL=http://127.0.0.1:8090 APP_CODE_RUNNER_TOKEN=dev-token`.

### Drive planning: rooms, interview panels, the visiting team
- **Rooms & labs** (admin menu): the college's halls, labs, classrooms and interview cabins with seats and working computers, and a **room board** showing every drive's bookings on a chosen day. A college-limited officer sees and adds only their college's rooms (plus shared ones).
- **Drive plan** (button on each drive): 
  - **Rooms:** book rooms for the pre-placement talk, online test, GD and interviews. A room can't be booked twice for overlapping times, by any drive; the refusal says who has it.
  - **Interview panels:** each panel has a round, a room, a start time, the company's interviewers, a faculty coordinator and student volunteers. **Share students between panels** spreads the round's students evenly (in order of booked slot, then PRN), optionally keeping students who already have a panel, and can notify each student of their panel, room and time (in their language). Students can be moved between panels one by one. Students see their panel and room in **My Applications**.
  - **Visiting team:** team size and names, arrival and departure, travel, pickup, stay, meals and food preferences, equipment, the faculty host, and a checklist for the day (rooms, labs checked, pickup, guest house, lunch, volunteers, printed lists… add your own).
  - **Day sheet:** one printable page with the schedule and rooms, the visiting team, each panel with its students and a tick box, and the checklist.
- **The company's side:** on its drive page in the recruiter portal, the company fills in **Campus visit** (who is coming, travel, pickup and stay needed, lunch, equipment) and sees the room schedule, its panels and the host's name and phone. It never sees other drives' bookings, and the placement cell is shown when the company last updated its details.

### Company feedback after drives
- **Asking:** when a drive is over, its page shows **Company feedback → Ask for feedback**. The company contact gets an email with a private link (no login, works 30 days; only a fingerprint of the link is stored, and asking again replaces it). The link can also be copied and sent on WhatsApp. If there's no answer in 5 days, one reminder goes out by itself. Companies with a recruiter account can also answer on their drive page.
- **The form (about 3 minutes):** 1–5 stars for the students (technical knowledge, communication, aptitude, attitude) and the day (rooms/labs/internet, coordination, hospitality), an overall rating (the only required answer), what students were good at, **what skills were missing**, what went wrong on the day, whether they'll come back, roughly how many hires next year, and an optional line to quote.
- **Company feedback** (admin menu): average ratings, how many will come back and planned hires; every answer; averages per company; and a "To ask" list of finished drives (last 4 months) nobody has asked yet, plus links still waiting for an answer. **Excel (NAAC)** exports everything as employer feedback, including the missing-skills column for curriculum discussions.
- **Quotes on the website:** a quote appears on the public **Recruit from PCCOE** page only if the company ticked "you may quote this" **and** the placement cell clicked **Show on website**. It shows the company and the person's role, never their name.

### Weekly report for heads of department
- **What it is:** every Monday at 8 am, each head of department gets one email for their branch's final-year batch covering last week (Monday–Sunday):
  - where the batch stands: placed out of total, placement % (students choosing higher studies or opting out aren't counted), highest and median package;
  - last week: new drives open to the branch, registrations by its students, offers accepted (by name);
  - drives whose registration closes in the next two weeks, with registered / eligible from the branch (red when under half have registered);
  - **students eligible but not registering:** not placed, eligible for two or more open drives, registered for none;
  - training attendance below the policy minimum (or 75% when no minimum is set);
  - what recruiters said students lacked (company feedback from the last 60 days on drives open to the branch).
- **Setting it up:** **Settings → Weekly HOD report**. Add each head of department's college email for their branch (and any coordinators who should get it). Only college addresses (@pccoepune.org) are accepted, because the report names students. A contact can cover one college or all colleges. **Preview** shows this Monday's report; **Send now** sends it at once; **Sent** lists every email and any failure.
- **Coordinators** see their own branch's report under **Weekly report** in their menu.
- **Settings:** `APP_WEEKLY_REPORT_ENABLED` (default `true`) and `APP_WEEKLY_REPORT_CRON` (default `0 0 8 * * MON`, India time). Each contact gets at most one scheduled report a week, even if the server restarts on Monday. Reports count towards the daily email allowance.

### Training attendance (QR on the projector)
- **Sessions:** **Training** in the admin and coordinator menus. Create aptitude, soft-skills, technical or mock-interview sessions for some or all branches and batches; the students they're for are notified. Coordinators create sessions for their own branch only.
- **Taking attendance:** open the session and click **Show QR on screen** (from 15 minutes before the start). The projector shows a QR code and a 6-digit code that change every 30 seconds, plus a live count. Students scan with their phone camera (signed out? they log in and land back on the attendance page) or type the code on their **Training** page. A code works for 30–60 seconds, so a photo forwarded on WhatsApp is useless almost at once, and only students the session is for can use it. Attendance closes 30 minutes after the end; staff can mark or remove students by PRN on the session page.
- **Minimum attendance:** **Settings → Placement policy → Minimum training attendance (%)** (0 = off). Students below it can't register for drives: it appears as a "Training attendance" line in each drive's eligibility, e.g. *33% (1 of 3)*. Only compulsory, not cancelled, finished sessions count; nothing is judged until a student's first compulsory session has taken place; internships are exempt unless you tick the box.
- **Report:** **Training → Attendance report** lists students by batch and branch, lowest attendance first, with Excel export.

### Data import: student lists and past placements (Excel)
**Data import** in the admin menu brings in earlier data so the placement record, recruiter list and NAAC/NIRF reports are complete from day one.
- **Student list** (one row per student of a pass-out batch: PRN, name, branch, pass-out year; optional college, email, CGPA, backlogs, status). This gives the record its "% placed". Students marked *Higher studies* or *Opted out* / *Not interested* (in a Status or Remarks column) are left out of the %. Students who later sign in through the ERP are matched by PRN, and the ERP keeps their details current; for ERP-linked students the import only sets the career choice.
- **Past placements** (one row per offer: PRN or name, company, pass-out year; optional role, package, type, branch, stipend, location). Nobody is notified, unknown companies are created, and the records are not shown on the public placed-students wall (no consent was given for old records). Packages can be written as `5.5`, `5.5 LPA` or `₹5,50,000`.
- **How it works:** download the Excel template (or use your own sheet: headings like "PRN No.", "Name of the Student", "Year of Passing", "CTC (LPA)", "Name of Employer" are recognised; Sr. No., Remarks and other columns are ignored). The file is read in the browser and **checked first**: the page shows which columns were used, how many rows are new, updated or already there, and the exact row number and problem for every row that will be skipped. Nothing is saved until **Import**. Importing the same file again adds nothing twice.
- **Undo:** **Import history** lists every import with an Undo button. Undoing removes the placement records an import added, or the students it added who haven't used the portal yet (signed in, applied, uploaded or been placed).
- A college-limited officer can only import and undo for their own college. Up to 10,000 rows per file.

### Recruiter portal (company accounts)
- **Sign-up** at `/recruit/signup` ("Recruiters: hire from PCCOE" on the home page).
  - It needs a company email. Gmail, Yahoo, Outlook and other free addresses are refused, and so are college addresses.
  - The recruiter confirms the email with a 6-digit code.
- **Approval:** the placement cell approves the account in **Recruiters** and links it to a company (or creates the company).
  - A warning shows when the email domain doesn't match the company website.
  - Until approval, login says the account is waiting.
  - Company accounts must use an authenticator app, like staff accounts.
- **Job notification form (JNF):** recruiters submit drives through the JNF. A JNF arrives as a **draft** marked "Company JNF (review)" in Opportunities. Students see nothing until the placement cell checks it and publishes it.
- **Applicants:** for their own company's drives only, recruiters can:
  - see applicants with their details and answers
  - download resumes or the resume book
  - export to Excel
  - move students through rounds, one by one or in bulk
  - upload a results CSV (`PRN, Status, Remarks`)
- **Results:** marking a student *Selected* creates the offer for the student to accept. Recruiters can't mark *Joined*.
- **Access log:** every view and change is in the audit log under the recruiter's email. Disabling the account in **Recruiters** blocks further logins.

---

## 3. Configuration (`backend/src/main/resources/application.yml`)

| Setting | Purpose |
|---|---|
| `app.jwt.secret` / env `APP_JWT_SECRET` | **Change in production.** At least 32 characters. |
| `app.storage.encryption-key` / env `APP_STORAGE_KEY` | **Change in production.** Base64 32-byte AES key for documents. Generate one with `openssl rand -base64 32`. |
| `app.erp.mode` | `mock` (demo) or `http` (real ERP, see `HttpErpClient`) |
| `spring.mail.*` (commented out) | Fill in to send email notifications |
| `app.email-import.enabled` | `true` to poll the placement mailbox over IMAP every 10 minutes |
| `app.whatsapp.enabled` | `true` to accept the official WhatsApp Business Cloud API webhook |
| `app.seed.enabled` | Seed demo data on an empty database |
| `app.cors.allowed-origins` | Frontend origin(s) when they are not served from the same host |
| env `GOOGLE_CLIENT_ID` | OAuth web client ID for college Google sign-in (empty = button hidden) |
| env `APP_STAFF_MFA_REQUIRED` | `true` (default): staff must use an authenticator app |
| `app.auth.idle-minutes.staff / student` | Log out after this much inactivity (30 / 120 min) |
| `app.auth.lockout.*` | Lock after 5 wrong attempts per account (30 per IP) for 15 min |
| env `APP_COOKIE_SECURE` | `true` (default): session cookie only over HTTPS. Browsers still allow it on `http://localhost`. Set `false` only if you test over plain HTTP on another host |

### Use MySQL
```bash
# create nothing by hand: the database is created on first start
set DB_USER=root & set DB_PASSWORD=yourpass      # Windows (cmd)
mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=mysql
```

### Database changes (Flyway)
The database structure is versioned. Each change is a numbered SQL file, applied once and in order when the backend starts:

```
backend/src/main/resources/db/migration/
  h2/     V1__baseline.sql, V2__..., ...   (local development and tests)
  mysql/  V1__baseline.sql, V2__..., ...   (the live server)
```

- **At start-up** Flyway applies any versions the database doesn't have yet (recorded in the `flyway_schema_history`
  table), then Hibernate checks that every table and column matches the code. If anything doesn't match, the backend
  refuses to start and explains why, instead of running against a damaged database.
- **To change the structure** (new field, new table): change the entity, then add a migration with the next number to
  **both** folders with the same file name, e.g. `V2__add_training_attendance.sql`. Run the tests: `MigrationTest`
  fails if the two folders differ, and every test fails at start-up if the SQL doesn't match the entity.
- **Never edit or delete a migration that has already run on the server.** Fix mistakes with a new version.
- Status columns (application status, offer status, ...) are plain text columns, so adding a new value in the code
  needs no migration.
- MySQL can't undo structure changes halfway, so `deploy/scripts/update.sh` makes a backup before every update.
- An old local demo database (created before Flyway was added) won't match: delete `backend/data` and
  `backend/storage` and start again.

### Automatic checks (GitHub) and health alerts
- **GitHub Actions** (`.github/workflows/ci.yml`, runs on every push and pull request): backend tests; the app started
  on a real **MySQL 8.4** with every database version and the full demo data (`.github/scripts/mysql-check.sh`), which
  catches a migration that works on H2 but not MySQL; the frontend build; the docker-compose settings and all three
  Docker images. A red cross on GitHub means: don't deploy that version.
- **System health** (Settings → System health): database, last night's backup, server errors, disk space, email
  delivery, email allowance and the HTTPS certificate, checked every 10 minutes. A failing check emails
  `APP_ALERT_EMAILS` (or every admin with an email address), repeats every 12 hours while it lasts and sends a "fixed"
  email when it recovers; the admin dashboard shows a red banner meanwhile. Details in `deploy/DEPLOY.md`.

### Demo accounts and production
The demo accounts (`admin / admin123` etc.) exist only while demo data is on (`app.seed.enabled: true`, the local default).
The production setup in `deploy/` turns demo data off and creates a single first administrator from `.env` instead
(see `deploy/DEPLOY.md`).

---

## 4. Connecting the real college ERP
1. Ask the ERP vendor for a student authentication API and a profile API (the exact requests are in `deploy/DEPLOY.md`, section 6).
2. Set `APP_ERP_MODE=http`, `APP_ERP_BASE_URL`, `APP_ERP_API_KEY` (and `APP_ERP_LOGIN_PATH` / `APP_ERP_PROFILE_PATH` if the paths differ).
3. If the vendor's JSON differs, adjust the mapping in `backend/.../erp/HttpErpClient.java`. The rest of the app only uses `ErpStudentProfile`.

The portal never stores ERP passwords. It stores only the profile returned by the ERP, and refreshes it on every login.
Calls to the ERP time out after 10 seconds. If the ERP is down, students are told so (HTTP 503) and the attempt does not
count towards their lockout; a wrong password from the ERP is a normal failed login.

The demo ERP (`mock`, every student's password is `student123`) is for local use only: the production profile refuses to start with it.

## 5. WhatsApp (Phase 2)
Only the **official WhatsApp Business Cloud API** is supported. Personal groups are not scraped.
Point the Meta webhook to `https://<your-domain>/api/integrations/whatsapp/webhook` and set the verify token. Incoming messages land in **WhatsApp Import** for review.
Until then, admins paste messages into **WhatsApp Import**.

---

## 6. Security summary
- **Session cookie:** a signed token in an `httpOnly`, `Secure`, `SameSite=Strict` cookie (`PH_SESSION`, path `/api`). Page scripts can't read it, so an XSS bug can't steal sessions. Every token is tied to a server-side session row, so logout and "log out other devices" take effect immediately.
- **CSRF:** besides SameSite, every state-changing request must send `X-Requested-With: PlaceHub`. Other sites can't set this header.
- **Idle timeout and lifetime:** staff 30 min idle, students 120 min, 8 hours at most.
- **Staff two-step login:** TOTP (RFC 6238) authenticator codes with replay protection, plus 10 one-time backup codes stored as BCrypt hashes. Password-only tokens can never be used as a login.
- **College-only sign-in:** Google sign-in accepts only verified @pccoepune.org accounts, and student email verification accepts only that domain.
- **Brute-force lockout:** 5 failures per account or 30 per IP in 15 minutes lock that account/IP for 15 minutes. This covers passwords, OTPs and authenticator codes.
- **Security headers:** HSTS, `X-Content-Type-Options`, `Referrer-Policy: no-referrer`, `Permissions-Policy`, and on the API `Content-Security-Policy: default-src 'none'` with `Cache-Control: no-store`.
  - The pages get their own strict Content-Security-Policy, HSTS, `X-Frame-Options: DENY` and `Permissions-Policy` from nginx (`deploy/nginx/snippets/security-headers.conf`). Every page was checked in a browser with no blocked content.
- BCrypt staff passwords (10+ characters, letters and numbers)
- Role-based access on every route (`/api/student/**`, `/api/admin/**`, `/api/coordinator/**`)
- Coordinators are restricted to their own department on the server
- Documents are AES-256-GCM encrypted on disk under random names and are never served from a public path
  - Every lookup is scoped to the owning student; anyone else gets a 404
- File type checks (declared type plus magic bytes), a 10 MB limit, and a five-resume cap
- Audit log for logins, publishing, status changes, imports, result uploads and document views
- HTTPS: nginx in `deploy/` (TLS 1.2/1.3, Let's Encrypt with automatic renewal, HTTP redirected to HTTPS, unknown host names dropped, login rate limit)
- Behind nginx the backend trusts `X-Forwarded-For` only from the private Docker network, and nginx overwrites it, so lockouts and the audit log see the real client address
- Production start-up check: the server refuses to start with development secrets, without HTTPS, without a mail server, with a weak database password or with the demo ERP
- Student code (coding practice) runs only in the isolated `runner` container: separate user per run, resource limits, no internet, read-only image, minimal capabilities, shared-token authentication. Known limit: the runner sits on a private network with the backend, so code that escaped the per-run user could reach the backend's port; it still can't log in or reach the database, mail or internet.
- Backups: nightly, encrypted to an offline public key (`age`), database + documents, 30 daily + 12 monthly kept, restore tested

## 7. Putting it online (Step 11)
Everything needed to run PlaceHub on `https://placements.pccoepune.org` is in **`deploy/`**, with a step-by-step guide
in **[`deploy/DEPLOY.md`](deploy/DEPLOY.md)** (server, Docker, HTTPS certificate, college-domain email with SPF/DKIM/DMARC,
ERP connection, encrypted backups and restore, updates, go-live checklist).

```bash
cd deploy
./scripts/init-env.sh            # .env with fresh secrets
docker compose up -d --build     # MySQL + backend + nginx (HTTPS) + certificate renewal
./scripts/get-certificate.sh     # Let's Encrypt, once DNS points at the server
```

| Piece | File |
|---|---|
| Containers | `deploy/docker-compose.yml`, `backend/Dockerfile`, `frontend/Dockerfile` |
| nginx (HTTPS, headers, `/api` proxy, caching) | `deploy/nginx/` |
| Settings template | `deploy/.env.example` |
| Encrypted backups / restore | `deploy/backup/`, `deploy/scripts/backup.sh`, `deploy/scripts/restore.sh`, `deploy/systemd/` |
| Production Spring profile | `prod` section of `application.yml`, `config/ProductionGuard.java` |

MySQL notes: long text fields are stored as `TEXT` columns, because MySQL limits a table row to 64 KB (H2 doesn't).
The full demo data loads on MySQL 8.4, which is checked as part of this step.

## 7a. Public demo site (Render, free)

A demo copy with the fictional demo data and the demo logins, e.g. for teachers, evaluation or a portfolio. **Never put
real student data on it**: it has no backups, everyone shares the demo passwords, and the database lives in memory.

**On Render (one free service, no card needed):**
1. Push the project to GitHub (done: `ANIKETCHAVHAN2006/Placement-Project`).
2. Render → **New → Blueprint** → choose the repository. Render reads `render.yaml` and creates the `placehub-demo` web
   service (Docker, free plan, Singapore region). No settings to fill in.
3. Wait for the first build (about 10 minutes) and start (about 3 minutes). The site is at `https://placehub-demo-xxxx.onrender.com`.

What's different on the demo site (profiles `demo` and `render`):
- A yellow strip on every page says it's a demo; the login page lists the demo accounts with one-click fill-in.
- Staff and recruiters log in without an authenticator app; login codes (email verification, recruiter sign-up) are shown on screen; no emails are sent.
- Changing passwords, staff accounts, the college inbox, privacy erasure and "log out other devices" are turned off, so visitors can't lock each other out.
- Everything else works. **Every restart starts again from fresh demo data.** That includes the free plan's sleep after 15 minutes without visitors, so the site resets itself.
- The first visit after a sleep takes about 3 minutes (a tenth of a CPU). Open it a few minutes before showing it to someone. 
- Coding practice shows the problems but can't run code (that needs the separate sandbox container of the full deployment).
- `render/Dockerfile` builds the web app and the backend into one image; the backend serves the pages itself with the same security headers nginx uses.

**On your own server** (e.g. Oracle Cloud's free ARM server) with the full Docker setup: follow `deploy/DEPLOY.md`, but in
`deploy/.env` set `SPRING_PROFILES=mysql,prod,demo` and `APP_ERP_MODE=mock`. Mail and ERP settings can stay empty. That
version keeps its data (MySQL) and can run code for coding practice.

## 8. Project layout
```
backend/src/main/java/com/pccoe/placement/
  model/       JPA entities (Student, Company, Opportunity, Application, StudentDocument, Placement, Notification, ImportedNotice, ...)
  repo/        Spring Data repositories
  security/    JWT + Spring Security config
  erp/         ERP connector interface + mock/http implementations
  importing/   Email/WhatsApp ingestion, extractor, verification workflow
  service/     Eligibility, opportunities, applications, documents, placements, analytics, notifications, scheduler
  web/         REST controllers
  config/      Demo data seeder, first-admin bootstrap, production start-up check
frontend/src/
  pages/student, pages/admin, pages/coordinator, shared pages
  components/  UI kit, layout, ticket-style opportunity card, charts
  poster/      Canvas poster renderer (5 templates)
render/        Single-container demo image for Render (render.yaml at the top level)
runner/        Code runner for coding practice (Python service + Dockerfile; runs student code in a sandbox)
docs/          Sample CSVs for results upload and batch posters
deploy/        Docker Compose, nginx (HTTPS), backups, scripts and DEPLOY.md for going live
```

## 9. API quick reference
| Method | Path | Who |
|---|---|---|
| POST | `/api/auth/student-login` `{prn,password}` | public |
| POST | `/api/auth/login` `{username,password}` | public |
| POST | `/api/auth/google` `{credential}`, `/email/send-code`, `/email/verify`, `/email/verify-google`, `/mfa/verify`, `/mfa/setup-confirm` | public (sign-in steps) |
| GET/POST/DELETE | `/api/auth/me`, `/logout`, `/sessions`, `/sessions/{id}`, `/sessions/revoke-others`, `/security`, `/mfa/setup`, `/mfa/recovery-codes`, `/google/link`, `/change-password` | any logged-in |

A sign-in step returns `{user}` and sets the `PH_SESSION` cookie when it is complete. Otherwise it returns the next step (`verificationRequired`, `mfaRequired` or `mfaSetupRequired`). Scripts and tools calling the API must send `X-Requested-With: PlaceHub` on POST/PUT/DELETE.
| GET | `/api/student/dashboard`, `/opportunities?internships=&q=`, `/opportunities/{id}` | student |
| POST | `/api/student/opportunities/{id}/apply` `{resumeId, answers:{questionId: value}}` | student |
| GET | `/api/admin/opportunities/{id}/resume-book?status=SHORTLISTED&ids=1,2` | admin (ZIP) |
| GET / POST | `/api/student/offers`, `/offers/{id}/accept`, `/offers/{id}/decline` `{reason}`, `/offers/{id}/letter` | student |
| GET/PUT/POST | `/api/admin/offers[?status=]`, `/offers/{id}`, `/offers/{id}/letter`, `/offers/{id}/respond` `{accept,note}`, `/offers/{id}/revoke` `{reason}` | admin |
| GET/PUT | `/api/admin/policy` | admin |
| GET/PUT | `/api/student/resume-profile` | student |
| GET | `/api/admin/reports/batches`, `/reports/nirf?batch=&college=`, `/reports/naac?batch=&college=`, `/reports/colleges?batch=` | admin |
| GET/POST | `/api/admin/staff`, `/staff/{id}/reset-mfa`, `/staff/{id}/active` | group admin |
| GET | `/api/student/opportunities/{id}/match`, `/api/student/suggestions` | student |
| GET/POST | `/api/student/coding`, `/coding/problems/{id}[?attemptId=]`, `/coding/problems/{id}/run` `{language,code,input?,attemptId?}`, `/coding/problems/{id}/submit`, `/coding/tests/{id}/start`, `/coding/attempts/{id}`, `/coding/attempts/{id}/finish` | student |
| GET/POST/PUT | `/api/admin/coding/problems[/{id}]`, `/coding/problems/{id}/check`, `/coding/tests[/{id}]`, `/coding/tests/{id}/results`, `/coding/submissions/{id}` | admin |
| GET/POST | `/api/student/referrals`, `/referrals/{id}/request`, `/referrals/{id}/close`, `/referrals/interests/{id}/resume`; `/api/admin/referrals`, `/referrals/{id}/review` | student / admin |
| GET/POST | `/api/student/privacy`, `/privacy/consent`, `/privacy/export`, `/privacy/erasure`; `/api/admin/data-requests`, `/data-requests/{id}` | student / admin |
| GET/POST | `/api/public/site/record?batch=`, `/site/recruiters`, `/site/gallery`, `/site/enquiry` | public |
| GET/PUT | `/api/student/gallery-consent` | student |
| GET/POST | `/api/admin/enquiries`, `/enquiries/{id}` `{status,note}` | admin |
| GET/POST/PUT | `/api/student/prep`, `/prep/resources/{id}/file`, `/prep/tests/{id}/start`, `/prep/attempts/{id}`, `/prep/attempts/{id}/submit`, `/prep/experiences` | student |
| GET/POST | `/api/student/tickets`, `/tickets/{id}`, `/tickets/{id}/messages`, `/tickets/{id}/close` | student |
| GET/POST/PUT/DELETE | `/api/admin/prep`, `/prep/resources`, `/prep/tests[/{id}]`, `/prep/experiences/{id}/review` | admin |
| GET/POST | `/api/staff/helpdesk[?status=]`, `/helpdesk/{id}`, `/helpdesk/{id}/messages`, `/helpdesk/{id}/status` | admin, coordinator |
| POST/GET/PUT | `/api/student/push/subscribe`, `/push/unsubscribe`, `/push/test`, `/notification-settings` | student |
| GET/POST | `/api/student/applications/{id}/pass`, `/applications/{id}/slots`, `/applications/{id}/slot` `{slotId}` | student |
| GET/POST/PUT/DELETE | `/api/admin/weekly-report`, `/weekly-report/contacts[/{id}]`, `/weekly-report/contacts/{id}/send`, `/weekly-report/preview?department=&college=` | admin |
| GET | `/api/coordinator/weekly-report` | coordinator (own branch) |
| GET/POST | `/api/public/feedback/{token}`, `/api/public/site/testimonials` | public (private link) |
| GET/POST | `/api/admin/feedback`, `/feedback/{id}/quote` `{approve}`, `/opportunities/{id}/feedback`, `/opportunities/{id}/feedback/request` `{email}` | admin |
| GET/POST | `/api/recruiter/drives/{id}/feedback` | recruiter (own drives) |
| GET/POST/PUT/DELETE | `/api/admin/venues[/{id}]`, `/venues/board?day=`, `/opportunities/{id}/plan`, `/plan/bookings[/{id}]`, `/plan/panels[/{id}]`, `/plan/assign` `{round,keepExisting,notifyStudents}`, `/plan/move`, `/plan/visit` | admin |
| GET/PUT | `/api/recruiter/drives/{id}/visit`, `/drives/{id}/panels/{panelId}` `{interviewers}` | recruiter (own drives) |
| GET/POST | `/api/driveday/drives/{id}/roster` (list for offline use), `/api/driveday/checkin/sync` `{scans:[{clientId,opportunityId,token or prn,scannedAt}]}` | admin, coordinator |
| GET/POST/PUT/DELETE | `/api/driveday/drives`, `/checkin` `{token}`, `/checkin/manual` `{opportunityId,prn}`, `/drives/{id}/live`, `/drives/{id}/slots`, `/slots/{id}` | admin, coordinator |
| GET/POST | `/api/admin/students/{id}/resume-profile`, `/resume-profile/verify` `{section,verified}` | admin |
| POST | `/api/public/recruiters/signup`, `/verify` `{email,code}`, `/resend` | public |
| GET/POST | `/api/admin/recruiters`, `/recruiters/{id}/approve` `{companyId}`, `/recruiters/{id}/status` `{status,note}` | admin |
| GET/POST/PUT | `/api/recruiter/dashboard`, `/jnf`, `/drives/{id}`, `/drives/{id}/results` (CSV), `/drives/{id}/resume-book`, `/applications/{id}`, `/applications/bulk-status`, `/applications/{id}/resume` | recruiter (own company only) |
| GET/POST | `/api/admin/debarments`, `/debarments/{id}/lift` `{reason}` | admin |
| GET/POST/PUT/DELETE | `/api/student/documents[...]` | student |
| GET | `/api/companies`, `/api/companies/{id}`, `/api/gallery` | any logged-in |
| * | `/api/admin/...` (companies, opportunities, applications, students, placements, imports, announcements, settings, audit) | admin |
| GET | `/api/analytics/overview`, `/api/analytics/department` | admin, coordinator |
| GET/PUT | `/api/coordinator/...` | coordinator |
