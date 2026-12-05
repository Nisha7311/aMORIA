// Sends one row of public.notifications to the recipient's phones through FCM.
// Called by a Supabase Database Webhook on INSERT. See docs/SETUP.md.
// Secrets: WEBHOOK_SECRET, FCM_SERVICE_ACCOUNT (the service account JSON).
import { createClient } from "npm:@supabase/supabase-js@2";

const encode = (data: Uint8Array | string) =>
  btoa(typeof data === "string" ? data : String.fromCharCode(...data))
    .replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");

async function accessToken(account: { client_email: string; private_key: string }) {
  const now = Math.floor(Date.now() / 1000);
  const unsigned = encode(JSON.stringify({ alg: "RS256", typ: "JWT" })) + "." +
    encode(JSON.stringify({
      iss: account.client_email,
      scope: "https://www.googleapis.com/auth/firebase.messaging",
      aud: "https://oauth2.googleapis.com/token",
      iat: now,
      exp: now + 3600,
    }));
  const der = Uint8Array.from(
    atob(account.private_key.replace(/-----[^-]+-----|\s/g, "")),
    (c) => c.charCodeAt(0),
  );
  const key = await crypto.subtle.importKey(
    "pkcs8", der, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["sign"],
  );
  const signature = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(unsigned));
  const response = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion: `${unsigned}.${encode(new Uint8Array(signature))}`,
    }),
  });
  if (!response.ok) throw new Error("token request failed");
  return (await response.json()).access_token as string;
}

Deno.serve(async (request) => {
  const secret = Deno.env.get("WEBHOOK_SECRET");
  if (!secret || request.headers.get("x-webhook-secret") !== secret) {
    return new Response("forbidden", { status: 403 });
  }
  const id = (await request.json())?.record?.id;
  if (typeof id !== "number") return new Response("bad request", { status: 400 });

  const db = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!);
  // Claiming the row first means a repeated webhook cannot send twice.
  const { data: note } = await db.from("notifications")
    .update({ pushed_at: new Date().toISOString() })
    .eq("id", id).is("pushed_at", null).select().maybeSingle();
  if (!note) return new Response("nothing to send");

  const { data: devices } = await db.from("device_tokens").select("token").eq("user_id", note.recipient);
  if (!devices?.length) return new Response("no devices");

  const account = JSON.parse(Deno.env.get("FCM_SERVICE_ACCOUNT")!);
  const bearer = await accessToken(account);
  for (const { token } of devices) {
    const response = await fetch(`https://fcm.googleapis.com/v1/projects/${account.project_id}/messages:send`, {
      method: "POST",
      headers: { Authorization: `Bearer ${bearer}`, "Content-Type": "application/json" },
      body: JSON.stringify({
        message: {
          token,
          // Data only: the app builds the notification and applies the user's preferences.
          data: {
            id: String(note.id), type: note.type, title: note.title,
            body: note.body, target: note.target,
          },
          android: { priority: "HIGH", ttl: note.type === "call" ? "45s" : "86400s" },
        },
      }),
    });
    if (response.status === 404) await db.from("device_tokens").delete().eq("token", token);
  }
  return new Response("sent");
});
