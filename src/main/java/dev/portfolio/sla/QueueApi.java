package dev.portfolio.sla;

import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.JacksonException;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.json.JsonMapper;

@RestController
final class QueueApi {
  static final int MAX_BYTES = 262144;
  private final FirstResponse engine;
  private final QueueKeys keys;

  // The public examples are served separately. Only the authenticated path parses caller data.
  private final JsonMapper strict =
      JsonMapper.builder()
          .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
          .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
          .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
          .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
          .build();

  QueueApi(FirstResponse engine, QueueKeys keys) {
    this.engine = engine;
    this.keys = keys;
  }

  @GetMapping("/api/health")
  Map<String, String> health() {
    return Map.of("service", "edgedesk-sla", "status", "ok");
  }

  @PostMapping(
      path = "/api/v1/queues/{tenant}/first-response",
      produces = MediaType.APPLICATION_JSON_VALUE)
  ResponseEntity<?> evaluate(@PathVariable String tenant, HttpServletRequest request) {
    if (!keys.accepts(tenant, request))
      return ResponseEntity.status(401)
          .header(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
          .body(Map.of("error", "service_identity_required"));
    if (request.getQueryString() != null) return problem(400, "unexpected_query");
    String type = request.getContentType();
    if (type == null
        || !type.split(";", 2)[0].strip().equalsIgnoreCase("application/json")
        || request.getHeader("Content-Encoding") != null) return problem(415, "json_required");
    if (request.getContentLengthLong() > MAX_BYTES) return problem(413, "batch_too_large");

    byte[] bytes;
    try {
      bytes = request.getInputStream().readNBytes(MAX_BYTES + 1);
    } catch (IOException e) {
      return problem(400, "body_unreadable");
    }
    if (bytes.length > MAX_BYTES) return problem(413, "batch_too_large");
    FirstResponse.Snapshot snapshot;
    try {
      snapshot = strict.readValue(bytes, FirstResponse.Snapshot.class);
    } catch (JacksonException e) {
      return problem(400, "invalid_json");
    }
    try {
      return ResponseEntity.ok(engine.evaluate(ServiceCalendar.forTenant(tenant), snapshot));
    } catch (IllegalArgumentException e) {
      return problem(422, "invalid_snapshot");
    }
  }

  private ResponseEntity<Map<String, String>> problem(int status, String error) {
    return ResponseEntity.status(status).body(Map.of("error", error));
  }
}
