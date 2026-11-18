import { XMLParser } from "fast-xml-parser";
import { FieldValue } from "firebase-admin/firestore";
import { logger } from "firebase-functions";
import { onSchedule } from "firebase-functions/v2/scheduler";
import { NEWS_FEEDS, REGION, TIMEZONE } from "./config.js";
import { db } from "./util.js";

export interface NewsItem {
  title: string;
  link: string;
  source: string;
  publishedAt: number; // epoch millis
}

const parser = new XMLParser({ ignoreAttributes: false, attributeNamePrefix: "@_" });

export function parseRss(xml: string): NewsItem[] {
  const doc = parser.parse(xml);
  const raw = doc?.rss?.channel?.item;
  const items = Array.isArray(raw) ? raw : raw ? [raw] : [];
  const out: NewsItem[] = [];
  for (const it of items) {
    const link = typeof it.link === "string" ? it.link : "";
    if (!link.startsWith("https://")) continue; // https only
    let title = String(it.title ?? "").trim();
    let source = typeof it.source === "object" ? String(it.source["#text"] ?? "") : String(it.source ?? "");
    // Google News appends " - Source" to titles.
    const dash = title.lastIndexOf(" - ");
    if (dash > 0 && (!source || title.endsWith(source))) {
      source = source || title.slice(dash + 3);
      title = title.slice(0, dash);
    }
    const ts = Date.parse(String(it.pubDate ?? ""));
    if (!title) continue;
    out.push({ title: title.slice(0, 220), link: link.slice(0, 1000), source: source.slice(0, 80), publishedAt: Number.isFinite(ts) ? ts : Date.now() });
  }
  return out;
}

/** Refreshes the cached defence news brief every 4 hours. Clients only ever read the cache. */
export const refreshNews = onSchedule({ schedule: "every 4 hours", timeZone: TIMEZONE, region: REGION }, async () => {
  const feeds = NEWS_FEEDS.value()
    .split(",")
    .map((s) => s.trim())
    .filter((s) => s.startsWith("https://"));
  const all: NewsItem[] = [];
  for (const url of feeds) {
    try {
      const res = await fetch(url, { headers: { "User-Agent": "SSBPrepNewsBot/1.0" } });
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      all.push(...parseRss(await res.text()));
    } catch (e) {
      logger.warn("Feed failed", { url, error: (e as Error).message });
    }
  }
  const seen = new Set<string>();
  const items = all
    .sort((a, b) => b.publishedAt - a.publishedAt)
    .filter((i) => {
      const key = i.title.toLowerCase();
      if (seen.has(key)) return false;
      seen.add(key);
      return true;
    })
    .slice(0, 40);
  if (items.length === 0) return;
  await db().doc("news_cache/latest").set({ items, updatedAt: FieldValue.serverTimestamp() });
  logger.info("News refreshed", { count: items.length });
});
