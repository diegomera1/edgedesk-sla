package dev.portfolio.sla;

import static dev.portfolio.sla.ServiceCalendar.KITE;
import static dev.portfolio.sla.ServiceCalendar.TIDE;
import static java.time.Instant.parse;
import static org.junit.jupiter.api.Assertions.*;

import java.time.*;
import java.util.Random;
import org.junit.jupiter.api.Test;

class CalendarTest {
  @Test
  void fridayCrossesNewYorkSpringClockChange() {
    var deadline = KITE.deadline(parse("2026-03-06T21:45:00Z"), 1800);
    assertEquals(parse("2026-03-09T13:15:00Z"), deadline.due());
    assertEquals(2, deadline.segments().size());
    assertEquals(2, deadline.skipped().size());
    assertEquals("weekend", deadline.skipped().getFirst().reason());
  }

  @Test
  void returnToStandardTimeFollowedByTeamClosureInMadrid() {
    var due = TIDE.deadline(parse("2026-10-23T11:55:00Z"), 1800);
    assertEquals(parse("2026-10-27T07:55:00Z"), due.due());
    assertEquals("team_closure", due.skipped().getLast().reason());
    assertEquals(300, due.segments().getFirst().seconds());
  }

  @Test
  void lunchAndSecondsPreserved() {
    var opened = parse("2026-04-13T16:25:43Z");
    var due = KITE.deadline(opened, 1800);
    assertEquals(parse("2026-04-13T17:55:43Z"), due.due());
    assertEquals(257, due.segments().getFirst().seconds());
    assertEquals(1800, KITE.elapsed(opened, due.due()));
    assertEquals(0, KITE.elapsed(parse("2026-04-13T16:30:00Z"), parse("2026-04-13T17:30:00Z")));
  }

  @Test
  void fridayAfternoonHasNoSecondShiftInMadrid() {
    var due = TIDE.deadline(parse("2026-03-27T14:30:00Z"), 1800);
    assertEquals(parse("2026-03-31T07:00:00Z"), due.due());
    assertEquals(4, due.skipped().size());
    assertEquals("after_hours", due.skipped().getFirst().reason());
  }

  @Test
  void exactlyAtClosingIsAvailableToExistingWorkButNotNewWork() {
    var close = parse("2026-01-05T22:00:00Z");
    assertEquals(close, KITE.deadline(close.minusSeconds(1800), 1800).due());
    assertEquals(parse("2026-01-06T14:30:00Z"), KITE.deadline(close, 1800).due());
  }

  @Test
  void rejectsReversedUnboundedAndEmptyIntervals() {
    var t = parse("2026-01-05T22:00:00Z");
    assertThrows(IllegalArgumentException.class, () -> KITE.elapsed(t, t.minusSeconds(1)));
    assertThrows(
        IllegalArgumentException.class, () -> KITE.elapsed(t, t.plus(Duration.ofDays(367))));
    assertThrows(IllegalArgumentException.class, () -> KITE.deadline(t, 0));
    assertThrows(IllegalArgumentException.class, () -> KITE.deadline(t, 28801));
    assertThrows(IllegalArgumentException.class, () -> new ServiceCalendar.Shift("13:00", "13:00"));
  }

  // Independent minute-wise oracle. It never calls the production span, duration or schedule
  // methods.
  private static Instant reference(Instant cursor, int budget, ServiceCalendar calendar) {
    for (int i = 0; i < 21 * 1440; i++) {
      var local = cursor.atZone(calendar.zone());
      int m = local.getHour() * 60 + local.getMinute();
      int weekday = local.getDayOfWeek().getValue();
      boolean open =
          calendar == KITE
              ? (m >= 540 && m < 750) || (m >= 810 && m < 1020)
              : (m >= 510 && m < 840) || (weekday <= 4 && m >= 930 && m < 1080);
      if (weekday < 6 && open && !calendar.closures().contains(local.toLocalDate())) budget--;
      cursor = cursor.plusSeconds(60);
      if (budget == 0) return cursor;
    }
    throw new AssertionError("unreachable");
  }

  @Test
  void compareAcrossTwoCalendarsWithMinuteByMinuteOracle() {
    Random generator = new Random(51204);
    int[] minutes = {30, 120, 240, 480};
    for (var calendar : ServiceCalendar.values()) {
      for (int i = 0; i < 200; i++) {
        Instant opened =
            parse("2025-01-01T00:00:00Z").plusSeconds(generator.nextInt(4 * 365 * 1440) * 60L);
        int budget = minutes[i % 4];
        var d = calendar.deadline(opened, budget * 60);
        assertEquals(reference(opened, budget, calendar), d.due());
        assertEquals(budget * 60, calendar.elapsed(opened, d.due()));
        assertEquals(
            budget * 60, d.segments().stream().mapToLong(ServiceCalendar.Segment::seconds).sum());
        Instant prior = opened;
        for (var p : d.segments()) {
          assertFalse(p.start().isBefore(prior));
          assertTrue(p.end().isAfter(p.start()));
          prior = p.end();
        }
      }
    }
  }
}
