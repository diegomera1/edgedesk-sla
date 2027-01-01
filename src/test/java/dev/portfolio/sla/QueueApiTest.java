package dev.portfolio.sla;

import static org.junit.jupiter.api.Assertions.*;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class QueueApiTest {
  @LocalServerPort int port;
  private static final String K = key(), T = key();
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final String EXAMPLE =
      """
      {"asOf":"2026-04-13T13:15:00Z","tickets":[
        {"reference":"kite:1048","priority":"urgent","state":"open","openedAt":"2026-04-13T13:00:00Z",
        "activities":[{"at":"2026-04-13T13:05:00Z","role":"agent","internal":true}]}]}
      """;

  private static String key() {
    byte[] b = new byte[32];
    new SecureRandom().nextBytes(b);
    return HexFormat.of().formatHex(b);
  }

  @DynamicPropertySource
  static void keys(DynamicPropertyRegistry registry) {
    registry.add("SLA_KITE_KEY", () -> K);
    registry.add("SLA_TIDE_KEY", () -> T);
  }

  private String endpoint(String tenant) {
    return "http://127.0.0.1:" + port + "/api/v1/queues/" + tenant + "/first-response";
  }

  private HttpRequest.Builder request(String org, String key) {
    var builder = HttpRequest.newBuilder(URI.create(endpoint(org))).timeout(Duration.ofSeconds(8));
    if (key != null) builder.header("Authorization", "Bearer " + key);
    return builder;
  }

  private HttpResponse<String> call(HttpRequest.Builder builder, String json) throws Exception {
    try (HttpClient client = HttpClient.newHttpClient()) {
      return client.send(
          builder
              .header("Content-Type", "application/json")
              .POST(HttpRequest.BodyPublishers.ofString(json))
              .build(),
          HttpResponse.BodyHandlers.ofString());
    }
  }

  @Test
  void missingConfigurationAndKeyReuseFailClosed() {
    assertThrows(IllegalArgumentException.class, () -> new QueueKeys(K, K));
    assertThrows(IllegalArgumentException.class, () -> new QueueKeys("weak", T));
    assertDoesNotThrow(() -> new QueueKeys("", ""));
  }

  @Test
  void rejectsUnknownMissingWrongOrDuplicatedCredentialsBeforeParsing() throws Exception {
    for (var b :
        List.of(
            request("kite", null),
            request("tide", K),
            request("kite", T),
            request("other", K),
            request("kite", K).header("Authorization", "Bearer " + K))) {
      var response = call(b, "not json");
      assertEquals(401, response.statusCode());
      assertEquals("Bearer", response.headers().firstValue("WWW-Authenticate").orElse(""));
      assertEquals(
          "service_identity_required", JSON.readTree(response.body()).get("error").asString());
      assertFalse(response.body().contains(K));
    }
  }

  @Test
  void tenantReferenceCannotBeRelabeledByChangingTheUrl() throws Exception {
    var r = call(request("tide", T), EXAMPLE);
    assertEquals(422, r.statusCode());
    assertFalse(r.body().contains("kite"));
    assertEquals(200, call(request("tide", T), EXAMPLE.replace("kite:", "tide:")).statusCode());
  }

  @Test
  void ignoresNotesAndReportsTheCorrectDeadline() throws Exception {
    var r = call(request("kite", K), EXAMPLE);
    assertEquals(200, r.statusCode());
    assertEquals("no-store", r.headers().firstValue("Cache-Control").orElse(""));
    var d = JSON.readTree(r.body()).get("decisions").get(0);
    assertEquals("DUE_SOON", d.get("outcome").asString());
    assertEquals("2026-04-13T13:30:00Z", d.get("dueAt").asString());
    assertEquals(900, d.get("remainingSeconds").asInt());
    assertTrue(d.get("firstReplyAt").isNull());
    assertFalse(r.body().contains("activities"));
  }

  @Test
  void rejectsDuplicateKeysUnexpectedFreeTextCoercionAndTrailingValues() throws Exception {
    for (String bad :
        List.of(
            EXAMPLE.replace("\"tickets\":", "\"tickets\":[],\"tickets\":"),
            EXAMPLE.replace("\"role\":", "\"body\":\"customer-text\",\"role\":"),
            EXAMPLE.replace(":true", ":\"true\""),
            EXAMPLE + "{}",
            "{",
            "")) {
      var response = call(request("kite", K), bad);
      assertEquals(400, response.statusCode());
      assertFalse(response.body().contains("customer-text"));
    }
  }

  @Test
  void rejectsOversizeAndEncodedRequestsIncludingChunkedBodies() throws Exception {
    assertEquals(
        415, call(request("kite", K).header("Content-Encoding", "br"), EXAMPLE).statusCode());
    String bytes = "x".repeat(QueueApi.MAX_BYTES + 1);
    assertEquals(413, call(request("kite", K), bytes).statusCode());
    try (HttpClient client = HttpClient.newHttpClient()) {
      var req =
          request("kite", K)
              .header("Content-Type", "application/json")
              .POST(
                  HttpRequest.BodyPublishers.ofInputStream(() ->
                      new java.io.ByteArrayInputStream(bytes.getBytes(StandardCharsets.UTF_8))))
              .build();
      assertEquals(413, client.send(req, HttpResponse.BodyHandlers.discarding()).statusCode());
      var plain =
          request("kite", K)
              .header("Content-Type", "text/plain")
              .POST(HttpRequest.BodyPublishers.ofString("{}"))
              .build();
      assertEquals(415, client.send(plain, HttpResponse.BodyHandlers.discarding()).statusCode());
    }
  }

  @Test
  void simultaneousOrganizationsHaveIndependentCalendarsAndNoCarryOver() throws Exception {
    try (HttpClient client = HttpClient.newHttpClient()) {
      var results = new ArrayList<CompletableFuture<HttpResponse<String>>>();
      for (int i = 0; i < 24; i++) {
        boolean kite = i % 2 == 0;
        String body = kite ? EXAMPLE : EXAMPLE.replace("kite:", "tide:");
        var req =
            request(kite ? "kite" : "tide", kite ? K : T)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        results.add(client.sendAsync(req, HttpResponse.BodyHandlers.ofString()));
      }
      for (int i = 0; i < results.size(); i++) {
        var res = results.get(i).join();
        assertEquals(200, res.statusCode());
        var report = JSON.readTree(res.body());
        assertEquals(i % 2 == 0 ? "kite" : "tide", report.get("organization").asString());
        assertEquals(
            i % 2 == 0 ? "2026-04-13T13:30:00Z" : "2026-04-13T14:00:00Z",
            report.get("decisions").get(0).get("dueAt").asString());
      }
    }
  }
}
