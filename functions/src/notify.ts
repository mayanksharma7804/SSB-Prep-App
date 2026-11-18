import { getMessaging } from "firebase-admin/messaging";
import { logger } from "firebase-functions";
import { db } from "./util.js";

/** Push a notification to every registered device of a user; prunes dead tokens. */
export async function notifyUser(uid: string, title: string, body: string, data: Record<string, string> = {}): Promise<void> {
  const snap = await db().collection(`users/${uid}/tokens`).get();
  const tokens = snap.docs.map((d) => d.id);
  if (tokens.length === 0) return;
  try {
    const res = await getMessaging().sendEachForMulticast({
      tokens,
      notification: { title, body },
      data,
      android: { priority: "high", notification: { channelId: "updates" } },
    });
    const dead: string[] = [];
    res.responses.forEach((r, i) => {
      const code = r.error?.code;
      if (code === "messaging/registration-token-not-registered" || code === "messaging/invalid-registration-token") {
        dead.push(tokens[i]);
      }
    });
    await Promise.all(dead.map((t) => db().doc(`users/${uid}/tokens/${t}`).delete()));
  } catch (e) {
    logger.warn("notifyUser failed", { uid, error: (e as Error).message });
  }
}
