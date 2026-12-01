package com.example.booking;

import com.example.booking.service.*;
import com.example.booking.domain.*;
import com.example.booking.dto.*;
import com.example.booking.dao.SeatHoldRepository;

import com.example.booking.dto.ApiModels.EventResponse;
import com.example.booking.dto.ApiModels.HoldResponse;
import com.example.booking.dto.ApiModels.SeatResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.OffsetDateTime;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.ArrayList;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"booking.hold-duration=PT5M", "booking.cleanup-interval=PT1H"})
class BookingInvariantsIntegrationTest {
    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort
    private int port;

    @Autowired
    private BookingService booking;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private SeatHoldRepository holds;

    @BeforeEach
    void resetSeatState() {
        jdbc.update("UPDATE seat_holds SET status='AVAILABLE',user_id=NULL,held_until=NULL,updated_at=?",
                OffsetDateTime.now());
    }

    @Test
    void userIdsAreGeneratedInTheRequiredFormatAndUnique() {
        String first = booking.createUser().userId();
        String second = booking.createUser().userId();

        assertThat(first).matches("User_\\d{5}");
        assertThat(second).matches("User_\\d{5}").isNotEqualTo(first);
    }

    @Test
    void eventStartsWithFiveHundredSelectableSeats() {
        EventResponse event = event();

        assertThat(event.seatCount()).isEqualTo(500);
        assertThat(booking.availableSeats(event.eventId())).hasSize(500);
    }

    @Test
    void anotherUserCannotHoldOrConfirmASeatAlreadyHeld() {
        EventResponse event = event();
        SeatResponse seat = availableSeat(event.eventId());
        String holder = newUser();
        String other = newUser();

        HoldResponse held = booking.hold(event.eventId(), seat.seatId(), holder);

        assertThat(held.status()).isEqualTo("HELD");
        assertThat(held.userId()).isEqualTo(holder);
        assertConflict(() -> booking.hold(event.eventId(), seat.seatId(), other));
        assertConflict(() -> booking.confirm(event.eventId(), seat.seatId(), other));
        assertThat(availableSeatIds(event.eventId())).doesNotContain(seat.seatId());
    }

    @Test
    void userCanHoldOnlyOneSeatAndSelectingAnotherReleasesTheFirst() {
        EventResponse event = event();
        List<SeatResponse> seats = booking.availableSeats(event.eventId()).stream().limit(2).toList();
        String user = newUser();
        long first = seats.get(0).seatId();
        long second = seats.get(1).seatId();

        booking.hold(event.eventId(), first, user);
        booking.hold(event.eventId(), second, user);
        assertThat(availableSeatIds(event.eventId())).contains(first).doesNotContain(second);
        assertConflict(() -> booking.confirm(event.eventId(), first, user));

        HoldResponse confirmed = booking.confirm(event.eventId(), second, user);
        assertThat(confirmed.status()).isEqualTo("CONFIRMED");
        assertThat(availableSeatIds(event.eventId())).contains(first).doesNotContain(second);
    }

    @Test
    void userCanHoldOnlyOneSeatAcrossDifferentEvents() {
        EventResponse firstEvent = event();
        long secondEventId = createEventWithOneSeat();
        long firstSeatId = availableSeat(firstEvent.eventId()).seatId();
        long secondSeatId = availableSeat(secondEventId).seatId();
        String user = newUser();

        booking.hold(firstEvent.eventId(), firstSeatId, user);
        booking.hold(secondEventId, secondSeatId, user);
        assertThat(availableSeatIds(firstEvent.eventId())).contains(firstSeatId);
        assertThat(availableSeatIds(secondEventId)).doesNotContain(secondSeatId);

        booking.confirm(secondEventId, secondSeatId, user);
        assertConflict(() -> booking.hold(firstEvent.eventId(), firstSeatId, user));
    }

    @Test
    void confirmedUserCannotSelectAnotherSeat() {
        EventResponse event = event();
        List<SeatResponse> seats = booking.availableSeats(event.eventId()).stream().limit(2).toList();
        String user = newUser();

        booking.hold(event.eventId(), seats.get(0).seatId(), user);
        booking.confirm(event.eventId(), seats.get(0).seatId(), user);
        assertConflict(() -> booking.hold(event.eventId(), seats.get(1).seatId(), user));
        assertThat(availableSeatIds(event.eventId())).contains(seats.get(1).seatId());
    }

    @Test
    void failedSelectionDoesNotReleaseUsersExistingHold() {
        EventResponse event = event();
        List<SeatResponse> seats = booking.availableSeats(event.eventId()).stream().limit(2).toList();
        String holder = newUser();
        String other = newUser();
        long heldSeat = seats.get(0).seatId();
        long unavailableSeat = seats.get(1).seatId();

        booking.hold(event.eventId(), heldSeat, holder);
        booking.hold(event.eventId(), unavailableSeat, other);
        assertConflict(() -> booking.hold(event.eventId(), unavailableSeat, holder));
        assertThat(availableSeatIds(event.eventId())).doesNotContain(heldSeat).doesNotContain(unavailableSeat);
        assertThat(booking.confirm(event.eventId(), heldSeat, holder).status()).isEqualTo("CONFIRMED");
    }

    @Test
    void expiredHoldCannotBeConfirmedAndSeatBecomesAvailableOnRead() {
        EventResponse event = event();
        SeatResponse seat = availableSeat(event.eventId());
        String user = newUser();

        booking.hold(event.eventId(), seat.seatId(), user);
        jdbc.update("UPDATE seat_holds SET held_until=? WHERE event_id=? AND seat_id=?",
                OffsetDateTime.now().minusSeconds(1), event.eventId(), seat.seatId());

        assertConflict(() -> booking.confirm(event.eventId(), seat.seatId(), user));
        assertThat(availableSeatIds(event.eventId())).contains(seat.seatId());
    }

    @Test
    void simultaneousAttemptsForOneSeatHaveExactlyOneWinner() throws ExecutionException, InterruptedException {
        EventResponse event = event();
        SeatResponse seat = availableSeat(event.eventId());
        String firstUser = newUser();
        String secondUser = newUser();
        CompletableFuture<Boolean> first = CompletableFuture.supplyAsync(
                () -> tryHold(event.eventId(), seat.seatId(), firstUser));
        CompletableFuture<Boolean> second = CompletableFuture.supplyAsync(
                () -> tryHold(event.eventId(), seat.seatId(), secondUser));

        assertThat(List.of(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        assertThat(availableSeatIds(event.eventId())).doesNotContain(seat.seatId());
    }

    @Test
    void simultaneousSelectionsByOneUserStillLeaveOnlyOneActiveHold() throws ExecutionException, InterruptedException {
        EventResponse event = event();
        List<SeatResponse> seats = booking.availableSeats(event.eventId()).stream().limit(2).toList();
        String user = newUser();
        CompletableFuture<Boolean> first = CompletableFuture.supplyAsync(
                () -> tryHold(event.eventId(), seats.get(0).seatId(), user));
        CompletableFuture<Boolean> second = CompletableFuture.supplyAsync(
                () -> tryHold(event.eventId(), seats.get(1).seatId(), user));

        assertThat(first.get()).isTrue();
        assertThat(second.get()).isTrue();
        List<Long> available = availableSeatIds(event.eventId());
        assertThat(seats.stream().map(SeatResponse::seatId).filter(available::contains)).hasSize(1);
    }

    @Test
    void crowdArrivingAtOnceCannotGetDuplicateSeatsOrMultipleConfirmedSeats()
            throws Exception {
        final int crowdSize = 64;
        EventResponse event = event();
        List<SeatResponse> available = booking.availableSeats(event.eventId()).stream()
                .limit(crowdSize + 1L).toList();
        long sharedSeatId = available.get(crowdSize).seatId();
        List<CrowdMember> crowd = new ArrayList<>(crowdSize);
        for (int i = 0; i < crowdSize; i++) {
            crowd.add(new CrowdMember(newHttpUser(), available.get(i).seatId()));
        }

        List<Callable<Boolean>> holdRequests = new ArrayList<>(crowdSize * 2);
        for (CrowdMember member : crowd) {
            holdRequests.add(() -> httpHold(event.eventId(), member.personalSeatId(), member.userId()));
            holdRequests.add(() -> httpHold(event.eventId(), sharedSeatId, member.userId()));
        }
        runTogether(holdRequests);

        List<SeatHold> held = holds.findAllByStatus(BookingStatus.HELD).stream()
                .filter(hold -> hold.getId().getEventId() == event.eventId())
                .toList();
        assertThat(held).hasSize(crowdSize);
        assertThat(held.stream().map(SeatHold::getUserId).distinct()).hasSize(crowdSize);
        assertThat(held.stream().map(hold -> hold.getId().getSeatId()).distinct()).hasSize(crowdSize);

        List<Callable<Integer>> confirmations = held.stream()
                .<Callable<Integer>>map(hold -> () -> httpConfirm(event.eventId(),
                        hold.getId().getSeatId(), hold.getUserId()))
                .toList();
        List<Integer> sold = runTogether(confirmations);
        assertThat(sold).hasSize(crowdSize).containsOnly(200);

        List<SeatHold> confirmed = holds.findAllByStatus(BookingStatus.CONFIRMED).stream()
                .filter(hold -> hold.getId().getEventId() == event.eventId())
                .toList();
        assertThat(confirmed).hasSize(crowdSize);
        assertThat(confirmed.stream().map(SeatHold::getUserId).distinct()).hasSize(crowdSize);
        assertThat(confirmed.stream().map(hold -> hold.getId().getSeatId()).distinct()).hasSize(crowdSize);
    }

    @Test
    void unknownEventAndSeatAreRejected() {
        String user = newUser();
        assertThatThrownBy(() -> booking.availableSeats(999999L))
                .isInstanceOfSatisfying(BookingException.class, ex -> assertThat(ex.status()).isEqualTo(HttpStatus.NOT_FOUND));
        assertThatThrownBy(() -> booking.hold(event().eventId(), 999999L, user))
                .isInstanceOfSatisfying(BookingException.class, ex -> assertThat(ex.status()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void unissuedOrMalformedUserIdsAreRejected() {
        EventResponse event = event();
        SeatResponse seat = availableSeat(event.eventId());

        assertThatThrownBy(() -> booking.hold(event.eventId(), seat.seatId(), "User_12345"))
                .isInstanceOfSatisfying(BookingException.class, ex -> assertThat(ex.status()).isEqualTo(HttpStatus.BAD_REQUEST));
        assertThatThrownBy(() -> booking.hold(event.eventId(), seat.seatId(), "bad-id"))
                .isInstanceOfSatisfying(BookingException.class, ex -> assertThat(ex.status()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    private EventResponse event() {
        return booking.events().getFirst();
    }

    private String newUser() {
        return booking.createUser().userId();
    }

    private long createEventWithOneSeat() {
        OffsetDateTime now = OffsetDateTime.now();
        jdbc.update("INSERT INTO events(name,opens_at,status) VALUES(?,?,?)", "Second test event", now, "OPEN");
        Long eventId = jdbc.queryForObject("SELECT MAX(id) FROM events", Long.class);
        jdbc.update("INSERT INTO seat_master(seat_number,section_name) VALUES(?,?)",
                "T-" + java.util.UUID.randomUUID().toString().substring(0, 8), "Test");
        Long seatId = jdbc.queryForObject("SELECT MAX(id) FROM seat_master", Long.class);
        jdbc.update("INSERT INTO event_seats(event_id,seat_id,price) VALUES(?,?,?)", eventId, seatId, 0);
        jdbc.update("INSERT INTO seat_holds(event_id,seat_id,status,updated_at,version) VALUES(?,?,?,?,0)",
                eventId, seatId, "AVAILABLE", now);
        return eventId;
    }

    private SeatResponse availableSeat(long eventId) {
        return booking.availableSeats(eventId).getFirst();
    }

    private List<Long> availableSeatIds(long eventId) {
        return booking.availableSeats(eventId).stream().map(SeatResponse::seatId).toList();
    }

    private boolean tryHold(long eventId, long seatId, String userId) {
        try {
            booking.hold(eventId, seatId, userId);
            return true;
        } catch (BookingException ex) {
            if (ex.status() == HttpStatus.CONFLICT) return false;
            throw ex;
        }
    }

    private String newHttpUser() throws Exception {
        HttpResponse<String> response = http.send(HttpRequest.newBuilder(uri("/api/users"))
                .POST(HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(200);
        java.util.regex.Matcher userId = java.util.regex.Pattern
                .compile("\"userId\"\\s*:\\s*\"(User_\\d{5})\"")
                .matcher(response.body());
        assertThat(userId.find()).isTrue();
        return userId.group(1);
    }

    private boolean httpHold(long eventId, long seatId, String userId) throws Exception {
        int status = httpBookingRequest(eventId, seatId, userId, "hold");
        if (status == 200) return true;
        if (status == 409) return false;
        throw new AssertionError("Unexpected hold response status " + status);
    }

    private int httpConfirm(long eventId, long seatId, String userId) throws Exception {
        return httpBookingRequest(eventId, seatId, userId, "confirm");
    }

    private int httpBookingRequest(long eventId, long seatId, String userId, String action) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(uri("/api/events/" + eventId + "/seats/" + seatId + "/" + action))
                .header("X-User-Id", userId)
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString()).statusCode();
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    private <T> List<T> runTogether(List<? extends Callable<T>> requests) throws Exception {
        int workerCount = Math.min(32, requests.size());
        ExecutorService executor = Executors.newFixedThreadPool(workerCount);
        CountDownLatch ready = new CountDownLatch(workerCount);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<T>> futures = new ArrayList<>(requests.size());
            for (Callable<T> request : requests) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    if (!start.await(15, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Timed out waiting to start concurrent booking requests");
                    }
                    return request.call();
                }));
            }
            assertThat(ready.await(15, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            List<T> results = new ArrayList<>(futures.size());
            for (Future<T> future : futures) results.add(future.get(30, TimeUnit.SECONDS));
            return results;
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    private record CrowdMember(String userId, long personalSeatId) {}

    private void assertConflict(ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOfSatisfying(BookingException.class,
                ex -> assertThat(ex.status()).isEqualTo(HttpStatus.CONFLICT));
    }
}
