package dev.portfolio.sla;

import static dev.portfolio.sla.FirstResponse.*;
import static dev.portfolio.sla.ServiceCalendar.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class FirstResponseTest {
  private final FirstResponse engine = new FirstResponse();
  private static final String OPEN = "2026-04-13T13:00:00Z";
  private static final String DUE = "2026-04-13T13:30:00Z";
  private static final String LATER = "2026-04-13T13:30:01Z";

  private static Ticket one(String state, Activity... events) {
    return new Ticket("kite:1048", "urgent", state, OPEN, Arrays.asList(events));
  }

  private static Snapshot at(String now, Ticket... tickets) {
    return new Snapshot(now, Arrays.asList(tickets));
  }

  private Decision result(String now, Ticket ticket) {
    return engine.evaluate(KITE, at(now, ticket)).decisions().getFirst();
  }

  @Test
  void aPublicReplyAtTheDeadlineMeetsIt() {
    var decision = result(LATER, one("working", new Activity(DUE, "agent", false)));
    assertEquals(Outcome.MET, decision.outcome());
    assertEquals(0, decision.remainingSeconds());
    assertEquals(1800, decision.usedSeconds());
  }

  @Test
  void noReplyOneSecondLateAndPublicReplyOneSecondLateDiffer() {
    assertEquals(Outcome.OVERDUE, result(LATER, one("open")).outcome());
    assertEquals(
        Outcome.LATE, result(LATER, one("closed", new Activity(LATER, "admin", false))).outcome());
    assertEquals(Outcome.DUE_SOON, result(DUE, one("open")).outcome());
    assertEquals(Outcome.WAITING, result(OPEN, one("working")).outcome());
  }

  @Test
  void internalNotesAndCustomerRepliesDoNotStopTheClock() {
    var d =
        result(
            LATER,
            one(
                "working",
                new Activity(OPEN, "admin", true),
                new Activity(OPEN, "customer", false)));
    assertEquals(Outcome.OVERDUE, d.outcome());
    assertNull(d.firstReplyAt());
  }

  @Test
  void outOfOrderAndDuplicateMessagesUseEarliestPublicStaffReply() {
    var onTime = new Activity(DUE, "agent", false);
    var d = result(LATER, one("resolved", new Activity(LATER, "admin", false), onTime, onTime));
    assertEquals(Outcome.MET, d.outcome());
    assertEquals(DUE, d.firstReplyAt().toString());
  }

  @Test
  void noEvidenceForClosedTicketsGetsSeparateReview() {
    var report = engine.evaluate(KITE, at(LATER, one("closed")));
    assertEquals(1, report.summary().review());
    assertEquals(0, report.summary().overdue());
    assertEquals(0, report.summary().met());
    assertEquals(Outcome.REVIEW, result(LATER, one("resolved")).outcome());
  }

  @Test
  void mixedOrDuplicateScopeFailsTheWholeBatch() {
    var ticket = one("open");
    assertThrows(IllegalArgumentException.class, () -> engine.evaluate(TIDE, at(OPEN, ticket)));
    assertThrows(
        IllegalArgumentException.class, () -> engine.evaluate(KITE, at(OPEN, ticket, ticket)));
    assertThrows(
        IllegalArgumentException.class, () -> engine.evaluate(KITE, at(OPEN, ticket, null)));
    assertEquals(0, engine.evaluate(TIDE, at(OPEN)).summary().total());
  }

  @Test
  void invalidRecordsFailClosed() {
    for (var t :
        List.of(
            one("deleted"),
            one("open", new Activity(LATER, "agent", false)),
            one("open", new Activity("2026-04-13T12:59:59Z", "agent", false)),
            one("open", new Activity(DUE, "operator", false)),
            one("open", new Activity(DUE, "admin", null)),
            new Ticket("kite:4", "emergency", "open", OPEN, List.of()),
            new Ticket("kite:04", "urgent", "open", OPEN, List.of()),
            new Ticket("kite:4", "urgent", "open", OPEN, null))) {
      assertThrows(IllegalArgumentException.class, () -> result(DUE, t));
    }
  }

  @Test
  void futureEventsAndUnexpectedTimestampFormatsAreRejected() {
    for (String s :
        List.of(
            "2026-04-13T13:30:00.100Z",
            "2026-04-13T13:30:60Z",
            "2026-04-13T24:00:00Z",
            "2026-04-13T13:30:00+00:00",
            "2026-04-13T12:59:59Z",
            "2026-02-30T13:30:00Z",
            "2028-01-01T13:30:00Z"))
      assertThrows(IllegalArgumentException.class, () -> result(s, one("open")));
  }

  @Test
  void repeatedSnapshotsAreDeterministic() {
    var s = at(LATER, one("open"));
    assertEquals(engine.evaluate(KITE, s), engine.evaluate(KITE, s));
  }
}
