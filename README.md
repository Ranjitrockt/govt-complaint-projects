# JanSeva | Government Complaint Management System

A citizen reports a pothole in Buxar. JanSeva routes it to the local roads team, records the officer’s updates and lets the citizen rate the repair. If the ticket stays open, a senior officer and then an administrator receive reminders.

An independent portfolio project by Ranjit Kumar. Use fictional data for the demo. This application has no connection to government services.

**Java 17 · Spring Boot 4 · Spring Security · JWT · JPA/Hibernate · Flyway · PostgreSQL · H2 · JUnit · Mockito**

## Run the local demo

Install a full JDK 17 or 21 and check that `java -version` and `javac -version` work. The Maven wrapper downloads dependencies on the first run. The web interface is served by Spring Boot.

- On Windows, extract the ZIP and double-click **run-demo.cmd**.
- On macOS or Linux, run `chmod +x run-demo.sh complaintSystem/mvnw` followed by `./run-demo.sh` from the repository root.

After startup, open [JanSeva](http://127.0.0.1:8080) or [Swagger UI](http://127.0.0.1:8080/docs). Keep the terminal open. Stop the server with Ctrl+C. If port 8080 is busy, set the environment variable `PORT` before running the script and use that port in the links.

### Walk through a complaint

1. Select **Citizen**. Click **+ New complaint**, select **Roads and Transport** and use **Buxar** as the district. Add a title and description, then submit. Check the assignment in the timeline.
2. Optionally attach a sample PDF, JPEG or PNG. Sign out.
3. Select **Officer** and open the same complaint. Add an inspection note and click **Start work**. Add a second note and click **Resolve complaint**.
4. Sign out and choose **Citizen** again. Open the resolved ticket, select a rating and send feedback. Check **Updates** for notifications.

The demo buttons use local accounts named `citizen@demo.test`, `officer@demo.test`, `senior@demo.test` and `admin@demo.test`. Their shared **demo-only** password is `Demo-local-2026`. The demo binds to 127.0.0.1. Restarting it clears H2 records and invalidates tokens. Uploaded files remain in `complaintSystem/uploads` when using the scripts. Keep demo uploads separate from persistent storage.

## Access and routing

| Role | Scope |
| --- | --- |
| Citizen | Submit complaints, view personal tickets and their files, upload evidence before resolution and rate each resolved complaint once |
| Officer | View assigned tickets and record progress and resolution notes |
| Senior | Review and update escalated cases in the same department and district |
| Admin | View all cases, manage assignments, create departments through the API and add officers or seniors |

- Each category maps to a department. The initial codes are `ROADS`, `WATER`, `POWER`, `SANITATION` and `GENERAL`. The ticket ID selects an officer from the matching district and department. If no officer matches, an admin gets a notice and can add staff and assign the ticket.
- Valid status changes follow **PENDING → IN_PROGRESS → RESOLVED**. Each transition needs a note. The service locks the ticket while applying changes and stores history and notifications in the same database transaction.
- The scheduler checks up to 200 overdue cases every ten minutes. At seven days from submission, matching seniors receive a notice, with admins as the fallback. At fifteen days, admins receive a notice. Resolved cases are excluded. The stored escalation level prevents the same event from repeating.
- Files are stored outside the web root under generated keys. The API checks ticket access on every download. Each ticket accepts up to three files of 5 MB each. File signatures are checked. Public use would also require malware scanning.

## Try the REST API

Import [JanSeva.postman_collection.json](JanSeva.postman_collection.json) in Postman and run the collection in order against a fresh demo. Its eight requests log in, create a ticket, verify assignment, update progress, resolve the complaint and verify feedback. The collection saves tokens and the ticket ID during the run and removes them after the final check.

In Swagger UI, call `POST /api/auth/login` with the demo email in `identifier` and the demo password in `password`. Copy the response’s `token` into **Authorize**. For other HTTP clients, use the header `Authorization: Bearer <token>`. Tokens expire after one hour. Passwords are hashed with BCrypt.

All endpoints below are relative to `/api`.

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/info` | Check whether demo mode is active |
| POST | `/auth/register`, `/auth/login` | Create a citizen account or sign in with email or mobile number |
| GET | `/me`, `/notifications` | Read the signed-in profile or the latest 50 personal notifications |
| GET, POST | `/departments` | List departments or create one as admin |
| GET, POST | `/staff` | List staff or create an officer or senior as admin |
| POST | `/complaints` | Submit a title, description, district and category code |
| GET | `/complaints?q=road&status=PENDING&departmentId=1&page=0&size=10` | Search accessible cases by title or description. Filters are optional. Page size is 1–50 |
| GET | `/complaints/{id}` | Read details, timeline, attachments and rating |
| PATCH | `/complaints/{id}/assignment` | Assign a matching `officerId` as admin |
| PATCH | `/complaints/{id}/status` | Set the next `status` and a `note` |
| POST | `/complaints/{id}/attachments` | Upload multipart field `file` |
| GET | `/complaints/{id}/attachments/{fileId}` | Download a protected file |
| POST | `/complaints/{id}/rating` | Submit `stars` from 1 to 5 and `feedback` |

## Persistent setup with PostgreSQL

Use a **fresh database**. Flyway V1 creates the new schema. Existing prototype databases require a separate migration and backup before any switch.

1. Copy `.env.example` to `.env` in the repository root. Set a unique database password, a JWT secret generated from at least 32 random bytes, an admin email and an admin password of 14–64 characters. Keep the file private.
2. Run `docker compose up --build`. Open [the portal](http://127.0.0.1:8080). Compose runs PostgreSQL 16 and the application with the `prod` profile. Named volumes keep the database and local uploads across restarts.
3. Sign in with the bootstrap admin account and add staff for a department and district. The account is created only if there is no existing admin. Register a separate citizen to try the flow. Demo accounts and Swagger are disabled.
4. Run `docker compose down` to stop both services while retaining the volumes.

To run without Docker, build the JAR and export `SPRING_PROFILES_ACTIVE=prod`, `DB_URL` (a PostgreSQL JDBC URL), `DB_USER`, `DB_PASSWORD`, `JWT_SECRET`, `ADMIN_EMAIL` and `ADMIN_PASSWORD` in the process environment. Use `UPLOAD_DIR` for a persistent file directory. Run `java -jar target/complaintSystem-1.0.0.jar` from `complaintSystem`. The standalone prod profile listens on all interfaces. Use a protected network and TLS before exposing it.

### Optional integrations

- **Amazon S3** — Set `S3_BUCKET` and `AWS_REGION` before the first upload. Supply an IAM role with permission to put, read and delete objects in a private bucket. The SDK uses its default credential chain. Changing the storage backend later requires moving existing objects.
- **SMTP** — Configure the mail settings in `.env.example` with a STARTTLS provider. Leave the host unset for in-app notices only. The worker processes up to 20 unsent notices per minute and tries each up to five times. Enabling mail later can deliver previously queued notices. Use a single worker instance to avoid duplicate deliveries.

## Build and tests

From `complaintSystem`, run `./mvnw clean verify` or `.\mvnw.cmd clean verify` in Windows PowerShell. The Maven build produces `target/complaintSystem-1.0.0.jar`.

The integration tests start a local HTTP server and H2 database. They cover authentication, role restrictions, private search and files, assignment, transitions, feedback and escalation. A Mockito test simulates an SMTP outage and retry. External SMTP and S3 credentials are unnecessary for these tests.

The backend lives under `complaintSystem/src/main/java/com/complaintSystem`. The `api` package handles HTTP requests and validation, `service` holds workflow rules, `model` defines entities and `repo` contains JPA queries. SQL migrations and the HTML, CSS and JavaScript interface are in `src/main/resources`.
