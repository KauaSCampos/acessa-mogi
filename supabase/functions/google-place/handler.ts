type Configuration = { url: string; serviceKey: string; googleKey: string };

/** Tests inject transport and never contact remote services. */
export function createHandler(config: Configuration, transport: typeof fetch = fetch) {
  return async (req: Request) => {
    const reply = (status: number, body: unknown) => new Response(JSON.stringify(body), {
      status, headers: { "Content-Type": "application/json" },
    });
    if (req.method !== "POST") return reply(405, { error: "method" });
    const { url, serviceKey, googleKey } = config;
    if (!url || !serviceKey || !googleKey) return reply(503, { error: "configuration" });
    const token = req.headers.get("authorization")?.replace(/^Bearer\s+/i, "");
    if (!token) return reply(401, { error: "session" });
    const headers = { apikey: serviceKey, Authorization: `Bearer ${serviceKey}`, "Content-Type": "application/json" };
    const rpc = (name: string, body: unknown) => transport(`${url}/rest/v1/rpc/${name}`, {
      method: "POST", headers, body: JSON.stringify(body), signal: AbortSignal.timeout(10000),
    });
    try {
      const auth = await transport(`${url}/auth/v1/user`, {
        headers: { apikey: serviceKey, Authorization: `Bearer ${token}` }, signal: AbortSignal.timeout(10000),
      });
      if (!auth.ok) return reply(401, { error: "session" });
      const user = await auth.json();
      if (typeof user.id !== "string") return reply(401, { error: "session" });
      let input;
      try { input = await req.json(); } catch { return reply(400, { error: "body" }); }
      const id = input?.place_id;
      if (typeof id !== "string" || !/^[A-Za-z0-9_-]{1,255}$/.test(id)) return reply(400, { error: "place_id" });
      const budget = await rpc("reserve_google_place_lookup", { p_user_id: user.id });
      if (!budget.ok) return reply(budget.status===400 ? 429 : 502, { error: "quota" });
      const response = await transport(`https://places.googleapis.com/v1/places/${encodeURIComponent(id)}`, {
        headers: { "X-Goog-Api-Key": googleKey, "X-Goog-FieldMask": "id" }, signal: AbortSignal.timeout(10000),
      });
      if (response.status === 404) return reply(404, { error: "place_unavailable" });
      if (response.status === 429) return reply(429, { error: "google_quota" });
      if (!response.ok) return reply(502, { error: "google" });
      const place = await response.json();
      if (place.id !== id) return reply(409, { error: "place_id_replaced" });
      const registered = await rpc("register_verified_google_place", { p_place_id: id });
      if (!registered.ok) return reply(502, { error: "association" });
      const internal = await registered.json();
      if (typeof internal !== "string") return reply(502, { error: "association" });
      return reply(200, { id: internal });
    } catch {
      return reply(502, { error: "unavailable" });
    }
  };
}
