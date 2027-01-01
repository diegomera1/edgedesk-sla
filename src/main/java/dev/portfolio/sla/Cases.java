package dev.portfolio.sla;

import static dev.portfolio.sla.FirstResponse.*;

import java.time.Instant;
import java.util.List;

final class Cases {
  private Cases() {}

  record Example(String subject, String notes, Ticket ticket) {}

  record Scenario(Instant clock, List<Example> examples) {
    Snapshot batch() {
      return new Snapshot(clock.toString(), examples.stream().map(Example::ticket).toList());
    }
  }

  private static Example sample(
      String reference,
      String title,
      String notes,
      String priority,
      String state,
      String openedAt,
      Activity... events) {
    return new Example(
        title, notes, new Ticket(reference, priority, state, openedAt, List.of(events)));
  }

  static Scenario data(ServiceCalendar team, int minutes) {
    if (minutes != 0 && minutes != 15 && minutes != 120)
      throw new IllegalArgumentException("clock");
    if (team == ServiceCalendar.KITE)
      return new Scenario(
          Instant.parse("2026-03-09T13:05:00Z").plusSeconds(minutes * 60L),
          List.of(
              sample(
                  "kite:1048",
                  "Missing export column",
                  "An internal note does not count as a reply. The US clock moved forward on Sunday.",
                  "urgent",
                  "working",
                  "2026-03-06T21:45:00Z",
                  new Activity("2026-03-06T21:51:00Z", "agent", true)),
              sample(
                  "kite:1047",
                  "Invite a teammate",
                  "The target passed on Friday. The customer’s follow-up did not stop the clock.",
                  "high",
                  "open",
                  "2026-03-06T19:48:00Z",
                  new Activity("2026-03-06T21:00:00Z", "customer", false)),
              sample(
                  "kite:1046",
                  "Checkout stalled",
                  "The clock advances only during staffed hours. The remaining time carries into Monday.",
                  "normal",
                  "working",
                  "2026-03-06T21:00:00Z"),
              sample(
                  "kite:1045",
                  "Billing address",
                  "The first public staff reply stopped the clock. A later reply does not replace it.",
                  "high",
                  "resolved",
                  "2026-03-06T15:00:00Z",
                  new Activity("2026-03-06T16:01:00Z", "admin", false),
                  new Activity("2026-03-06T15:27:00Z", "agent", false)),
              sample(
                  "kite:1044",
                  "Notification settings",
                  "This customer received a public reply after the deadline. The result stays late after closure.",
                  "urgent",
                  "closed",
                  "2026-03-06T15:30:00Z",
                  new Activity("2026-03-06T16:22:00Z", "agent", false)),
              sample(
                  "kite:1043",
                  "Reset a dashboard",
                  "The case was marked resolved, but its history contains no public staff reply. Review the record.",
                  "low",
                  "resolved",
                  "2026-03-06T17:15:00Z",
                  new Activity("2026-03-06T18:52:00Z", "admin", true))));
    return new Scenario(
        Instant.parse("2026-03-31T06:40:00Z").plusSeconds(minutes * 60L),
        List.of(
            sample(
                "tide:1048",
                "Warehouse schedule",
                "Madrid changed to summer time on Sunday. A team closure on Monday postponed the second window.",
                "urgent",
                "working",
                "2026-03-27T12:50:00Z"),
            sample(
                "tide:1047",
                "Receiving window",
                "Friday service ends at 14:00. A ticket opened after that starts on the next staffed day.",
                "normal",
                "open",
                "2026-03-27T14:30:00Z"),
            sample(
                "tide:1046",
                "Change dock access",
                "The first reply arrived exactly at the deadline. The boundary is inclusive.",
                "high",
                "closed",
                "2026-03-27T10:00:00Z",
                new Activity("2026-03-27T12:00:00Z", "admin", false)),
            sample(
                "tide:1045",
                "Resend dispatch list",
                "The Thursday lunch break pauses the clock for 90 minutes. No public reply has arrived.",
                "high",
                "working",
                "2026-03-26T12:30:00Z"),
            sample(
                "tide:1044",
                "Correct cargo label",
                "This is a manual review. A closure flag is insufficient evidence of a public reply.",
                "low",
                "closed",
                "2026-03-26T10:30:00Z")));
  }
}
