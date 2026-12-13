import { importPkcs8, signRs256 } from "./crypto.ts";

interface ServiceAccount {
  client_email: string;
  private_key: string;
  private_key_id?: string;
}

const SCOPES = ["https://www.googleapis.com/auth/datastore", "https://www.googleapis.com/auth/androidpublisher"].join(" ");

/**
 * OAuth access tokens for the Google Cloud service account (Firestore REST + Play Developer API),
 * using the JWT-bearer grant. Cached per isolate until 5 minutes before expiry.
 */
export class GoogleAuth {
  private token?: { value: string; expiresAt: number };
  private pending?: Promise<string>;

  constructor(
    private readonly serviceAccountJson: string,
    private readonly fetcher: typeof fetch = (...a) => fetch(...a),
  ) {}

  async accessToken(): Promise<string> {
    if (this.token && this.token.expiresAt - 300_000 > Date.now()) return this.token.value;
    this.pending ??= this.fetchToken().finally(() => (this.pending = undefined));
    return this.pending;
  }

  private async fetchToken(): Promise<string> {
    let sa: ServiceAccount;
    try {
      sa = JSON.parse(this.serviceAccountJson) as ServiceAccount;
    } catch {
      throw new Error("GCP_SERVICE_ACCOUNT_JSON is not valid JSON");
    }
    if (!sa.client_email || !sa.private_key) throw new Error("GCP_SERVICE_ACCOUNT_JSON is missing client_email/private_key");
    const now = Math.floor(Date.now() / 1000);
    const assertion = await signRs256(
      { iss: sa.client_email, scope: SCOPES, aud: "https://oauth2.googleapis.com/token", iat: now, exp: now + 3600 },
      await importPkcs8(sa.private_key),
      sa.private_key_id,
    );
    const res = await this.fetcher("https://oauth2.googleapis.com/token", {
      method: "POST",
      headers: { "content-type": "application/x-www-form-urlencoded" },
      body: new URLSearchParams({ grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion }).toString(),
    });
    if (!res.ok) throw new Error(`Google token exchange failed: ${res.status} ${(await res.text()).slice(0, 200)}`);
    const body = (await res.json()) as { access_token: string; expires_in: number };
    this.token = { value: body.access_token, expiresAt: Date.now() + body.expires_in * 1000 };
    return body.access_token;
  }
}
