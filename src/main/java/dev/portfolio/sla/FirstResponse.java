package dev.portfolio.sla;

import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

/** Pure projection. No emails, persistence, ticket edits or reliance on the server clock. */
@Service
public final class FirstResponse {
  static final int MAX_TICKETS = 200;
  private static final int MAX_ACTIVITIES = 100;
  private static final int ALERT_SECONDS = 15 * 60;
  private static final Set<String> STATES = Set.of("open", "working", "resolved", "closed");
  private static final Set<String> ROLES = Set.of("agent", "admin", "customer");
  private static final Pattern UTC =
      Pattern.compile("20[2-3]\\d-\\d{2}-\\d{2}T\\d{2}:\\d{2}:[0-5]\\dZ");

  // Time inputs have a single documented wire format, including integer seconds.
  public record Activity(String at, String role, Boolean internal) {}

  public record Ticket(
      String reference,
      String priority,
      String state,
      String openedAt,
      List<Activity> activities) {}

  public record Snapshot(String asOf, List<Ticket> tickets) {}

  public enum Outcome {
    OVERDUE,
    DUE_SOON,
    WAITING,
    LATE,
    MET,
    REVIEW
  }

  public record Decision(
      String reference,
      String priority,
      String state,
      Instant openedAt,
      Instant firstReplyAt,
      Instant dueAt,
      int targetSeconds,
      long usedSeconds,
      long remainingSeconds,
      Outcome outcome,
      List<ServiceCalendar.Segment> allocation,
      List<ServiceCalendar.Skipped> excluded) {}

  public record Summary(
      int total, int overdue, int dueSoon, int waiting, int late, int met, int review) {}

  public record Report(
      String organization,
      String zone,
      String policy,
      Instant asOf,
      Summary summary,
      List<Decision> decisions) {}

  private static void ensure(boolean condition) {
    if (!condition) throw new IllegalArgumentException("invalid_snapshot");
  }

  private static Instant parse(String text) {
    ensure(text != null && UTC.matcher(text).matches());
    try {
      Instant instant = Instant.parse(text);
      ensure(instant.toString().equals(text));
      return instant;
    } catch (DateTimeParseException e) {
      throw new IllegalArgumentException("timestamp");
    }
  }

  public Report evaluate(ServiceCalendar calendar, Snapshot input) {
    ensure(input != null && input.tickets != null && input.tickets.size() <= MAX_TICKETS);
    Instant asOf = parse(input.asOf);
    var seen = new HashSet<String>();
    var decisions = new ArrayList<Decision>();
    var refPattern = Pattern.compile(calendar.tenant() + ":[1-9][0-9]{0,8}");
    for (Ticket ticket : input.tickets) {
      ensure(
          ticket != null
              && ticket.reference != null
              && refPattern.matcher(ticket.reference).matches());
      ensure(seen.add(ticket.reference));
      decisions.add(consider(calendar, asOf, ticket));
    }
    int[] totals = new int[Outcome.values().length];
    for (var d : decisions) totals[d.outcome.ordinal()]++;
    var summary =
        new Summary(
            decisions.size(),
            totals[Outcome.OVERDUE.ordinal()],
            totals[Outcome.DUE_SOON.ordinal()],
            totals[Outcome.WAITING.ordinal()],
            totals[Outcome.LATE.ordinal()],
            totals[Outcome.MET.ordinal()],
            totals[Outcome.REVIEW.ordinal()]);
    return new Report(
        calendar.tenant(),
        calendar.zone().getId(),
        ServiceCalendar.REVISION,
        asOf,
        summary,
        List.copyOf(decisions));
  }

  private Decision consider(ServiceCalendar calendar, Instant asOf, Ticket ticket) {
    ensure(ticket.state != null && STATES.contains(ticket.state));
    ensure(ticket.activities != null && ticket.activities.size() <= MAX_ACTIVITIES);
    Instant opened = parse(ticket.openedAt);
    ensure(
        !opened.isAfter(asOf)
            && Duration.between(opened, asOf).compareTo(Duration.ofDays(366)) <= 0);
    int target = calendar.budget(ticket.priority);
    var deadline = calendar.deadline(opened, target);
    Instant reply = null;
    for (var event : ticket.activities) {
      ensure(
          event != null
              && event.role != null
              && ROLES.contains(event.role)
              && event.internal != null);
      Instant at = parse(event.at);
      ensure(!at.isBefore(opened) && !at.isAfter(asOf));
      if (event.internal || event.role.equals("customer")) continue;
      if (reply == null || at.isBefore(reply)) reply = at;
    }
    long elapsed = calendar.elapsed(opened, reply == null ? asOf : reply);
    long remaining = Math.max(0L, target - elapsed);
    Outcome outcome;
    // The commitment ends at the exact due instant. Work after closing does not reset it.
    if (reply != null) outcome = reply.isAfter(deadline.due()) ? Outcome.LATE : Outcome.MET;
    else if (ticket.state.equals("closed") || ticket.state.equals("resolved"))
      outcome = Outcome.REVIEW;
    else if (asOf.isAfter(deadline.due())) outcome = Outcome.OVERDUE;
    else if (remaining <= ALERT_SECONDS) outcome = Outcome.DUE_SOON;
    else outcome = Outcome.WAITING;
    return new Decision(
        ticket.reference,
        ticket.priority,
        ticket.state,
        opened,
        reply,
        deadline.due(),
        target,
        elapsed,
        remaining,
        outcome,
        deadline.segments(),
        deadline.skipped());
  }
}
