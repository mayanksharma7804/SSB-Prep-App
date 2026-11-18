import { describe, it } from "node:test";
import assert from "node:assert/strict";
import { hmacHex, safeEqualHex } from "./payments.js";
import { fileSafeName, isoWeekday, istToUtc, escapeHtml } from "./util.js";
import { parseRss } from "./news.js";
import { setNumberForProduct } from "./config.js";
import { accountIdFor } from "./billing.js";

describe("payment signatures", () => {
  it("matches Razorpay's documented order|payment HMAC format", () => {
    const sig = hmacHex("secret", "order_ABC|pay_XYZ");
    assert.equal(sig.length, 64);
    assert.ok(safeEqualHex(sig, hmacHex("secret", "order_ABC|pay_XYZ")));
    assert.ok(!safeEqualHex(sig, hmacHex("secret", "order_ABC|pay_XYz")));
    assert.ok(!safeEqualHex(sig, hmacHex("other", "order_ABC|pay_XYZ")));
  });
  it("raw-body webhook signature differs from re-serialised JSON", () => {
    const raw = Buffer.from('{"event": "payment.captured",  "x":1}');
    const reserialised = JSON.stringify(JSON.parse(raw.toString()));
    assert.notEqual(hmacHex("s", raw), hmacHex("s", reserialised));
  });
  it("rejects different-length input without throwing", () => {
    assert.equal(safeEqualHex("abc", "abcd"), false);
  });
});

describe("time helpers (IST)", () => {
  it("converts IST slot to UTC", () => {
    assert.equal(istToUtc("2026-12-01", "21:00").toISOString(), "2026-12-01T15:30:00.000Z");
    assert.equal(istToUtc("2026-12-01", "22:15").toISOString(), "2026-12-01T16:45:00.000Z");
  });
  it("computes ISO weekday", () => {
    assert.equal(isoWeekday("2026-11-16"), 1); // Monday
    assert.equal(isoWeekday("2026-11-22"), 7); // Sunday
  });
});

describe("file naming", () => {
  it("builds Name_Psych_Dossier style names safely", () => {
    assert.equal(fileSafeName("Rahul K. Sharma"), "Rahul_K_Sharma");
    assert.equal(fileSafeName("../../etc/passwd"), "etcpasswd");
    assert.equal(fileSafeName("   "), "Candidate");
  });
  it("escapes html in emails", () => {
    assert.equal(escapeHtml(`<script>"x"&'y'</script>`), "&lt;script&gt;&quot;x&quot;&amp;&#39;y&#39;&lt;/script&gt;");
  });
});

describe("products", () => {
  it("maps only paid set products", () => {
    assert.equal(setNumberForProduct("practice_set_3"), 3);
    assert.equal(setNumberForProduct("practice_set_6"), 6);
    assert.equal(setNumberForProduct("practice_set_2"), null); // free set can't be "bought"
    assert.equal(setNumberForProduct("practice_set_7"), null);
    assert.equal(setNumberForProduct("premium"), null);
  });
  it("account id is stable and not the raw uid", () => {
    assert.equal(accountIdFor("abc"), accountIdFor("abc"));
    assert.notEqual(accountIdFor("abc"), "abc");
  });
});

describe("news RSS parsing", () => {
  it("parses Google News style items and drops non-https links", () => {
    const xml = `<rss><channel>
      <item><title>Navy commissions frigate - The Hindu</title><link>https://example.com/a</link><pubDate>Tue, 17 Nov 2026 10:00:00 GMT</pubDate><source url="https://thehindu.com">The Hindu</source></item>
      <item><title>Bad link</title><link>http://insecure.example.com</link></item>
    </channel></rss>`;
    const items = parseRss(xml);
    assert.equal(items.length, 1);
    assert.equal(items[0].title, "Navy commissions frigate");
    assert.equal(items[0].source, "The Hindu");
  });
});
