import nodemailer from "nodemailer";
import { logger } from "firebase-functions";
import { MAIL_PASS, MAIL_USER } from "./config.js";

export interface MailAttachment {
  filename: string;
  content: Buffer;
  contentType: string;
}

/** Sends mail through the configured Gmail/Workspace account. Failures are logged, never thrown,
 *  so a mail outage can't roll back a payment or booking that already succeeded. */
export async function sendMail(to: string, subject: string, html: string, attachments: MailAttachment[] = []): Promise<boolean> {
  try {
    const transport = nodemailer.createTransport({
      service: "gmail",
      auth: { user: MAIL_USER.value(), pass: MAIL_PASS.value() },
    });
    await transport.sendMail({
      from: `SSB Prep <${MAIL_USER.value()}>`,
      to,
      subject,
      html,
      attachments,
    });
    return true;
  } catch (e) {
    logger.error("sendMail failed", { subject, error: (e as Error).message });
    return false;
  }
}
