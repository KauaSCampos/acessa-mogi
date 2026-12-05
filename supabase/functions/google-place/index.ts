// Deployment is pending explicit authorization. Secrets stay on the server.
import { createHandler } from "./handler.ts";
Deno.serve(createHandler({
  url: Deno.env.get("SUPABASE_URL") ?? "",
  serviceKey: Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "",
  googleKey: Deno.env.get("GOOGLE_PLACES_SERVER_KEY") ?? "",
}));
