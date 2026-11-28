# 🎅 Secret Santa

Secret Santa draw for a company of about 150 employees.

| Part     | Folder               | Stack                                                                       |
|----------|----------------------|-----------------------------------------------------------------------------|
| Backend  | `secret-santa/`      | Java 17, Spring Boot 4.2, Spring Security (JWT), JPA, Flyway, PostgreSQL     |
| Frontend | `secret-santa-ui/`   | Angular (standalone components, signals, `@if`/`@for`, functional guards)   |

## How it works

1. **Admin uploads a CSV** (`empCode,name,email,group,role`). That file is the participant list: anyone in it joins the draw, everyone else is set to `participant=false`.
2. **Admin creates an event** (status `DRAFT`). Optionally the admin bulk-loads wishlists from an Excel file. Employees can log in (if they already have a password) and maintain their wishlist table.
3. **Admin clicks "Generate draw"**. Participants are shuffled with `SecureRandom` **inside each group** (OFFICE with OFFICE, REMOTE with REMOTE) and arranged in a circle: everybody gives to the next person and the last gives to the first. The admin sees a preview and can re-shuffle any number of times. Nothing is e-mailed yet.
4. **Admin clicks "Confirm & send"** (optionally after checking the draw with **Download Excel**). The event becomes `CONFIRMED` (locked) and each giver receives an HTML e-mail (asynchronously, with a short delay between e-mails) with the name of the person they gift to, their login ID and a fresh 8-character temporary password.
5. **Status page** shows PENDING / SENT / FAILED per giver, refreshes every 5 seconds and has a **Resend** button (a resend generates a new password). An **Event** dropdown lets the admin look at older events (read-only, no resend).
6. **Employees log in** and see **My Giftee** (the person they gift to and the receiver's wishlist, read only) and **My wishlist** (an editable table: Preference 1, Preference 2, Preference 3, Category).
7. **Delegation** (optional): an employee who will not be available when the gifts are handed out picks a colleague to collect their gift. Admins see all delegations on the **Delegations** page.

Starting a new draw after a confirmed one creates a new event; old events, assignments and wishlist items are kept.

## Prerequisites

- JDK 17
- Node.js 20.19+ / 22+ and npm
- PostgreSQL 14+
- Maven is optional (the Maven wrapper `mvnw` / `mvnw.cmd` is included)

## Database

Create an empty database. Tables are created by Flyway (`src/main/resources/db/migration/V1__init.sql`) on first start.

```sql
CREATE DATABASE "secret-santa";
```

## Environment variables (backend)

| Variable                      | Required | Default                                              | Description                                                         |
|-------------------------------|----------|------------------------------------------------------|---------------------------------------------------------------------|
| `DB_URL`                      |          | `jdbc:postgresql://localhost:5432/secret-santa`      | JDBC URL                                                            |
| `DB_USERNAME`                 |          | `postgres`                                           | DB user                                                             |
| `DB_PASSWORD`                 |          | `root` (local dev only)                              | DB password                                                         |
| `JWT_SECRET`                  |          | insecure local-dev placeholder                       | HMAC secret, **at least 32 characters**. Always set it in production |
| `ADMIN_CODE`                  |          | `admin`                                              | Login ID of the seeded admin                                        |
| `ADMIN_PASSWORD`              | **yes**  | –                                                    | Password of the seeded admin (min. 8 characters)                    |
| `ADMIN_NAME`                  |          | `Santa Admin`                                        | Display name of the seeded admin                                    |
| `ADMIN_EMAIL`                 |          | `admin@example.com`                                  | E-mail of the seeded admin                                          |
| `APP_URL`                     |          | `http://localhost:4200`                              | Link put into the e-mails                                           |
| `MAIL_ENABLED`                |          | `false`                                              | `false` = e-mails (incl. passwords) are only written to the log     |
| `MAIL_HOST`                   |          | `smtpauth.mail.saint-gobain.net`                     | SMTP host (company relay)                                           |
| `MAIL_PORT`                   |          | `587`                                                | SMTP port (AWS blocks port 25)                                      |
| `MAIL_USER`                   |          | (empty)                                              | SMTP user                                                           |
| `MAIL_PASSWORD`               |          | (empty)                                              | SMTP password                                                       |
| `MAIL_FROM`                   | **yes**  | value of `MAIL_USER`, else `secret-santa@example.com` | Sender address; use an address the company relay accepts           |
| `MAIL_SMTP_AUTH`              |          | `true`                                               | SMTP authentication on/off                                          |
| `MAIL_STARTTLS`               |          | `true`                                               | STARTTLS on/off                                                     |
| `MAIL_STARTTLS_REQUIRED`      |          | `true`                                               | Fail instead of sending unencrypted when STARTTLS is not offered    |
| `MAIL_TEST_CONNECTION`        |          | `false`                                              | `true` = refuse to start if the SMTP server is unreachable          |
| `MAIL_DELAY_MS`               |          | `1500`                                               | Pause between two e-mails during a bulk send                        |
| `SERVER_PORT`                 |          | `8080`                                               | HTTP port                                                           |

The application refuses to start when `ADMIN_PASSWORD` is missing or too short, or when `JWT_SECRET` is set to fewer than 32 characters. `application.yml` contains an insecure placeholder JWT secret for local development only; **always set your own `JWT_SECRET` in production**, because anyone who knows the secret can create valid tokens.

## Run the backend

PowerShell:

```powershell
cd secret-santa
$env:DB_PASSWORD = "postgres"
$env:JWT_SECRET = "change-me-to-a-long-random-string-of-32+-chars"
$env:ADMIN_CODE = "admin"
$env:ADMIN_PASSWORD = "ChangeMe123!"
.\mvnw.cmd spring-boot:run
```

bash:

```bash
cd secret-santa
export JWT_SECRET='change-me-to-a-long-random-string-of-32+-chars'
export ADMIN_CODE=admin ADMIN_PASSWORD='ChangeMe123!'
./mvnw spring-boot:run
```

The API listens on `http://localhost:8080`.

**Easier for local development:** instead of setting variables every time, create `secret-santa/.env` (git-ignored) with `KEY=value` lines, e.g. `ADMIN_PASSWORD=...`, `MAIL_ENABLED=true`, `MAIL_USER=...`, `MAIL_PASSWORD=...`. Spring Boot loads it automatically when started from the `secret-santa` folder; real environment variables still win. Never commit this file.

### Tests

```bash
./mvnw test
```

Tests use an in-memory H2 database (PostgreSQL mode) with the same Flyway migration, so no PostgreSQL is needed:

- `AssignmentAlgorithmTest` – nobody gets themselves, everyone gives and receives exactly once, groups are never mixed, a group of 1 is rejected, temporary passwords contain no ambiguous characters.
- `DrawServiceIntegrationTest` – regenerating a draft draw keeps wishlist items, a confirmed event cannot be confirmed again, only one DRAFT event, CSV validation, receiver hidden until confirmation.
- `WishlistUploadAndCategoryTest` – Excel import (row errors, numeric emp codes, category parsing, unknown categories → Other), re-upload replaces rows only for employees in the file, category validation on create/update.
- `AuthAndSecurityTest` – login, 401 without token, 403 for employees on `/api/admin/**`, admin access, second confirm returns 409.
- `EventHistoryTest` – event list newest first with participant counts, loading an older event, 404 for unknown ids, admin only, resend blocked for older events, Excel export (sheets, checks, missing participants, 409 without draw).
- `DelegationTest` – closed until an event exists, candidate list (no self, no inactive, no e-mails), set/change/remove, invalid delegates rejected, non-participants cannot delegate, admin-only list with the Secret Santa, e-mails on save/change/remove.

### Docker

```bash
cd secret-santa
docker build -t secret-santa-api .
docker run --rm -p 8080:8080 \
  -e DB_URL=jdbc:postgresql://host.docker.internal:5432/secret-santa \
  -e DB_USERNAME=postgres -e DB_PASSWORD=postgres \
  -e JWT_SECRET='change-me-to-a-long-random-string-of-32+-chars' \
  -e ADMIN_CODE=admin -e ADMIN_PASSWORD='ChangeMe123!' \
  -e APP_URL=https://santa.example.com \
  secret-santa-api
```

## Run the frontend

```bash
cd secret-santa-ui
npm install
npm start          # ng serve on http://localhost:4200
```

`proxy.conf.json` forwards `/api` to `http://localhost:8080`, so the UI only uses relative URLs. For production, build with `npm run build` and serve `dist/secret-santa-ui/browser` behind the same domain as the API (e.g. nginx with `/api` proxied to the backend).

## Trying it out

1. Start both apps and log in at `http://localhost:4200` with `ADMIN_CODE` / `ADMIN_PASSWORD`.
2. **Draw** page: upload `sample-employees.csv`, create an event, optionally upload `sample-wishlist.xlsx`, generate the draw, re-shuffle, then **Confirm & send**.
3. To try it without real e-mails, start the backend with `MAIL_ENABLED=false`: every e-mail is printed to the backend log (`[MAIL DISABLED] To: …`) including the login ID and temporary password, so you can log in as any employee.
4. **Status** page: watch the messages switch from PENDING to SENT, try **Resend**.

## CSV format

```csv
empCode,name,email,group,role
E1001,Alice Johnson,alice.johnson@example.com,OFFICE,EMPLOYEE
E1006,Frank Miller,frank.miller@example.com,REMOTE,
```

- Header row required; column names are case-insensitive. `empCode`, `name`, `email` are required.
- `group`: `OFFICE` (default when empty) or `REMOTE`. `role`: `EMPLOYEE` (default) or `ADMIN`.
- Every row is validated (required fields, e-mail format, group/role values, duplicate `empCode`, duplicate e-mail). The response lists created/updated counts, how many people were removed from the draw and an error per invalid row (row = line number in the file).
- **`empCode` is not case-sensitive**: `e1001` and `E1001` are the same employee, in the CSV, the wishlist Excel and at login. An existing employee keeps the spelling stored first.
- **One e-mail per person**: a row whose e-mail (ignoring case) is already used by an earlier row with another `empCode` is rejected, so nobody can be in the draw twice. Employees missing from the file are removed from the draw anyway.
- Uploading again (e.g. for next year's event) updates existing employees by `empCode`; it never creates duplicates and keeps their passwords.
- A UTF-8 BOM (as saved by Excel) is handled. Maximum file size is 5 MB.

## Wishlist

Each employee's wishlist is a table with one or more rows. Every row has:

| Column       | Rules                                                                                  |
|--------------|----------------------------------------------------------------------------------------|
| Preference 1 | required, max 500 characters                                                           |
| Preference 2 | optional, max 500 characters                                                           |
| Preference 3 | optional, max 500 characters                                                           |
| Category     | optional, **multi-select** from: Riding Gear, Shoe, Show pieces or Desk Items, Bags, Watches, Sun glasses, Electronic Accessories, Other. When "Other" is selected the employee types their own category (max 100 characters). |

- The owner adds, edits and deletes rows inline on **My wishlist**. Their Secret Santa sees the same table read-only on **My Giftee** (after confirmation).
- Preferences that are web links (`http://` / `https://`) are shown as clickable links.

### Excel initial load (admin)

On the **Draw** page, section *Upload wishlists (Excel)*, the admin uploads an `.xlsx` file (see `sample-wishlist.xlsx`). The first sheet is read; the first row is the header:

| empCode | Preference 1     | Preference 2         | Preference 3     | Category                            |
|---------|------------------|----------------------|------------------|-------------------------------------|
| E1001   | Riding gloves    | Helmet visor cleaner | Bike phone mount | Riding Gear, Electronic Accessories |
| E1005   | Wireless earbuds | Power bank           | Mystery novel    | Electronic Accessories, Books       |

- Header names are case- and space-insensitive (`Preference 1` = `preference1`). The `empCode` and `Preference 1` columns are required.
- Several rows per employee are allowed. Empty rows are skipped. Numeric emp codes are read as text.
- `Category` may contain several values separated by `,`, `;` or line breaks, matched case-insensitively against the list. Values that are not in the list (e.g. `Books`, or `Other: Books`) are stored as **Other** with that text as the custom category.
- Rows are attached to the **latest event** (an event must exist, otherwise 409). For every employee that appears in the file with at least one valid row, **their existing rows for that event are replaced**, so uploading a corrected file again is safe. Employees not in the file are not touched.
- Invalid rows (unknown `empCode`, missing Preference 1, values too long) are reported with their Excel row number; valid rows are still imported.

## Gift collection delegation

- On **Delegation**, a participant who will not be available picks **one colleague** (another active participant, searchable by name or employee ID) to collect their gift, with an optional note (max 500 characters, e.g. dates of leave). They can change or remove it at any time.
- One delegation per employee and **latest event** (table `gift_delegation`, migration `V3__gift_delegation.sql`). Nobody can delegate to themselves or to an inactive employee; non-participants (e.g. the seeded admin) cannot delegate.
- The colleague list only contains names and employee IDs (no e-mail addresses).
- **E-mails:** when a delegation is saved or changed, the chosen colleague gets "Please collect a Secret Santa gift for X" (with the note) and the employee gets a copy. When the colleague is replaced or the delegation is removed, the previous colleague gets "No longer needed", and on removal the employee gets a confirmation. Saving without changes sends nothing. The e-mails are sent in the background after saving; a mail failure is only logged and never blocks the delegation.
- Only admins see all delegations on **Delegations**: employee, collector (with e-mail), the employee's Secret Santa (once the draw exists) and the note.

## REST API

| Method | Path                                   | Role     | Description                                                   |
|--------|----------------------------------------|----------|---------------------------------------------------------------|
| POST   | `/api/auth/login`                      | public   | `{empCode, password}` → `{token, expiresAt, user}` (JWT, 12 h) |
| POST   | `/api/admin/employees/upload`          | ADMIN    | multipart `file` → upload summary                             |
| POST   | `/api/admin/wishlist/upload`           | ADMIN    | multipart `file` (.xlsx) → wishlist import summary            |
| POST   | `/api/admin/event`                     | ADMIN    | `{name?}` → create DRAFT event (409 if a DRAFT exists)        |
| POST   | `/api/admin/event/generate`            | ADMIN    | generate / re-shuffle the draft draw                          |
| GET    | `/api/admin/event`                     | ADMIN    | latest event with assignments and counts (204 if none)        |
| GET    | `/api/admin/events`                    | ADMIN    | all events, newest first `[{id, name, status, createdAt, participants}]` |
| GET    | `/api/admin/events/{id}`               | ADMIN    | one event with assignments and counts (404 if unknown)        |
| GET    | `/api/admin/events/{id}/export`        | ADMIN    | Excel file of the draw: sheet *Draw* (all pairs) + sheet *Checks* (409 if no draw yet) |
| POST   | `/api/admin/event/confirm-send`        | ADMIN    | check the SMTP login, lock the event and send e-mails (202; 400 if the mail server is unreachable; 409 if already done) |
| POST   | `/api/admin/assignments/{id}/resend`   | ADMIN    | new password + e-mail for one giver (202; 409 for older events) |
| GET    | `/api/admin/mail`                      | ADMIN    | mail settings without the password `{enabled, host, port, username, from}` |
| POST   | `/api/admin/mail/test`                 | ADMIN    | `{to}` → send a test e-mail now (204, or 400 with the SMTP error) |
| GET    | `/api/admin/delegations`               | ADMIN    | all gift collection delegations of the latest event (204 if no event) |
| GET    | `/api/me/receiver`                     | any user | receiver + their wishlist (only once CONFIRMED)               |
| GET    | `/api/me/wishlist`                     | any user | own wishlist for the latest event + `categoryOptions`         |
| POST   | `/api/me/wishlist`                     | any user | add row `{preference1, preference2?, preference3?, categories[], otherCategory?}` |
| PUT    | `/api/me/wishlist/{id}`                | owner    | update own item                                               |
| DELETE | `/api/me/wishlist/{id}`                | owner    | delete own item                                               |
| GET    | `/api/me/delegation`                   | any user | own delegation for the latest event `{open, canDelegate, message, delegate, note, updatedAt}` |
| GET    | `/api/me/delegation/candidates`        | any user | colleagues that can be picked `[{id, empCode, name}]`         |
| PUT    | `/api/me/delegation`                   | any user | `{delegateId, note?}` → create or replace own delegation      |
| DELETE | `/api/me/delegation`                   | any user | remove own delegation (204)                                   |

Errors are always returned as `{"message": "..."}`.

## Project structure

```
secret-santa/src/main/java/com/company/santa
├── domain        JPA entities + enums (Employee, Event, Assignment, WishlistItem, GiftDelegation)
├── repository    Spring Data repositories (bulk @Modifying delete for regenerating)
├── dto           Java records for requests/responses
├── service       AssignmentService, UploadService, MessageService, MailService,
│                 WishlistService, WishlistUploadService (Excel), DelegationService, AuthService,
│                 JwtService, EventService, PasswordGenerator
├── web/rest      AuthResource, AdminResource, MeResource, ApiExceptionHandler
└── config        SecurityConfig, JwtFilter, AsyncConfig, DataSeeder, SantaProperties

secret-santa-ui/src/app
├── core          auth.service, auth.interceptor, guards, models, http-error, layout/shell,
│                 wishlist-table (read-only wishlist table)
├── services      admin.service, me.service
└── pages         login, admin-draw, admin-status, admin-delegations, my-giftee, my-wishlist,
                  my-delegation
```

## Assumptions and design decisions

- **Groups**: each group that has participants needs at least 2 of them; a group with exactly 1 participant gives a 400 error naming the group. A group with 0 participants is simply skipped. The whole draw needs at least 2 participants.
- **"Latest event"** is the event with the highest id. Wishlists and "My Giftee" always refer to it. Items of older events are kept for history and are read-only.
- **One DRAFT at a time** is enforced in the service layer. Confirmation is protected at database level with a conditional `UPDATE … WHERE status = 'DRAFT'`, so two simultaneous "Confirm & send" clicks cannot both succeed.
- **CSV with errors**: valid rows are applied and invalid rows are reported; people whose row is invalid are not in the draw until the file is fixed and uploaded again. If the file has no valid rows at all, nothing is changed.
- **Uploading a new CSV while a draft draw exists** discards that draft's assignments (never wishlist items), because the participant list may have changed. The admin simply generates again.
- **Seeded admin**: created/updated at every startup from `ADMIN_CODE` / `ADMIN_PASSWORD` with `participant=false`. If the same code appears in the CSV, that person joins the draw (as everyone in the CSV does) but always keeps the ADMIN role. On restart the seeded admin's password is reset to `ADMIN_PASSWORD`.
- **Passwords**: only BCrypt hashes are stored. Employees have no password until their first e-mail. A new password is stored **only after** the e-mail was handed to the SMTP server, so a failed send never invalidates a password the person already has. Each send/resend replaces the previous password.
- **Mail check before locking**: when `MAIL_ENABLED=true`, *Confirm & send* first connects and logs in to the SMTP server. If that fails the event stays DRAFT and the admin sees the SMTP error. The Draw page shows whether sending is ON/OFF and has a *Send test e-mail* box.
- **E-mail delivery** runs on a small dedicated thread pool (`mailExecutor`). Bulk sends are sequential with `MAIL_DELAY_MS` between messages. If the app stops in the middle, the remaining messages stay PENDING and can be sent with **Resend**.
- **JWT**: HS256, valid for 12 hours, stored in `localStorage` by the UI. On every request the employee is reloaded from the database, so role changes take effect immediately. There is no server-side logout/revocation.
- **Wishlist**: Preference 1 is required; the other preferences and the category are optional. Only preferences starting with `http://` or `https://` are rendered as links (prevents `javascript:` links). Categories are stored in one column (`;`-separated, only values from the fixed list) plus a separate `other_category` column. Migration `V2__wishlist_preferences.sql` converts existing title/link/notes items to Preference 1/2/3.
- **Wishlist Excel upload** works for the latest event whether it is DRAFT or CONFIRMED, and replaces rows per employee in the file (see *Excel initial load*). Unknown categories become "Other".
- **Tests** run on H2 in PostgreSQL mode instead of Testcontainers so they need neither Docker nor a running PostgreSQL.
