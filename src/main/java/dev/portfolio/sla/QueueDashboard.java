package dev.portfolio.sla;

import static dev.portfolio.sla.FirstResponse.*;
import static dev.portfolio.sla.ServiceCalendar.*;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

/** A server-rendered simulation, never a view of posted batches. */
@Controller
public final class QueueDashboard {
  private static final ZoneId ECUADOR = ZoneId.of("America/Guayaquil");
  private static final DateTimeFormatter DAY =
      DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH);
  private static final DateTimeFormatter CLOCK =
      DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH);
  private static final Set<String> VIEWS = Set.of("all", "pending", "replied", "review");
  private final FirstResponse service;

  public QueueDashboard(FirstResponse service) {
    this.service = service;
  }

  public record Link(String text, String href, boolean active, String value) {}

  public record Line(String day, String range, String duration, boolean paused) {}

  public record Row(
      String number,
      String subject,
      String href,
      String status,
      String style,
      String priority,
      String time,
      String day,
      boolean active) {}

  public record Focus(
      String number,
      String title,
      String notes,
      String outcome,
      String style,
      String due,
      String day,
      String site,
      String quito,
      String allowance,
      String used,
      String left,
      int percent,
      String opened,
      String reply,
      List<Line> lines) {}

  private static String section(Outcome o) {
    return switch (o) {
      case DUE_SOON, WAITING, OVERDUE -> "pending";
      case MET, LATE -> "replied";
      case REVIEW -> "review";
    };
  }

  private static String describe(Outcome o) {
    return switch (o) {
      case DUE_SOON -> "Due soon";
      case WAITING -> "Waiting";
      case OVERDUE -> "Overdue";
      case LATE -> "Replied late";
      case MET -> "On time";
      case REVIEW -> "Review";
    };
  }

  private static String number(Decision d) {
    return d.reference().split(":")[1];
  }

  private static String style(Decision d) {
    return d.outcome().name().toLowerCase(Locale.ROOT);
  }

  private static String link(ServiceCalendar team, int minutes, String view, String number) {
    String base = "/?team=" + team.tenant() + "&minutes=" + minutes + "&view=" + view;
    return number.isEmpty() ? base : base + "&ticket=" + number;
  }

  private static String duration(long seconds) {
    long min = seconds / 60;
    if (min < 60) return min + "m";
    return min / 60 + "h" + (min % 60 == 0 ? "" : " " + min % 60 + "m");
  }

  private static String day(Instant time, ZoneId zone) {
    return DAY.format(time.atZone(zone));
  }

  private static String clock(Instant time, ZoneId zone) {
    return CLOCK.format(time.atZone(zone));
  }

  private static String moment(Instant time, ZoneId zone) {
    return day(time, zone) + " · " + clock(time, zone);
  }

  private static Cases.Example sample(Cases.Scenario example, Decision d) {
    return example.examples().stream()
        .filter(t -> t.ticket().reference().equals(d.reference()))
        .findFirst()
        .orElseThrow();
  }

  private static List<Line> lines(Decision d, ZoneId zone) {
    record Timed(Instant instant, Line line) {}
    var rows = new ArrayList<Timed>();
    for (var span : d.allocation()) {
      var from = span.start().atZone(zone);
      var to = span.end().atZone(zone);
      rows.add(
          new Timed(
              span.start(),
              new Line(
                  DAY.format(from),
                  CLOCK.format(from) + " – " + CLOCK.format(to),
                  duration(span.seconds()),
                  false)));
    }
    for (var off : d.excluded()) {
      String why =
          switch (off.reason()) {
            case "team_closure" -> "Team closure";
            case "after_hours" -> "After hours";
            default -> "Weekend";
          };
      rows.add(
          new Timed(
              off.day().atStartOfDay(zone).toInstant(),
              new Line(DAY.format(off.day()), why, "0m", true)));
    }
    return rows.stream().sorted(Comparator.comparing(Timed::instant)).map(Timed::line).toList();
  }

  private static Focus focus(Decision d, Cases.Scenario scenario, ServiceCalendar team) {
    var zone = team.zone();
    var item = sample(scenario, d);
    String zoneName =
        DateTimeFormatter.ofPattern("z", Locale.ENGLISH).format(d.dueAt().atZone(zone));
    return new Focus(
        number(d),
        item.subject(),
        item.notes(),
        describe(d.outcome()),
        style(d),
        clock(d.dueAt(), zone),
        day(d.dueAt(), zone),
        zoneName,
        moment(d.dueAt(), ECUADOR),
        duration(d.targetSeconds()),
        duration(d.usedSeconds()),
        duration(d.remainingSeconds()),
        (int) Math.min(100, 100 * d.usedSeconds() / d.targetSeconds()),
        moment(d.openedAt(), zone),
        d.firstReplyAt() == null ? "None recorded" : moment(d.firstReplyAt(), zone),
        lines(d, zone));
  }

  private static ServiceCalendar calendar(String team, int minutes) {
    if (!Set.of("kite", "tide").contains(team) || !Set.of(0, 15, 120).contains(minutes))
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    return ServiceCalendar.forTenant(team);
  }

  @GetMapping("/api/v1/examples/{team}")
  ResponseEntity<Report> example(
      @PathVariable String team, @RequestParam(defaultValue = "0") int minutes) {
    ServiceCalendar policy = calendar(team, minutes);
    return ResponseEntity.ok()
        .header("Content-Disposition", "attachment; filename=\"" + team + "-first-response.json\"")
        .body(service.evaluate(policy, Cases.data(policy, minutes).batch()));
  }

  @GetMapping("/")
  String dashboard(
      @RequestParam(defaultValue = "kite") String team,
      @RequestParam(defaultValue = "0") int minutes,
      @RequestParam(defaultValue = "all") String view,
      @RequestParam(defaultValue = "") String ticket,
      Model model) {
    var policy = calendar(team, minutes);
    if (!VIEWS.contains(view) || !ticket.matches("[0-9]{0,9}"))
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    var scenario = Cases.data(policy, minutes);
    var report = service.evaluate(policy, scenario.batch());
    var visible =
        report.decisions().stream()
            .filter(d -> view.equals("all") || section(d.outcome()).equals(view))
            .toList();
    var picked =
        visible.stream()
            .filter(d -> number(d).equals(ticket))
            .findFirst()
            .orElse(visible.getFirst());
    var rows = new ArrayList<Row>();
    for (var item : visible) {
      rows.add(
          new Row(
              number(item),
              sample(scenario, item).subject(),
              link(policy, minutes, view, number(item)) + "#decision",
              describe(item.outcome()),
              style(item),
              item.priority(),
              clock(item.dueAt(), policy.zone()),
              day(item.dueAt(), policy.zone()),
              item == picked));
    }
    Summary totals = report.summary();
    var filters =
        List.of(
            new Link(
                "All tickets",
                link(policy, minutes, "all", ""),
                view.equals("all"),
                "" + totals.total()),
            new Link(
                "Awaiting reply",
                link(policy, minutes, "pending", ""),
                view.equals("pending"),
                "" + (totals.overdue() + totals.dueSoon() + totals.waiting())),
            new Link(
                "Replied",
                link(policy, minutes, "replied", ""),
                view.equals("replied"),
                "" + (totals.met() + totals.late())),
            new Link(
                "For review",
                link(policy, minutes, "review", ""),
                view.equals("review"),
                "" + totals.review()));
    var shifts = new ArrayList<Link>();
    for (int jump : List.of(0, 15, 120))
      shifts.add(
          new Link(
              jump == 0 ? "Start" : jump == 15 ? "+15 min" : "+2 hrs",
              link(policy, jump, view, number(picked)),
              minutes == jump,
              ""));
    model.addAttribute(
        "queues",
        List.of(
            new Link(KITE.label(), link(KITE, 0, "all", ""), policy == KITE, ""),
            new Link(TIDE.label(), link(TIDE, 0, "all", ""), policy == TIDE, "")));
    model.addAttribute("time", clock(scenario.clock(), policy.zone()));
    model.addAttribute("date", day(scenario.clock(), policy.zone()) + " 2026");
    model.addAttribute("location", policy == KITE ? "New York" : "Madrid");
    model.addAttribute(
        "hours",
        policy == KITE
            ? "Mon–Fri · 09:00–12:30 and 13:30–17:00"
            : "Mon–Thu · 08:30–14:00 and 15:30–18:00. Fri · 08:30–14:00");
    model.addAttribute("download", "/api/v1/examples/" + team + "?minutes=" + minutes);
    model.addAttribute("totals", totals);
    model.addAttribute("view", view);
    model.addAttribute("shifts", shifts);
    model.addAttribute("filters", filters);
    model.addAttribute("rows", rows);
    model.addAttribute("focus", focus(picked, scenario, policy));
    return "queue";
  }
}
