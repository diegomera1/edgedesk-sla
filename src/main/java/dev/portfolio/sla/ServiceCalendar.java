package dev.portfolio.sla;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Versioned demo policies. Closed dates represent internal days off, not legal holidays. */
public enum ServiceCalendar {
  KITE(
      "kite",
      "Kite Studio",
      "America/New_York",
      List.of(new Shift("09:00", "12:30"), new Shift("13:30", "17:00")),
      Set.of(LocalDate.of(2026, 3, 16), LocalDate.of(2026, 11, 2))),
  TIDE(
      "tide",
      "Tide Works",
      "Europe/Madrid",
      List.of(new Shift("08:30", "14:00"), new Shift("15:30", "18:00")),
      Set.of(LocalDate.of(2026, 3, 30), LocalDate.of(2026, 10, 26)));

  static final String REVISION = "first-reply.v1";
  private static final Map<String, Integer> MINUTES =
      Map.of("urgent", 30, "high", 120, "normal", 240, "low", 480);
  private final String tenant;
  private final String label;
  private final ZoneId zone;
  private final List<Shift> shifts;
  private final Set<LocalDate> closures;

  ServiceCalendar(
      String tenant, String label, String zone, List<Shift> shifts, Set<LocalDate> closures) {
    this.tenant = tenant;
    this.label = label;
    this.zone = ZoneId.of(zone);
    this.shifts = List.copyOf(shifts);
    this.closures = Set.copyOf(closures);
  }

  public String tenant() {
    return tenant;
  }

  public String label() {
    return label;
  }

  public ZoneId zone() {
    return zone;
  }

  public List<Shift> shifts() {
    return shifts;
  }

  public Set<LocalDate> closures() {
    return closures;
  }

  static ServiceCalendar forTenant(String tenant) {
    for (var cal : values()) if (cal.tenant.equals(tenant)) return cal;
    throw new IllegalArgumentException("unknown_queue");
  }

  int budget(String priority) {
    if (priority == null || !MINUTES.containsKey(priority))
      throw new IllegalArgumentException("priority");
    return MINUTES.get(priority) * 60;
  }

  public record Shift(LocalTime start, LocalTime end) {
    Shift(String start, String end) {
      this(LocalTime.parse(start), LocalTime.parse(end));
    }

    public Shift {
      if (!start.isBefore(end)) throw new IllegalArgumentException("shift");
    }
  }

  public record Segment(Instant start, Instant end, long seconds) {}

  public record Skipped(LocalDate day, String reason) {}

  public record Deadline(Instant due, List<Segment> segments, List<Skipped> skipped) {}

  private String reason(LocalDate day) {
    if (closures.contains(day)) return "team_closure";
    return switch (day.getDayOfWeek()) {
      case SATURDAY, SUNDAY -> "weekend";
      default -> null;
    };
  }

  // Resolve each local endpoint separately. A weekend can cross a UTC offset change.
  private List<Segment> service(LocalDate day, Instant lower, Instant upper) {
    if (reason(day) != null) return List.of();
    var result = new ArrayList<Segment>(2);
    for (var shift : shifts) {
      if (this == TIDE
          && day.getDayOfWeek() == DayOfWeek.FRIDAY
          && shift.start.isAfter(LocalTime.NOON)) continue;
      Instant start = day.atTime(shift.start).atZone(zone).toInstant();
      Instant end = day.atTime(shift.end).atZone(zone).toInstant();
      if (start.isBefore(lower)) start = lower;
      if (end.isAfter(upper)) end = upper;
      if (start.isBefore(end))
        result.add(new Segment(start, end, Duration.between(start, end).getSeconds()));
    }
    return result;
  }

  Deadline deadline(Instant opened, int budgetSeconds) {
    if (budgetSeconds <= 0 || budgetSeconds > 8 * 3600)
      throw new IllegalArgumentException("budget");
    long left = budgetSeconds;
    var parts = new ArrayList<Segment>();
    var skipped = new ArrayList<Skipped>();
    LocalDate first = opened.atZone(zone).toLocalDate();
    for (int offset = 0; offset < 21; offset++) {
      var day = first.plusDays(offset);
      var slots = service(day, opened, Instant.MAX);
      if (slots.isEmpty()) {
        String why = reason(day);
        skipped.add(new Skipped(day, why == null ? "after_hours" : why));
      }
      for (var slot : slots) {
        long taken = Math.min(left, slot.seconds);
        Instant to = slot.start.plusSeconds(taken);
        parts.add(new Segment(slot.start, to, taken));
        left -= taken;
        if (left == 0) return new Deadline(to, List.copyOf(parts), List.copyOf(skipped));
      }
    }
    throw new IllegalStateException("service_calendar_exhausted");
  }

  long elapsed(Instant start, Instant end) {
    if (end.isBefore(start) || Duration.between(start, end).compareTo(Duration.ofDays(366)) > 0)
      throw new IllegalArgumentException("interval");
    long seconds = 0;
    LocalDate last = end.atZone(zone).toLocalDate();
    for (var day = start.atZone(zone).toLocalDate(); !day.isAfter(last); day = day.plusDays(1)) {
      for (var slot : service(day, start, end)) seconds += slot.seconds;
    }
    return seconds;
  }
}
