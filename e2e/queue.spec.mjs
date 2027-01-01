import { test, expect } from "@playwright/test";
import { AxeBuilder } from "@axe-core/playwright";

test("switching between waiting, replied and review uses the matching summary", async ({
  page,
}) => {
  await page.goto("/");
  await expect(page.locator(".rows a")).toHaveCount(6);
  await page.getByRole("link", { name: /For review/ }).click();
  await expect(page.locator(".rows a")).toHaveCount(1);
  await expect(page.locator(".overview")).toHaveText(/missing reply history/);
  await expect(page.locator(".overview")).not.toContainText("overdue");
  await page.getByRole("link", { name: /Replied/ }).click();
  await expect(page.locator(".rows a")).toHaveCount(2);
  await expect(page.locator(".overview")).toContainText(/1 on time/);
  await expect(page.locator(".overview")).toContainText(/1 replied late/);
  await page.getByRole("link", { name: /Awaiting reply/ }).click();
  await expect(page.locator(".rows a")).toHaveCount(3);
  await expect(page.locator(".overview")).toContainText(/1 overdue/);
});

test("a 15-minute simulation crosses the deadline without counting the internal note", async ({
  page,
}) => {
  await page.goto("/");
  const focus = page.locator("#decision");
  await expect(focus.locator(".badge")).toHaveText("Due soon");
  await expect(focus.locator(".deadline")).toContainText("09:15");
  await expect(focus).toContainText("08:15");
  await expect(focus.locator(".rule li")).toHaveCount(4);
  await expect(focus).toContainText("None recorded");
  await page.getByRole("link", { name: "+15 min" }).click();
  await expect(focus.locator(".badge")).toHaveText("Overdue");
  await expect(page.locator(".overview")).toContainText(/2 overdue/);
  await expect(focus.locator(".gauge b")).toHaveText("35m");
  await page.reload();
  await expect(focus.locator(".badge")).toHaveText("Overdue");
  await page.getByRole("link", { name: "Start" }).click();
  await expect(focus.locator(".badge")).toHaveText("Due soon");
});

test("same number, different policy, different deadline and a closed Monday", async ({
  page,
}) => {
  await page.goto("/");
  await page.getByRole("link", { name: "Tide Works" }).click();
  await expect(page.locator("h2")).toHaveText("Warehouse schedule");
  await expect(page.locator("#decision")).toContainText("#1048");
  await expect(page.locator(".deadline")).toContainText("08:50");
  await expect(page.locator(".rule")).toContainText("Team closure");
  await page
    .locator(".rows a")
    .filter({ hasText: "Change dock access" })
    .click();
  await expect(page.locator("#decision .badge")).toHaveText("On time");
  await expect(page.locator("#decision")).toContainText(
    "exactly at the deadline",
  );
  await page.getByRole("link", { name: "Kite Studio" }).click();
  await expect(page.locator("h2")).toHaveText("Missing export column");
});

test("the queue works with JS disabled and has a reachable skip link", async ({
  browser,
  baseURL,
}) => {
  const page = await browser.newPage({
    javaScriptEnabled: false,
    baseURL,
    viewport: { width: 390, height: 844 },
  });
  const unexpected = [];
  page.on("request", (request) => {
    if (!request.url().startsWith(baseURL + "/"))
      unexpected.push(request.url());
  });
  const response = await page.goto("/");
  expect(response.headers()["content-security-policy"]).toContain(
    "default-src 'none'",
  );
  await page.keyboard.press("Tab");
  await expect(page.locator(".skip")).toBeFocused();
  await page.keyboard.press("Enter");
  await expect(page.locator("#queue")).toBeFocused();
  await page.keyboard.press("Tab");
  await expect(page.locator(".views a").first()).toBeFocused();
  await page.keyboard.press("Tab");
  await page.keyboard.press("Enter");
  await expect(page.locator(".rows a")).toHaveCount(3);
  await page.locator(".rows a").last().click();
  await expect(page.locator("h2")).toHaveText("Checkout stalled");
  await page.locator(".back").click();
  await page.locator("summary").click();
  await expect(page.locator("details p").first()).toContainText("13:30");
  expect(unexpected).toEqual([]);
  await page.close();
});

test("mobile and desktop templates fit and have no matching axe violations", async ({
  page,
}) => {
  for (const [width, route] of [
    [320, "/?team=tide"],
    [390, "/?team=kite&minutes=120&view=review"],
    [650, "/"],
    [940, "/"],
    [1440, "/?team=kite&ticket=1044"],
  ]) {
    await page.setViewportSize({ width, height: 920 });
    await page.goto(route);
    await page.evaluate(() => document.fonts.ready);
    expect(
      await page.evaluate(() => document.body.scrollWidth),
    ).toBeLessThanOrEqual(width);
    if (width === 650 || width === 940) continue;
    const result = await new AxeBuilder({ page })
      .withTags(["wcag2a", "wcag2aa", "wcag21a", "wcag21aa", "wcag22aa"])
      .analyze();
    expect(
      result.violations.map((v) => [
        v.id,
        v.nodes.map((n) => [n.target, n.failureSummary]).slice(0, 3),
      ]),
    ).toEqual([]);
  }
});
