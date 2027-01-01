package dev.portfolio.sla;

import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Collections;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
final class QueueKeys {
  private static final Pattern KEY = Pattern.compile("[0-9a-f]{64}");
  private final String kite;
  private final String tide;

  QueueKeys(@Value("${SLA_KITE_KEY:}") String kite, @Value("${SLA_TIDE_KEY:}") String tide) {
    this.kite = kite;
    this.tide = tide;
    if (!kite.isEmpty() && !KEY.matcher(kite).matches()
        || !tide.isEmpty() && !KEY.matcher(tide).matches()
        || !kite.isEmpty() && kite.equals(tide))
      throw new IllegalArgumentException(
          "Provide unique per-team service keys using scripts/keys.py");
  }

  boolean accepts(String tenant, HttpServletRequest request) {
    String expected =
        switch (tenant) {
          case "kite" -> kite;
          case "tide" -> tide;
          default -> "";
        };
    var headers = Collections.list(request.getHeaders("Authorization"));
    if (expected.isEmpty() || headers.size() != 1) return false;
    String header = headers.getFirst();
    if (!header.startsWith("Bearer ") || !KEY.matcher(header.substring(7)).matches()) return false;
    return MessageDigest.isEqual(
        expected.getBytes(StandardCharsets.US_ASCII),
        header.substring(7).getBytes(StandardCharsets.US_ASCII));
  }
}
