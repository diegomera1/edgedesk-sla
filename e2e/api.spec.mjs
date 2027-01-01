import { test, expect } from "@playwright/test";
import { readFileSync } from "node:fs";
import { identity, contract } from "./contract.mjs";

test("all three OpenAPI operations, examples and rejected cross-scope input match the contract", async ({
  request,
}) => {
  const { spec, checkResponse, validate } = await contract();
  expect(Object.keys(spec.paths)).toHaveLength(3);
  const status = await request.get("/api/health");
  expect(status.status()).toBe(200);
  checkResponse("/health", "get", 200, await status.json());
  const path = "/v1/queues/{tenant}/first-response";
  const sample = {
    asOf: "2026-04-13T13:15:00Z",
    tickets: [
      {
        reference: "kite:1048",
        priority: "urgent",
        state: "open",
        openedAt: "2026-04-13T13:00:00Z",
        activities: [],
      },
    ],
  };
  validate(spec.components.schemas.Snapshot, sample);
  const headers = identity("SLA_KITE_KEY");
  const route = "/api/v1/queues/kite/first-response";
  const cases = [
    [200, { headers, data: sample }],
    [400, { headers, data: { ...sample, notes: "not allowed" } }],
    [401, { headers: identity("SLA_TIDE_KEY"), data: sample }],
    [413, { headers, data: { tickets: ["x".repeat(262144)] } }],
    [415, { headers, data: "plain" }],
    [
      422,
      {
        headers,
        data: { ...sample, tickets: [...sample.tickets, ...sample.tickets] },
      },
    ],
  ];
  for (const [code, opts] of cases) {
    const res = await request.post(route, opts);
    expect(res.status()).toBe(code);
    const payload = await res.json();
    checkResponse(path, "post", code, payload);
    if (code === 200) expect(payload.decisions[0].remainingSeconds).toBe(900);
  }
  for (const org of ["tide", "kite"]) {
    for (const minutes of [0, 15, 120]) {
      const example = await request.get(
        "/api/v1/examples/" + org + "?minutes=" + minutes,
      );
      expect(example.status()).toBe(200);
      const payload = await example.json();
      checkResponse("/v1/examples/{team}", "get", 200, payload);
      expect(payload.organization).toBe(org);
    }
  }
  expect(
    (await request.get("/api/v1/examples/kite?minutes=-999")).status(),
  ).toBe(400);
});

test("the downloaded report matches the selected clock and the entire team", async ({
  page,
}) => {
  await page.goto("/?team=tide&view=pending&minutes=15");
  const pending = page.waitForEvent("download");
  await page.locator("a.export").click();
  const file = await pending;
  expect(file.suggestedFilename()).toEqual("tide-first-response.json");
  const report = JSON.parse(readFileSync(await file.path(), "utf8"));
  expect(report.organization).toBe("tide");
  expect(report.asOf).toBe("2026-03-31T06:55:00Z");
  expect(report.decisions).toHaveLength(5);
  expect(report.decisions[0].outcome).toBe("OVERDUE");
  expect(report.decisions[0].allocation.map((x) => x.seconds)).toEqual([
    600, 1200,
  ]);
});
