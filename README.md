# Card Management System

A full-stack web application for Beyon Money card support, built with Java and Spring Boot on MySQL. A customer starts a chat, a support agent verifies the customer, and the right team decides on a card case: a card blocked by a security rule, a payment that never reached the merchant, or a lost or stolen card. The platform has five staff roles, automatic blocking rules, requests that need a second person, held payments, encrypted customer photos, and an append-only audit log of important actions.

**Project:** Integration Project (final project)
**Institution:** Bahrain Polytechnic, School of Information and Communication Technology
**Student:** Murtadha Sarhan (202203868)
**Supervisor:** Imran Khan
**Company mentor:** Rao Waqas Akram, Beyon Money

## Table of Contents

- [Features](#features)
- [Tech Stack](#tech-stack)
- [Application Details](#application-details)
- [Project Structure](#project-structure)
- [Database](#database)
- [Setup & Run](#setup--run)
- [User Roles](#user-roles)
- [Test Accounts](#test-accounts)
- [Key Modules](#key-modules)
- [ATM and Shop Simulators](#atm-and-shop-simulators)
- [Tests](#tests)
- [Notes and Limits](#notes-and-limits)

## Features

- Sign-in for five staff roles (Support Agent, Cards Team, Fraud Team Manager, Operations Manager, System Admin) with role-based pages, CSRF protection and a 30-minute session timeout
- Account lock after 3 wrong passwords within 60 minutes (both numbers are settings), unlocked through an access request that another System Admin decides
- Live customer chat over WebSocket, started with a name, a CPR number and a mobile number; each chat is tied to one browser by a secret key
- Limits on the public pages: at most 5 chats started from one browser (a random device cookie) and 50 from one network address in 15 minutes, and at most 20 wrong chat keys from one address in 15 minutes
- Identity check by the agent: the date of birth and the registered mobile number must match, plus at least one of three other checks
- Read-only customer file with masked card numbers, shown only after the customer is verified
- Automatic blocking: three wrong PINs (rule R1) and quick repeated ATM withdrawals (rule R2), with daily ATM and total limits
- Requests to unblock, to close and replace, and to refund, routed to the Cards team or the Fraud Team Manager, decided by someone other than the person who made them (maker-checker), and carried out only once
- Emergency freeze of a card by the agent
- Replacement card with a fee (5.500 BHD by default, free for fraud) and a waiting state when the wallet balance is too low
- Held payments: a shop payment is held for 60 minutes (a setting), then returned automatically or sent to review for a refund
- Encrypted customer photos (AES-256-GCM) in a private folder, deleted after 30 days
- Append-only audit log with search, covering every opened chat, customer file, request and setting change
- Notification bell for staff, and email for invitations and password reset links
- Operations dashboard, agent activity, customer ratings (thumbs up or down), a follow-up mark "Mark as contacted" and an Excel export
- Rules & limits page where the System Admin changes the rules and settings
- Menu pages, tabs, filters and search forms of the staff area load in the background (`soft-nav.js`), so the menu and the bell stay in place and the Back button and a copied link still work
- ATM and shop simulators for demonstrations
- Database built by Flyway migrations (V1 to V39) and 211 automated tests

## Tech Stack

| Layer | Technology |
|---|---|
| Backend | Java 21, Spring Boot 4.1 (Web MVC, Security, Data JPA with Hibernate, Validation, Mail) |
| Real time | WebSocket (live chat) |
| Database | MySQL 8 (`card_mgmt`), Flyway migrations |
| Frontend | Thymeleaf, HTML5, CSS3, vanilla JavaScript (no framework) |
| Reports | Apache POI (Excel) |
| Security | BCrypt (passwords), AES-256-GCM (photos), SHA-256 (chat key fingerprint) |
| Testing | JUnit 6, Mockito |
| Build | Maven (wrapper included) |
| Tools | IntelliJ IDEA, Git and GitHub, Figma (screen design), Sparx Enterprise Architect (UML and ERD), draw.io (flowcharts) |

## Application Details

| Field | Value |
|---|---|
| Application URL | http://localhost:8082 |
| Port | 8082 |
| Database | MySQL on `localhost:3306`, database `card_mgmt` |
| Time zone | Bahrain time (+03:00), set for Java and for the database session |
| Staff session | ends after 30 minutes without activity |
| Photo folder | `DOCUMENTS_DIR`, default `card-management-docs` in your user folder |
| Deployment | runs on one computer over plain HTTP (HTTPS and a real server are future work) |

## Project Structure

```
card-management-system/
├── src/main/java/bh/beyonmoney/cardsystem/
│   ├── controller/                  # Web pages and forms (20 classes)
│   │   ├── AgentChatController      # Agent workspace: chat, verify, customer file, freeze, new request
│   │   ├── TeamRequestsController   # Cards team and Fraud manager: open and decide requests
│   │   ├── AdminSettingsController  # Rules & limits
│   │   ├── OperationsController     # Operations dashboard
│   │   ├── OperationsRatingsController   # Ratings pages and Excel export
│   │   ├── ChatController           # Customer side of the chat
│   │   ├── AtmController            # ATM simulator
│   │   ├── ShopController           # Shop simulator
│   │   └── ...
│   ├── service/                     # Business rules (78 classes)
│   │   ├── BlockRuleService         # Rules R1 and R2
│   │   ├── RequestService           # Life cycle of a request, replacement and freeze
│   │   ├── HeldPaymentService       # Hold, release, refund
│   │   ├── VerificationService      # Identity check
│   │   ├── AuditService             # Writes the audit log
│   │   ├── SettingsService          # Rules and settings
│   │   ├── DocumentVault            # Encrypts customer photos
│   │   ├── HeldPaymentScheduler, ChatExpiryScheduler, DocumentCleanupScheduler, NotificationFeeder
│   │   └── ...
│   ├── repository/                  # Database access (Spring Data JPA, 20 classes)
│   ├── staff/                       # Entities (tables) and enums (44 classes)
│   ├── chat/                        # Live chat (ChatSocketHandler, WebSocketConfig)
│   ├── config/                      # SecurityConfig, DataSeeder and other settings
│   └── listener/                    # LoginEventListener: counts failed sign-ins
│
├── src/main/resources/
│   ├── templates/                   # Thymeleaf pages (HTML)
│   ├── static/                      # css, js, images, fonts
│   ├── db/migration/                # The database, step by step (V1 to V39)
│   └── application.properties       # Settings (passwords come from environment variables)
│
├── src/test/java/                   # 56 test classes, 211 tests
├── config/application.properties    # Local settings of one computer (not in git)
├── docs/make_chat_flow.py           # Draws the customer chat flowchart as an SVG
├── pom.xml, mvnw, mvnw.cmd, .mvn/   # Build files and the Maven wrapper
└── README.md
```

A request moves like this: a controller receives the form, a service applies the rules and writes the audit log, and a repository changes the database. Where something must happen only once (a refund, a decision), the database refuses the second attempt through conditional updates, unique keys and a row lock.

## Database

Database name: `card_mgmt`. Created by Flyway from an empty database (38 migration files, up to V39). 21 tables:

| Table | Description |
|---|---|
| `staff_account` | Staff users: role, status, failed sign-in count |
| `access_request` | Locked-account and access requests from staff, decided by an admin |
| `email_token` | Single-use invitation and reset links (stored as hashes) |
| `customer` | Customers: CPR, contact details |
| `wallet` | Customer wallet balance (never below zero) |
| `card` | Cards: first 6 and last 4 digits, status, limits, expiry |
| `card_transaction` | ATM, purchase, refund, fee and top-up transactions |
| `pin_attempt` | PIN attempts counted by rule R1 |
| `block_event` | Automatic blocks: rule, reason, routing, count, total |
| `held_payment` | Payments held until the return time, with the refund link |
| `request` | Unblock, close-and-replace and refund requests |
| `request_status_history` | Every status change of a request |
| `chat_session` | Customer chats: number, key fingerprint, typed details, status |
| `chat_message` | Chat messages |
| `chat_document` | Metadata of the encrypted customer photos |
| `verification_check` | Reserved for the agent's answers in the identity check; not used yet (the checks are written to `audit_log`) |
| `chat_rating` | Thumbs up or down, a comment, and permission to be contacted |
| `notification` | Bell lines for staff |
| `audit_log` | The append-only audit log |
| `rule_setting` | Rules R1 and R2: limit, window, on or off |
| `app_setting` | Other settings: release minutes, duplicate payment seconds, replacement fee |

**Constraints:** 11 CHECK constraints (for example a request cannot be decided by its creator), 18 unique keys (for example one refund per held payment, one open request per card and type), and 42 foreign keys, all `ON DELETE RESTRICT`, so nothing is deleted silently.

**Triggers:** `trg_audit_no_update` and `trg_audit_no_delete` on `audit_log` refuse any update or delete.

## Setup & Run

### Requirements

| Tool | Version | Note |
|---|---|---|
| Java (JDK) | 21 | `java -version` must say 21 |
| MySQL Server | 8.x | running on `localhost:3306` |
| Maven | not needed | the project has its own wrapper (`mvnw` and `mvnw.cmd`). The first run downloads Maven, so it needs internet once |
| IntelliJ IDEA | optional | any editor works |

### Steps

**1. Get the code**

```
git clone https://github.com/murtadha105/card-management-system.git
cd card-management-system
```

**2. Create the empty database**, as a MySQL user who can create databases. Do not create any tables by hand:

```sql
CREATE DATABASE card_mgmt CHARACTER SET utf8mb4;
```

**3. Set the environment variables.** The passwords are never written in a file of the project.

| Variable | Needed | What it is |
|---|---|---|
| `DB_USER` | yes | the MySQL user (it needs full rights on `card_mgmt`) |
| `DB_PASSWORD` | yes | the password of that user |
| `MAIL_USERNAME` | yes | the sender account of the mail server (Gmail by default). For a demonstration that sends no email, any value is accepted, but then invitation and reset emails are not delivered |
| `MAIL_PASSWORD` | yes | the password (for Gmail, an app password) |
| `MAIL_HOST`, `MAIL_PORT` | no | default `smtp.gmail.com` and `587` |
| `APP_BASE_URL` | no | the address written in email links, default `http://localhost:8082` |
| `SIMULATOR_ENABLED` | no | the ATM and shop simulators. Default `true`. Set it to `false` anywhere that is not a demonstration |
| `DOCUMENTS_DIR` | no | the private folder for the encrypted customer photos |
| `DOCUMENTS_KEY` | no | 32 random bytes in Base64. If it is missing, a key file is created next to the folder |
| `DEMO_QUICK_LOGIN` | no | `true` shows one-click sign-in buttons for the demo accounts. Default `false`. Use it only on your own computer |

**4. Start the application.** In PowerShell, from the project folder:

```powershell
$env:DB_USER = "your_mysql_user"
$env:DB_PASSWORD = "your_mysql_password"
$env:MAIL_USERNAME = "sender@example.com"
$env:MAIL_PASSWORD = "app_password_or_any_value"
$env:DEMO_QUICK_LOGIN = "true"
.\mvnw.cmd spring-boot:run
```

On Linux or macOS, use `./mvnw` and `export DB_USER=...`. In IntelliJ, open the project, put the same variables in the run configuration and press Run.

**5. Open the application.** Wait for the line `Started CardManagementSystemApplication`, then open <http://localhost:8082>. The first start creates all tables and the sample data (customers, wallets, cards, five staff accounts).

### If it does not start

| Message or sign | Cause | Fix |
|---|---|---|
| `Access denied for user` | wrong `DB_USER` or `DB_PASSWORD` | check the two variables |
| `Unknown database 'card_mgmt'` | step 2 was not done | create the database |
| `Port 8082 was already in use` | another copy is running | stop it, or close the old window |
| `Could not resolve placeholder 'MAIL_USERNAME'` | a variable is missing | set all four required variables |
| `Schema-validation: missing table` | the database is not empty or is from an older version | drop and create `card_mgmt` again |

### Commands

| Command | What it does |
|---|---|
| `.\mvnw.cmd spring-boot:run` | Starts the application on port 8082 |
| `.\mvnw.cmd test` | Runs all 211 tests (needs the database variables) |
| `.\mvnw.cmd -q -Dtest=ClassName test` | Runs one test class |

## User Roles

| Role | Access |
|---|---|
| Support Agent | Accepts customer chats, verifies the customer, reads the customer file, freezes a card, attaches photos, creates requests |
| Cards Team | Opens and decides unblock, close-and-replace and refund requests that are routed to it |
| Fraud Team Manager | Reviews requests of cards blocked as suspected fraud, with the customer's documents |
| Operations Manager | Dashboard, agent activity, customer ratings with follow-up and Excel export, read-only audit log |
| System Admin | Staff accounts, access requests, Rules & limits, audit log |
| Customer | No account: starts a chat, sends photos, looks up a request, rates the chat |

Each staff role can open only its own pages. A role that opens another role's address gets HTTP 403 (access denied).

## Test Accounts

The first start creates five staff accounts, one per role. With `DEMO_QUICK_LOGIN=true` the sign-in page shows their names as buttons: press a name to sign in. Without it, sign in with the email and the demo password that is written in `src/main/java/bh/beyonmoney/cardsystem/config/DataSeeder.java`.

| Name | Role | Email | Opens |
|---|---|---|---|
| Ahmed Al Hasan | Support Agent | ahmed.agent@example.com | `/agent/chats` |
| Khalid Al Hasan | Cards Team | khalid.cards@example.com | `/cards` |
| Fatima Al Hasan | Fraud Team Manager | fatima.fraud@example.com | `/fraud` |
| Yusuf Al Hasan | Operations Manager | yusuf.ops@example.com | `/operations` |
| Mariam Al Hasan | System Admin | mariam.admin@example.com | `/admin` |

These are demonstration accounts. A customer needs no account: the customer pages are public (`/chat/start`, `/request-status`, `/atm`, `/shop`). To start a chat as a sample customer you need a sample CPR number:

```sql
SELECT full_name, cpr, mobile FROM customer;
```

### A first demonstration

1. Open `/chat/start`. Type any name, the 9-digit CPR of a sample customer, any 8-digit mobile number and a topic, then start the chat.
2. In another browser (or a private window) sign in as **Ahmed**. Under Customer chats, accept the waiting chat.
3. Open the **Verify** tab and compare each answer with the record: the date of birth and the registered mobile number must match, plus at least one of the other three checks (you may skip one of those three).
4. The **Customer** tab now shows the customer file and the cards. For a blocked card, "Why was it blocked?" shows the reason; from there the agent creates a request.
5. Sign in as **Khalid** or **Fatima**, open the request and decide it.
6. As **Yusuf** look at the dashboard, the ratings and the audit log. As **Mariam** look at staff accounts, access requests and Rules & limits.

Use two different browsers or a private window for the second person, because two tabs of one browser share one session.

## Key Modules

### Automatic Blocking
After every PIN attempt and every ATM withdrawal, `BlockRuleService` checks the rules. **R1:** three wrong PINs within 60 minutes block the card and route the case to the Cards team. **R2:** the third ATM withdrawal attempt within 5 minutes is refused and blocks the card as suspected fraud and route the case to the Fraud Team Manager. Daily limits (500 BHD at the ATM, 1,500 BHD in total) refuse a withdrawal without blocking the card. The numbers are starting values that the System Admin changes under Rules & limits.

### Requests and Maker-Checker
An agent creates a request (unblock, close and replace, or refund). It is routed automatically, one open request is allowed per card and type, and the request moves from pending to in review to executed or rejected. A request cannot be decided by the person who created it: the code refuses it, and so does the database (`ck_not_self_approve`). Every step is written to `request_status_history` and to the audit log.

### Lost Card and Replacement
The agent can freeze a card at once. The Cards team then closes the old card and issues a new one. The fee is 5.500 BHD by default (a setting) and is free when the reason is fraud. When the wallet balance is too low, the old card is closed and the request waits until the balance covers the fee.

### Held Payments
A shop payment takes the money from the wallet and keeps it on hold. After 60 minutes (a setting) a scheduled job returns the money, or sends the payment to review when the processor did not return it, so that the Cards team can refund it once.

### Chat and Identity Check
The customer chat uses WebSocket. A chat is tied to the browser that started it by a secret key (only its SHA-256 fingerprint is stored). A waiting chat that nobody accepts ends after 60 minutes, but only if the customer has left the page. The agent must verify the customer before the customer file opens. The key is checked first: the owner of a chat is never locked out by wrong tries from the same address, and only a wrong key has to wait 15 minutes.

### Photos
Customers can send photos (JPG or PNG, up to 2 MB) in a chat. Each file is encrypted with AES-256-GCM and written with a random name to a private folder outside the project. A job deletes photos older than 30 days.

### Audit Log
Every important action is written to `audit_log`: chats and customer files that are opened, requests, card changes, automatic blocks, held payments and setting changes. The application has no edit or delete for it, and two database triggers refuse an update or a delete.

### Ratings and Excel Export
After a chat the customer can answer "Was your problem solved?" with a thumbs up or down and an optional comment. After a thumbs down the customer can allow a follow-up. The Operations Manager sees the ratings per service and per employee, marks a customer as contacted, and exports the figures to Excel (aggregated, without customer data).

## ATM and Shop Simulators

Public pages for demonstrations and tests. They are on while `SIMULATOR_ENABLED` is `true` (the default).

| Page | What it does |
|---|---|
| `/atm` | ATM simulator: PIN checks and cash withdrawals on a sample card, with rules R1 and R2 and the daily limits |
| `/shop` | Demo merchant: a payment that is held, returned or reviewed as described under Held Payments |

## Tests

The tests need the same database variables as the application, because one test starts the whole application (`contextLoads`).

```powershell
$env:DB_USER = "your_mysql_user"
$env:DB_PASSWORD = "your_mysql_password"
$env:MAIL_USERNAME = "any_value"
$env:MAIL_PASSWORD = "any_value"
.\mvnw.cmd test
```

A good result ends with `BUILD SUCCESS` and `Tests run: 211, Failures: 0, Errors: 0, Skipped: 0` (56 test classes). Without `DB_USER`, `contextLoads` fails and the concurrency tests are skipped.

Seven test classes start two actions at the same moment, for 20 rounds each. `ConcurrentClaimTest`, `ConcurrentRefundTest`, `ConcurrentAtmAndShopTest` and `ConcurrentChatAcceptTest` run on the development database, create their own rows and delete them at the end. `ConcurrentWithdrawalTest`, `ConcurrentDecisionTest` and `ReleaseAgainstRefundTest` use a separate schema, `card_mgmt_test`, because a block writes to the audit log, which cannot be deleted. The MySQL user needs the right to create it. `ConcurrentClaimTest` and `ConcurrentChatAcceptTest` also need one more staff account, `cards.agent@example.com`, which is not in the sample data: invite it first from the System Admin page. Run the tests only on a development machine.

`RoleAccessTest` needs no database: it asks every staff address with every other role and expects HTTP 403.

## Notes and Limits

- The counters of the public-page limits are kept in memory, so a restart clears them.
- The system runs on one computer over plain HTTP. HTTPS and a real server are future work.
- The staff accounts and the sample customers are demonstration data. Change the seeded passwords and turn off `DEMO_QUICK_LOGIN` and `SIMULATOR_ENABLED` before any real use.
- The audit log is append-only for the application and by database triggers. A database administrator could still change the triggers.
- The concurrency tests use two threads on one machine. They show that the second attempt is refused. They are not a load test.
- Sending email needs a real mail account. Without one, the system still works, but invitation and reset emails are not delivered.
