# Event Seat Booking

Java 25, Spring Boot 4.2.0, Maven and an in-memory H2 relational database. The demo seeds one open event and 500 seats at startup. All data, including user IDs and bookings, resets when the process stops.

## Run

Run `mvn spring-boot:run` from the project directory (Java 25 and Maven 3.6.3+). The Maven wrapper can be generated with `mvn wrapper:wrapper` if desired. The H2 console is at `/h2-console` (JDBC URL `jdbc:h2:mem:booking`, user `sa`, blank password).

## API

Create an anonymous user ID (no prior registration or profile is required):

```http
POST /api/users
```

```json
{"userId":"User_04217"}
```

List events and their IDs:

```http
GET /api/events
```

List currently available seats:

```http
GET /api/events/1/seats/available
```

Hold a seat for five minutes (send the returned user ID in both subsequent calls):

```http
POST /api/events/1/seats/1/hold
X-User-Id: User_04217
```

Confirm that same seat:

```http
POST /api/events/1/seats/1/confirm
X-User-Id: User_04217
```

Selecting another available seat releases the caller's previous unconfirmed hold, including across events. A user with a confirmed seat cannot select another seat. A confirmed seat remains unavailable. An unavailable seat returns `409 Conflict`; confirming a seat not held by the caller (or whose hold expired) also returns `409 Conflict`. An unknown event or seat returns `404`.

## Data model

`events` stores event details; `seat_master` stores reusable seat definitions; `event_seats` stores event-specific seat inventory and price; `seat_holds` stores current seat status (`AVAILABLE`, `HELD`, `CONFIRMED`), holder, expiry and an optimistic version; `booking_users` stores issued anonymous IDs and a version used to serialize their selections. Hibernate creates the schema at startup. H2 is configured as in-memory and does not persist across process restarts.

## Integration tests

Run `mvn test`. The H2-backed Spring integration suite covers generated IDs, inventory, seat ownership, one active seat per user across events, simultaneous competing claims, confirmation limits, expiry, and invalid identifiers. Its HTTP crowd test creates 64 users, releases 128 competing hold requests together, confirms the resulting holds through the API, and asserts each user and seat appears only once among confirmed bookings.
