# Event Seat Booking Design

## Main pieces

The application is a Java 25 / Spring Boot service. `controller` exposes the REST API, `service` implements booking rules and transaction retries, `dao` contains Spring Data repositories, and `domain` maps the model with JPA/Hibernate. `demo` seeds one open event with 500 seats at startup; `dto` contains API response records. Hibernate generates the schema in an in-memory H2 database, so application data resets on restart.

The end-to-end request sequence is shown in [booking-e2e.puml](src/main/resources/diagrams/booking-e2e.puml). The tables and relationships are shown in [booking-database.puml](src/main/resources/diagrams/booking-database.puml).

## Data stored

- `events`: event name, opening time, and `OPEN` / `CLOSED` status.
- `seat_master`: reusable seat number and section.
- `event_seats`: which seats belong to an event and their price; composite key `(event_id, seat_id)`.
- `seat_holds`: the current `AVAILABLE`, `HELD`, or `CONFIRMED` state for each event seat; composite key `(event_id, seat_id)`, current user, hold deadline, update time, and optimistic version.
- `booking_users`: server-issued `User_#####` IDs, last action time, and optimistic version. No account setup is required before an ID is issued.

## Hold and confirmation flow

1. A client calls `POST /api/users` to receive an anonymous ID, then lists events and available seats.
2. For `POST /api/events/{eventId}/seats/{seatId}/hold`, the client sends that ID in `X-User-Id`. In one transaction, the service validates the user and open event, expires overdue holds for the event, and checks that the requested seat is available.
3. If the seat can be held, the service releases that user’s previous unconfirmed hold (across events), sets the requested seat to `HELD` for five minutes, and updates the versioned user row. A user with an already confirmed seat is rejected.
4. `POST /api/events/{eventId}/seats/{seatId}/confirm` succeeds only when the seat is still `HELD` by that user and its deadline is in the future. The service changes it to `CONFIRMED` and clears the deadline. Other users cannot select or confirm it.

Seat holds and user rows use JPA `@Version`. Concurrent writes that lose an optimistic-lock race retry from fresh state up to four times; a seat claimed by someone else ultimately returns `409 Conflict`. The versioned user row also makes simultaneous seat selections by one user resolve to one current hold.

## Least-certain decision: hold expiry

The current design combines request-time expiry with a scheduled sweep every ten seconds. The deadline is authoritative: listing seats or trying to hold one releases overdue rows immediately, and confirmation checks the deadline even if the sweep has not run. The sweep reclaims expired rows when no clients are active. If an expired confirmation is rejected, its transaction rolls back, so the sweep or a later successful request persists the release.

I was least certain about keeping both expiry paths. The request path keeps seat availability accurate between sweeps, while the sweep avoids stale `HELD` rows accumulating during idle periods. For a multi-instance production service, I would consider replacing the in-process sweep with a database-backed expiry worker or delayed-message mechanism; that avoids relying on one process’s scheduler and gives more control over cleanup lag. For this in-memory, single-process demo, the two paths keep the deadline strict without introducing a separate queue.
