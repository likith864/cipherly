# Cipherly

A messaging application built with Java 21 and Spring Boot. It supports one-to-one chats, groups with admin roles, real-time delivery over WebSocket, and per-recipient delivery and read receipts. It comes with a console client.

## Modules

| Module | What it is |
|---|---|
| `cipherly-common` | Request and response records shared by the server and the client, so they always agree on the JSON. |
| `cipherly-server` | Spring Boot REST API and WebSocket (STOMP) gateway, with PostgreSQL, Flyway and JWT security. |
| `cipherly-client` | A plain Java console app with no Spring. It uses the JDK's HTTP client and WebSocket. |

## Prerequisites

- JDK 21 (`JAVA_HOME` pointing at it)
- Maven 3.9+
- PostgreSQL 16+ with a `cipherly` user and database:
  ```sql
  CREATE USER cipherly WITH PASSWORD 'choose-one';
  CREATE DATABASE cipherly OWNER cipherly;
  ```

The tests use an in-memory H2 database, so they need neither PostgreSQL nor Docker.

## Build and test

```powershell
mvn verify
```

This runs 53 tests:
- unit tests with JUnit 5 and Mockito
- integration tests that start the app against H2
- WebSocket tests that start the server on a random port and talk STOMP to it

## Run

### 1. Server

These settings are never stored in the code. The easiest way to set them is a `.env` file:

```powershell
copy .env.example .env    # then fill in the values in .env
mvn package -DskipTests
java -jar cipherly-server\target\cipherly-server-0.0.1-SNAPSHOT.jar
```

Start the server from the project folder, because it reads `.env` from the folder it starts in. `.env` is in `.gitignore`. Environment variables of the same name take priority over the file.

| Variable | Required | Meaning |
|---|---|---|
| `CIPHERLY_DB_PASSWORD` | yes | Password of the `cipherly` database user |
| `CIPHERLY_JWT_SECRET` | yes | Base64 text of at least 32 random bytes, used to sign login tokens |
| `CIPHERLY_DB_URL` | no | Defaults to `jdbc:postgresql://127.0.0.1:5432/cipherly` |
| `CIPHERLY_DB_USER` | no | Defaults to `cipherly` |

Or set them as environment variables in PowerShell, without a file:

```powershell
mvn package -DskipTests
$env:CIPHERLY_DB_PASSWORD = [Net.NetworkCredential]::new('', (Read-Host 'DB password' -AsSecureString)).Password
$bytes = New-Object byte[] 32; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
$env:CIPHERLY_JWT_SECRET = [Convert]::ToBase64String($bytes)
java -jar cipherly-server\target\cipherly-server-0.0.1-SNAPSHOT.jar
```

Flyway creates the tables on first start. The server listens on `http://127.0.0.1:8080`, which only this machine can reach.

**API documentation:** open http://127.0.0.1:8080/swagger-ui/index.html. Log in with `POST /api/auth/login`, click **Authorize**, and paste the `accessToken`.

With a fixed `CIPHERLY_JWT_SECRET` in `.env`, logins survive a server restart. With the random one from the PowerShell commands, log in again after each restart.

### 2. Console client

Open one terminal per user, so two people can chat:

```powershell
java -jar cipherly-client\target\cipherly-client-0.0.1-SNAPSHOT.jar
```

Set `CIPHERLY_SERVER_URL` if the server is not at `http://127.0.0.1:8080`.

Run the client in a real terminal (PowerShell, Windows Terminal or cmd), not an IDE's run window. The client uses JLine for a full-screen layout:
- Output fills the screen, and the input stays at the bottom under a divider showing the open chat and whether you're live.
- Live messages print above the line you're typing without breaking it. Your messages are on the right, other people's on the left.
- Messages in chats you haven't opened go to an inbox just above the divider: one line per chat, newest first, until you open that chat. Inside a chat, only the newest arrival shows there, for 15 seconds.
- Receipts, errors and one-line results (such as `/whoami`) show briefly above the divider and go after 15 seconds or at your next Enter.
- Tab completes commands, ↑ and ↓ recall earlier lines, and passwords show as `*`.
- Ctrl+C clears what you typed, or quits on an empty line. When you quit, the terminal returns to what it showed before.

| Command | What it does |
|---|---|
| `/register`, `/login`, `/logout`, `/whoami` | Account. Logging in also connects live and puts messages that arrived while you were offline in the inbox. |
| `/users <name>` | Find people |
| `/dm <username>` | Open (or create) a direct chat |
| `/chats`, `/open <number>`, `/close` | List chats, most recent first, and open one. Opening a chat marks it as read. |
| *any text* | Send to the open chat |
| `/reply <number> <text>` | Reply to message `<number>` in the open chat (shown as `[#12]`) |
| `/info <number>` | Who your message was delivered to and read by |
| `/group create <name>` | New group, with you as admin |
| `/group add <usernames...>`, `/group remove <username>` | Manage members (admins) |
| `/group promote <username>`, `/group demote <username>` | Change roles (admins) |
| `/group adminsonly on\|off` | Only admins can post (admins) |
| `/group leave`, `/group info` | Leave, or see members and settings |
| `/help`, `/quit` | |

Example session:

```
[Rahul Kumar]> Hey Rahul, did you push the code?
[1] 13:52 you: Hey Rahul, did you push the code?
    #1 delivered by rahul
    #1 read by rahul
```

## API

| Method and path | Purpose |
|---|---|
| `POST /api/auth/register`, `POST /api/auth/login` | Register; log in for a 1-hour JWT access token and a 7-day refresh token |
| `POST /api/auth/refresh` | Swap a refresh token for a new pair (the old refresh token is used up) |
| `POST /api/auth/logout` | Revoke a refresh token |
| `GET /api/users/me`, `GET /api/users/search?q=` | Current user; find people |
| `POST /api/conversations` | Start a direct chat; returns the existing one if there is one |
| `GET /api/conversations?page=&size=`, `GET /api/conversations/{id}` | Chat list; chat details |
| `POST /api/groups` | Create a group |
| `POST /api/groups/{id}/members`, `DELETE /api/groups/{id}/members/{userId}` | Add and remove members |
| `PATCH /api/groups/{id}/members/{userId}`, `PATCH /api/groups/{id}/settings` | Change role; admins-only mode |
| `POST /api/groups/{id}/leave` | Leave a group |
| `POST /api/conversations/{id}/messages` | Send a message (also possible over WebSocket) |
| `GET /api/conversations/{id}/messages?before=&size=` | History, newest first. Loading the latest page marks the chat as read. |
| `GET /api/conversations/{id}/messages/{number}` | One message by its number in that chat |
| `GET /api/messages/undelivered` | Messages that arrived while offline |
| `POST /api/messages/ack` | Mark messages DELIVERED or READ |
| `GET /api/messages/{id}/receipts` | "Read by" list (sender only) |

WebSocket (STOMP) at `ws://127.0.0.1:8080/ws`. Send `Authorization: Bearer <token>` as a header on the WebSocket handshake; the handshake is refused without a valid token. Clients may subscribe only to `/user/...` destinations and send only to `/app/...` destinations.

| Destination | Direction | Purpose |
|---|---|---|
| `/app/conversations/{id}/send` | client → server | Send a message |
| `/app/messages/ack` | client → server | Acknowledge DELIVERED or READ |
| `/user/queue/messages` | server → client | New messages, including your own as confirmation |
| `/user/queue/receipts` | server → client | Status changes for messages you sent |
| `/user/queue/errors` | server → client | Why something you sent was rejected |

Errors use the RFC 9457 problem-details format, for example `{"status": 403, "detail": "Only admins can post in this group"}`.

## Design

```
Controller (HTTP / STOMP)  ->  Service (rules, transactions)  ->  Repository (Spring Data JPA)  ->  PostgreSQL
```

### Layers and packages

Each feature has its own package (`auth`, `user`, `conversation`, `group`, `message`, `receipt`, `realtime`), and each contains its controller, service, entities and exceptions.

### Validation rules engine (Open-Closed Principle)

Every new message passes through a `MessageRuleEngine`, which runs each `MessageRule`:
- `ConversationMembershipRule`
- `GroupPostingPermissionRule`
- `ClientMessageTypeRule`
- `ReplyTargetRule`
- `RateLimitRule`

Spring injects them sorted by `@Order`. To add a rule, add a class; no existing code changes. The interface is named `MessageRule` rather than `IMessageRule`, following Clean Code's advice against prefixes on interfaces.

### Idempotent sends

The client picks a `clientMessageId` for each message, and a unique constraint on `(sender_id, client_message_id)` backs it. A retried send returns the message that was already saved instead of saving a duplicate.

### Per-chat message numbers

Each chat numbers its messages from 1. Each conversation keeps a `message_count` counter. While sending, `MessageService` locks that conversation's row (`SELECT ... FOR UPDATE`, via `@Lock(PESSIMISTIC_WRITE)`) and takes the next number, so two people sending at the same moment can't both get the same number. A unique `(conversation_id, message_number)` constraint is the safety net. The database id (`id`) stays the internal key. Migration `V5` numbered the messages that already existed.

### Delivery state machine

`SENT → DELIVERED → READ` is enforced inside `MessageReceipt.advanceTo()`, so no code path can move a status backwards. Opening a chat marks it read with one bulk `UPDATE`.

### Events decouple messaging from WebSocket

`MessageService` publishes a `MessageSentEvent` and doesn't know WebSocket exists. `RealtimeNotifier` handles it with `@TransactionalEventListener`, so a push happens only after the database commit.

### Errors in one place

Services throw domain exceptions from a sealed hierarchy (`NotFoundException`, `ForbiddenException`, ...), and `GlobalExceptionHandler` maps each category to one HTTP status. Controllers contain no try/catch.

### Security

- Passwords are hashed with BCrypt.
- JWTs are signed with HS256 from an environment-variable secret.
- Refresh tokens are 32 random bytes. The server stores only their SHA-256 hash (`refresh_tokens` table), so a leaked database can't be used to log in.
- Each refresh token works once (rotation). If a used one is presented again, someone has a copy, so every refresh token of that user is revoked (reuse detection). `AuthService.refresh` uses `noRollbackFor` so that revocation isn't rolled back by the error that follows it.
- The client renews an expired access token by itself and retries the request, so a session lasts as long as it's used at least once every 7 days.
- The API is stateless.
- The WebSocket handshake goes through the same Spring Security JWT check as the REST API, so an invalid token never gets a connection.
- The server closes each WebSocket connection when the token that opened it expires (close code 4401, `TokenExpiryCloser`), so a connection can't outlive its token.
- The client renews its tokens a minute before they expire and reconnects. If the connection drops, it retries after 2, 5 and 10 seconds, then every 30 seconds, and fetches anything sent meanwhile (`ConnectionKeeper`).
- `StompDestinationGuard` drops any SUBSCRIBE outside `/user/...` and any SEND outside `/app/...`, so nobody can listen on or post to raw broker queues.
- Frames from one connection are handled in the order they arrive (`setPreserveReceiveOrder(true)`), so quick messages are saved in the order they were sent.
- A failed login never reveals whether the email exists.

### Entities vs DTOs

Entities stay on the server. The API returns records from `cipherly-common`, so a field like `passwordHash` cannot leak.

### Client boundaries

- Only `HttpJsonClient` knows about HTTP and Jackson.
- Only `StompClient` knows the STOMP frame format.
- Commands are registered in a `CommandRegistry`, so adding one never changes the main loop.

## Known limitations

- The rate limit is kept in memory, so it is per server instance and resets on restart. Running several servers would need a shared store such as Redis.
- The simple in-memory STOMP broker works for one server instance. Scaling out would need an external broker such as RabbitMQ.
- Logout revokes the refresh token, but an access token already issued stays valid until it expires (up to 1 hour). JWTs are checked by signature, not looked up, so they can't be revoked early without a deny-list.
- The live connection is closed when its token expires and reopened with a fresh one, so there can be a second or two without live updates once an hour. Messages sent in that gap are fetched when it reconnects.
- End-to-end encrypted secure chats (`SECURE_DIRECT`, `SECURE_GROUP`, section 9 of the problem statement) are not implemented yet. The `ENCRYPTED` message type and conversation types are reserved for them.
