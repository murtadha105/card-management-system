# Card Management System

An internal web system for Beyon Money card support, built as a final project at Bahrain Polytechnic. A customer starts a chat, a support agent verifies the customer, and the right team decides on a card case: a card blocked by a security rule, a payment that never reached the merchant, or a lost or stolen card. Every action is recorded in an audit log.

> This README is written step by step. Sections 1 and 2 are here; the next sections are added after you check these two.

## 1. What you need

| Tool | Version | Note |
|---|---|---|
| Java (JDK) | 21 | `java -version` must say 21 |
| MySQL Server | 8.x | running on `localhost:3306` |
| Maven | not needed | the project has its own wrapper (`mvnw` and `mvnw.cmd`). The first run downloads Maven, so it needs internet once |
| IntelliJ IDEA | optional | any editor works |

The application listens on **port 8082**. The database must be **empty**: the tables are created by Flyway (migrations V1 to V38) when the application starts, and Hibernate only checks that they match.

## 2. Set up and run

### 2.1 Create the empty database

In MySQL (Workbench or the command line), as a user who can create databases:

```sql
CREATE DATABASE card_mgmt CHARACTER SET utf8mb4;
```

The database user that the application uses needs full rights on `card_mgmt`. Do not create any tables by hand.

### 2.2 Set the environment variables

The passwords are never written in a file of the project. They come from environment variables.

| Variable | Needed | What it is |
|---|---|---|
| `DB_USER` | yes | the MySQL user |
| `DB_PASSWORD` | yes | the password of that user |
| `MAIL_USERNAME` | yes | the sender account of the mail server (Gmail by default). For a demonstration that sends no email, any value is accepted, but then invitation and reset emails are not delivered |
| `MAIL_PASSWORD` | yes | the password (for Gmail, an app password) |
| `MAIL_HOST`, `MAIL_PORT` | no | default `smtp.gmail.com` and `587` |
| `APP_BASE_URL` | no | the address written in email links, default `http://localhost:8082` |
| `SIMULATOR_ENABLED` | no | the ATM and shop simulators (`/atm`, `/shop`). Default `true`. Set it to `false` anywhere that is not a demonstration |
| `DOCUMENTS_DIR` | no | the private folder for the encrypted customer photos. Default: `card-management-docs` in your user folder |
| `DOCUMENTS_KEY` | no | 32 random bytes in Base64. If it is missing, a key file is created next to the folder |
| `DEMO_QUICK_LOGIN` | no | `true` shows one-click sign-in buttons for the demo accounts. Default `false`. Use it only on your own computer |

### 2.3 Start it

In PowerShell, from the project folder:

```powershell
$env:DB_USER = "your_mysql_user"
$env:DB_PASSWORD = "your_mysql_password"
$env:MAIL_USERNAME = "sender@example.com"
$env:MAIL_PASSWORD = "app_password_or_any_value"
$env:DEMO_QUICK_LOGIN = "true"
.\mvnw.cmd spring-boot:run
```

Wait for the line `Started CardManagementSystemApplication`, then open <http://localhost:8082>. The first start creates all tables and the sample data (customers, wallets, cards, five staff accounts).

In IntelliJ you can instead open the project, put the same variables in the run configuration (Environment variables) and press Run.

### 2.4 If it does not start

| Message or sign | Cause | Fix |
|---|---|---|
| `Access denied for user` | wrong `DB_USER` or `DB_PASSWORD` | check the two variables |
| `Unknown database 'card_mgmt'` | step 2.1 was not done | create the database |
| `Port 8082 was already in use` | another copy is running | stop it, or close the old window |
| `Could not resolve placeholder 'MAIL_USERNAME'` | a variable is missing | set all four required variables |
| `Schema-validation: missing table` | the database is not empty or is from an older version | drop and create `card_mgmt` again |
