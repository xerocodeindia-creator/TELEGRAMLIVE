import { readRows, upsertByClientId } from "@/lib/n8n";
import { IS_AISHA } from "@/lib/brand";

// Ashish Team v6.0 (25 Dec 2026): profile photos of the admin and the team (small JPEG, key = name in small letters).
const TABLE = process.env.N8N_TEAM_PHOTOS_TABLE_ID || (IS_AISHA ? "" : "amoqtkINyv6zu3TC");
export const PHOTOS_ON = !!TABLE;
type Photo = { data: string; v: string };
let kept: { at: number; map: Map<string, Photo> } | null = null;
let loading: Promise<Map<string, Photo>> | null = null;
export const photoKey = (name: string) => name.replace(/\s+/g, " ").trim().toLowerCase().slice(0, 40);

export async function photos(): Promise<Map<string, Photo>> {
  if (!TABLE) return new Map();
  if (kept && Date.now() - kept.at < 5 * 60000) return kept.map;
  if (!loading) loading = readRows(TABLE, { max: 200, pageSize: 50 }).then(rows => {
    const map = new Map<string, Photo>();
    for (const r of rows) if (r.client_id && r.photo) map.set(String(r.client_id), { data: String(r.photo), v: String(Date.parse(String(r.updated_iso || "")) || r.id) });
    kept = { at: Date.now(), map };
    return map;
  }).finally(() => { loading = null; });
  return loading.catch(() => kept?.map || new Map());
}
/** name (small letters) → version, so the app downloads a photo again only when it changed. */
export async function photoVersions(): Promise<Record<string, string>> { return Object.fromEntries([...(await photos())].map(([k, p]) => [k, p.v])); }

export async function savePhoto(name: string, base64: string) {
  if (!TABLE) throw new Error("Photos are not set up");
  const updated_iso = new Date().toISOString();
  await upsertByClientId(TABLE, photoKey(name), { photo: base64, updated_iso });
  const map = new Map(await photos());
  if (base64) map.set(photoKey(name), { data: base64, v: String(Date.parse(updated_iso)) }); else map.delete(photoKey(name));
  kept = { at: Date.now(), map };
}
