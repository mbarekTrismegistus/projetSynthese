# eBank Microservices — projet de synthèse

Java 21 / Spring Boot 3.5.10 microservices, Spring Cloud, Spring AI 1.1.2, MCP Streamable HTTP and an Angular 21 client.

## Architecture

```text
Angular :4200 ──> Gateway :9999 ──> Customer Service :8056
                         │          EBank Service :8057 ──OpenFeign──> Customer Service
                         └────────> eBank Chatbot :8058
                                      ├── MCP Streamable HTTP ──> Customer Service
                                      └── MCP Streamable HTTP ──> EBank Service
                                                  │
                                           OpenAI Chat Model

Gateway :9999 ──> Credit Service :8059 ──> PostgreSQL / ebank_credit
       │                  │
       │                  └── outbox ──> Kafka :9092 ──> Notification Service :8060
       │                                                     │
       └──────────────> Notification Service ────────────────┴──> PostgreSQL / ebank_notifications
Credit and Notification services validate Keycloak access tokens and roles.

Discovery / Eureka :8761 registers the services. Config Server :8888 is available for
centralized configuration.
Telegram and Discord connect directly to the chatbot service, outside the gateway.
```

Customer Service and EBank Service use in-memory H2 databases, and Customer Service seeds Mohammed, Iman, and Yassine on first startup. A bank account stores a `customerId`; EBank Service fetches customer details synchronously with OpenFeign and returns a fallback customer if Customer Service is unavailable. The same business operations are exposed as MCP tools for the Spring AI agent. Credit Service uses PostgreSQL.

## Requirements

- Java 21
- Maven 3.9+
- Node.js 22 and npm
- An OpenAI API key for chatbot requests
- Optional Telegram and Discord bot tokens for those clients
- Docker Compose for the local Kafka, PostgreSQL, and Keycloak services used by the Suite work

Set credentials through environment variables; never commit API keys or bot tokens. Set `OPENAI_API_KEY` in the shell that starts the chatbot. Set `TELEGRAM_BOT_TOKEN` and `DISCORD_BOT_TOKEN` if you want to enable those integrations.

## Local infrastructure for the Suite project

Copy `.env.example` to `.env`, then start the local services from the repository root:

```sh
cp .env.example .env
docker compose up -d
docker compose ps
```

| Service | Local address | Purpose |
| --- | --- | --- |
| Keycloak | `http://localhost:8080` | Imported `ebank` realm and demo identities |
| PostgreSQL | `localhost:5433` | Separate `keycloak`, `ebank_credit`, and `ebank_notifications` databases |
| Kafka | `localhost:9092` | Single local KRaft broker; containers can reach it at `kafka:19092` |

The Keycloak admin console uses `KEYCLOAK_ADMIN_USERNAME` and `KEYCLOAK_ADMIN_PASSWORD` from `.env`. The imported `ebank` realm contains the following fictitious users:

| Username | Password | Realm role |
| --- | --- | --- |
| `mohammed` | `DemoClient123!` | `CLIENT` |
| `iman` | `DemoClient123!` | `CLIENT` |
| `conseiller` | `DemoConseiller123!` | `CONSEILLER` |

The Angular OIDC client is `ebank-web` (public, authorization code with PKCE); its redirect origin is `http://localhost:4200`. It is configured to include the `ebank-api` audience in access tokens. The user IDs in the realm file are fixed so the later customer-to-login mapping can use the Keycloak subject rather than a caller-supplied customer ID.

Check the realm import at `http://localhost:8080/realms/ebank/.well-known/openid-configuration`. To check Kafka, run `docker compose exec kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server kafka:19092 --list`. `docker compose down` stops the services and keeps their named volumes. PostgreSQL creates the three databases only when its volume is first initialized; Keycloak imports the realm only if it does not already exist.

Credit Service uses `ebank_credit`; Notification Service uses `ebank_notifications`. The existing customer, account, and chatbot services still use their original unauthenticated APIs; their server security integration is an upcoming task.

## Start the system

From the repository root, build all Java modules with Java 21 using `mvn -f backend/pom.xml package`. Start Docker Compose before Credit Service. Start each Java module in its own terminal, in this order:

1. `cd backend/discovery-service && mvn spring-boot:run`
2. `cd backend/customer-service && mvn spring-boot:run`
3. `cd backend/ebank-service && mvn spring-boot:run`
4. `cd backend/gateway && mvn spring-boot:run`
5. `cd backend/credit-service && mvn spring-boot:run`
6. `cd backend/notification-service && mvn spring-boot:run`
7. Set `OPENAI_API_KEY`, then `cd backend/ebank-chatbot && mvn spring-boot:run`

Docker Compose reads `.env` automatically. Maven does not: export the variables from `.env` in each relevant shell if you changed the local database password or service URLs.

The Config Server can be started with `cd backend/config-server && mvn spring-boot:run`. It is optional for the default setup because each service currently reads its own `application.yml`; the services are not configured to fetch settings from the Config Server. The server uses the native profile, and `CONFIG_REPO` sets the directory from which it serves configuration files.

Start Angular in another terminal: `cd frontend && npm install && npm start`, then open `http://localhost:4200`. Keycloak must be running for sign in. The browser client uses the `ebank-web` public OIDC client with authorization code and PKCE. Its access token is refreshed before gateway requests.

Use `mohammed` or `iman` to open **My credit**. Enter an amount and duration, review them, then explicitly confirm the submission. The page shows the generated reference and lists only applications owned by that login. Use `conseiller` to open **Dashboard**. Filter by submission date, inspect the counts and average decision time, and accept or reject a pending application with a reason. Refresh the client page to see the resulting status and open **Notifications** to see the decision message. The customer, account, and chat screens are currently shown only to the counselor in Angular; server protection for those older APIs remains to be added.

## REST and Swagger checks

The same paths work directly against the services or through the gateway at port 9999.

| Operation | Request |
| --- | --- |
| List customers | `GET http://localhost:9999/customers` |
| Find customer | `GET http://localhost:9999/customers/1` |
| Create customer | `POST http://localhost:9999/customers` with `{"name":"Sara","email":"sara@example.com"}` |
| List accounts | `GET http://localhost:9999/accounts` |
| Accounts for customer | `GET http://localhost:9999/accounts/customer/1` |
| Create account | `POST http://localhost:9999/accounts` with `{"balance":4000,"type":"current account","customerId":1}` |
| Ask chatbot | `GET http://localhost:9999/chat?query=Liste%20des%20clients` or POST plain text to `/chat` |

Swagger UI is available at `http://localhost:8056/swagger-ui.html` and `http://localhost:8057/swagger-ui.html`. Eureka's dashboard is at `http://localhost:8761`.

The MCP endpoints use `/mcp` on ports 8056 and 8057. In Postman, create an MCP request with Streamable HTTP to `http://localhost:8056/mcp` or `http://localhost:8057/mcp` and list/call the advertised tools. The chatbot loads the same tools from these two endpoints at startup.

## Credit Service API

Credit Service is available through the gateway at `http://localhost:9999/credit-requests` or directly on port 8059. Every request needs a Keycloak bearer token with the `ebank-api` audience. The client role is `CLIENT`; the counselor role is `CONSEILLER`. A client's identity comes from the token's `sub` claim, never from a request field.

| Role | Operation | Request |
| --- | --- | --- |
| Client | Submit | `POST /credit-requests` with `{"amount":2500.00,"durationMonths":12}` |
| Client | My applications | `GET /credit-requests/mine` |
| Counselor | List applications | `GET /credit-requests?from=2026-12-01&to=2026-12-31` |
| Counselor | One application | `GET /credit-requests/{reference}` |
| Counselor | Decide | `POST /credit-requests/{reference}/decision` with `{"decision":"ACCEPTED","reason":"Meets criteria"}`; `REJECTED` is also valid |
| Counselor | Dashboard | `GET /credit-requests/dashboard?from=2026-12-01&to=2026-12-31` |

The optional `from` and `to` filters are inclusive UTC dates based on submission time. The dashboard returns pending, accepted, and rejected counts plus `averageDecisionDelaySeconds` for decided applications; that value is `null` when none have been decided. A second decision returns HTTP 409. The [Postman collection](postman_collection.json) includes these requests; set its `CLIENT_TOKEN`, `CONSEILLER_TOKEN`, and `CREDIT_REFERENCE` variables after obtaining tokens through Keycloak's authorization code flow with PKCE.

## Kafka events and notifications

Credit Service writes a `SUBMITTED` or `DECIDED` event to its outbox in the same database transaction as the application. Its publisher sends pending events to the `credit.events` topic after commit, with the credit reference as Kafka key. Each event has a UUID `eventId`. If Kafka is unavailable, the outbox entry stays pending and the publisher retries. Notification Service consumes decision events into its own PostgreSQL database, using `eventId` as the primary key to prevent duplicates. Clients can read only their own notifications at `GET /notifications/mine`; the Angular **Notifications** page uses that API.

To demonstrate recovery, stop Notification Service before a counselor makes a decision. Start it again and refresh the client's Notifications page. To replay the same event, run `bash scripts/replay-credit-decision.sh CR-<uuid>` from the repository root, using the decided application's full reference. Refresh Notifications and confirm its count stays the same. The script reads the stored event and republishes it with the same key and `eventId`.

## Telegram and Discord

Create a Telegram bot with BotFather and set `TELEGRAM_BOT_TOKEN` before starting the chatbot. It polls Telegram for text messages and sends each question to the same `EBankAgent` used by the web controller. The Telegram library's current Spring Boot long-polling integration follows its [official Spring Boot example](https://rubenlagus.github.io/TelegramBotsDocumentation/lesson-9.html).

Create a Discord application and bot, invite it to a server with application-command permission, and set `DISCORD_BOT_TOKEN` before starting the chatbot. The bot registers `/ask query:<question>` and sends the question to the same agent. Its listener uses JDA's slash-command interaction model.

Tokens are optional; the chatbot starts without either bot. Discord slash commands may take a short time to appear after their initial registration.

## Data storage

Customer Service and EBank Service use in-memory H2 databases. Their data resets when the corresponding service restarts. Credit Service stores applications, final decisions, and pending events in PostgreSQL. Notification Service stores client notifications in its own PostgreSQL database. The chatbot requires a valid OpenAI API key for model requests; the credit and notification REST APIs do not.
