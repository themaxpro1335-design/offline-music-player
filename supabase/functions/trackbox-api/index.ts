import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2.49.1";

const URL = Deno.env.get("SUPABASE_URL")!;
const SECRET_KEYS = JSON.parse(Deno.env.get("SUPABASE_SECRET_KEYS") ?? "{}");
const SERVICE_KEY = SECRET_KEYS.default as string;
const PUBLISHABLE_KEYS = JSON.parse(Deno.env.get("SUPABASE_PUBLISHABLE_KEYS") ?? "{}");
const PUBLISHABLE_KEY = PUBLISHABLE_KEYS.default as string;
const GENRES = ["Шансон", "Поп", "Рэп / Хип-хоп", "Рок", "Электроника", "Фонк", "Лирика", "Дворовая", "Инструментал", "Другое"];
function normalizeGenre(value: unknown): string {
  const genre = String(value ?? "Другое").trim();
  if (!GENRES.includes(genre)) throw new Error("Выбран неизвестный жанр");
  return genre;
}
const supabase = createClient(URL, SERVICE_KEY, {
  auth: { autoRefreshToken: false, persistSession: false, detectSessionInUrl: false },
});
const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-trackbox-session",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
  "Content-Type": "application/json",
};

function response(data: unknown, status = 200) {
  return new Response(JSON.stringify(data), { status, headers: cors });
}
async function rest(path: string, init: RequestInit = {}) {
  const r = await fetch(URL + path, {
    ...init,
    headers: {
      apikey: SERVICE_KEY,
      "Content-Type": "application/json",
      ...(init.headers ?? {}),
    },
  });
  const body = await r.text();
  if (!r.ok) throw new Error("Supabase REST HTTP " + r.status + ": " + body.slice(0, 700));
  return body ? JSON.parse(body) : null;
}
function constantTimeEqual(a: string, b: string) {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}
function hex(bytes: Uint8Array) {
  return Array.from(bytes, b => b.toString(16).padStart(2, "0")).join("");
}
function unhex(value: string) {
  return new Uint8Array(value.match(/.{2}/g)?.map(x => parseInt(x, 16)) ?? []);
}
async function passwordHash(password: string, salt: Uint8Array) {
  const key = await crypto.subtle.importKey("raw", new TextEncoder().encode(password), "PBKDF2", false, ["deriveBits"]);
  const bits = await crypto.subtle.deriveBits({ name: "PBKDF2", salt, iterations: 310000, hash: "SHA-256" }, key, 256);
  return hex(new Uint8Array(bits));
}
async function sha256(value: string) {
  return hex(new Uint8Array(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(value))));
}
async function issueSession(artistId: string) {
  const tokenBytes = crypto.getRandomValues(new Uint8Array(32));
  const token = hex(tokenBytes);
  await rest("/rest/v1/rpc/trackbox_create_session", {
    method: "POST",
    body: JSON.stringify({ p_artist_id: artistId, p_token_hash: await sha256(token), p_expires_at: new Date(Date.now() + 30 * 86400000).toISOString() }),
  });
  return token;
}
async function requireArtist(req: Request) {
  const token = req.headers.get("x-trackbox-session") ?? "";
  if (token.length < 40) throw new Error("Требуется вход в аккаунт");
  const rows = await rest("/rest/v1/rpc/trackbox_auth_session", {
    method: "POST", body: JSON.stringify({ p_token_hash: await sha256(token) }),
  });
  if (!rows) throw new Error("Сессия истекла. Войди снова.");
  return rows as { id: string; performer_name: string; nickname: string };
}
async function removeStorageObjects(bucket: "tracks" | "covers", paths: string[]) {
  const unique = [...new Set(paths.filter(Boolean))];
  if (!unique.length) return;
  for (let i = 0; i < unique.length; i += 1000) {
    const r = await fetch(URL + "/storage/v1/object/" + bucket, {
      method: "DELETE",
      headers: { apikey: SERVICE_KEY, Authorization: "Bearer " + SERVICE_KEY, "Content-Type": "application/json" },
      body: JSON.stringify({ prefixes: unique.slice(i, i + 1000) }),
    });
    if (!r.ok) throw new Error("Не удалось очистить Storage (" + bucket + "): " + (await r.text()).slice(0, 300));
  }
}
async function signedUpload(bucket: "tracks" | "covers", artistId: string, filename: string, contentType: string) {
  const safe = filename.replace(/[^a-zA-Z0-9._-]/g, "_").slice(-90) || "file";
  // A Storage object path is relative to the bucket: artistId/filename (never bucket/artistId/...).
  const path = artistId + "/" + crypto.randomUUID() + "-" + safe;
  if (!path || path.startsWith("/") || path.startsWith(bucket + "/") ||
      path.split("/").some(part => !part || part === "." || part === "..")) {
    throw new Error("Некорректный путь файла для Storage (" + bucket + ")");
  }

  const { data, error } = await supabase.storage.from(bucket).createSignedUploadUrl(path, { upsert: false });
  if (error) throw new Error("Storage createSignedUploadUrl (" + bucket + "): " + error.message);

  const token = String(data.token ?? "");
  if (!token) throw new Error("Storage не вернул токен подписанной загрузки для бакета " + bucket);

  // Build the canonical REST endpoint from the project URL, bucket, object path and signed token.
  // This is the same endpoint used internally by supabase-js uploadToSignedUrl().
  const encodedPath = path.split("/").map(part => encodeURIComponent(part)).join("/");
  const uploadUrl = URL.replace(/\/+$/, "") +
    "/storage/v1/object/upload/sign/" + bucket + "/" + encodedPath +
    "?token=" + encodeURIComponent(token);

  return {
    path,
    token,
    signedUrl: uploadUrl,
    uploadUrl,
    publicUrl: URL.replace(/\/+$/, "") + "/storage/v1/object/public/" + bucket + "/" + encodedPath,
    contentType,
  };
}


const RADIO_TAGS: Record<string, string[]> = {
  "Шансон": ["шансон", "russian chanson", "chanson"],
  "Поп": ["pop", "russian pop"],
  "Рэп / Хип-хоп": ["rap", "hip-hop"],
  "Рок": ["rock", "russian rock"],
  "Электроника": ["electronic", "electronica"],
  "Фонк": ["phonk"],
  "Лирика": ["love songs", "ballads"],
  "Дворовая": ["russian", "folk"],
  "Инструментал": ["instrumental"],
  "Другое": ["music"],
};
async function externalFetch(url: string, headers: Record<string, string> = {}, timeoutMs = 8000): Promise<Response> {
  return await fetch(url, {
    headers: { "User-Agent": "TrackBox/2.1 (Android music player)", Accept: "application/json", ...headers },
    signal: AbortSignal.timeout(timeoutMs),
    redirect: "follow",
  });
}
async function searchAudius(query: string) {
  if (!query) return [];
  const url = "https://discoveryprovider.audius.co/v1/tracks/search?query=" + encodeURIComponent(query) + "&limit=15";
  const r = await externalFetch(url);
  if (!r.ok) throw new Error("Audius HTTP " + r.status);
  const json = await r.json();
  return (Array.isArray(json?.data) ? json.data : []).map((t: Record<string, unknown>) => {
    const id = String(t.id ?? "");
    if (!id) return null;
    return {
      id: "audius:" + id, provider: "Audius",
      title: String(t.title ?? "Без названия"),
      artist: String((t.user as Record<string, unknown> | undefined)?.name ?? "Неизвестный исполнитель"),
      streamUrl: "https://discoveryprovider.audius.co/v1/tracks/" + encodeURIComponent(id) + "/stream",
      coverUrl: String((t.artwork as Record<string, unknown> | undefined)?.["150x150"] ?? (t.artwork as Record<string, unknown> | undefined)?.["480x480"] ?? ""),
      durationMs: Number(t.duration ?? 0) * 1000,
      downloadAllowed: false,
      license: String(t.license ?? ""),
      live: false,
    };
  }).filter(Boolean);
}
async function searchArchive(query: string) {
  if (!query) return [];
  const q = "mediatype:audio AND (" + query.replace(/[\\+\-!(){}\[\]^"~*?:\\/]/g, " ").trim().split(/\s+/).map(x => "title:" + x + " OR creator:" + x).join(" AND ") + ")";
  const searchUrl = "https://archive.org/advancedsearch.php?q=" + encodeURIComponent(q) + "&fl[]=identifier,title,creator&rows=8&page=1&output=json";
  const sr = await externalFetch(searchUrl);
  if (!sr.ok) throw new Error("Archive.org search HTTP " + sr.status);
  const found = await sr.json();
  const docs = Array.isArray(found?.response?.docs) ? found.response.docs : [];
  const results = await Promise.all(docs.slice(0, 6).map(async (doc: Record<string, unknown>) => {
    const identifier = String(doc.identifier ?? "");
    if (!identifier || !/^[a-zA-Z0-9._-]+$/.test(identifier)) return null;
    try {
      const mr = await externalFetch("https://archive.org/metadata/" + encodeURIComponent(identifier));
      if (!mr.ok) return null;
      const metadata = await mr.json();
      const files = Array.isArray(metadata?.files) ? metadata.files : [];
      const audio = files.find((f: Record<string, unknown>) =>
        typeof f.name === "string" && !String(f.name).includes("__ia_thumb") &&
        /\.(mp3|m4a|ogg|flac|wav)$/i.test(String(f.name)) &&
        !String(f.name).includes("_meta"));
      if (!audio) return null;
      const name = String(audio.name);
      const meta = metadata?.metadata ?? {};
      const rights = String(meta.licenseurl ?? meta.rights ?? "");
      const allowed = /creativecommons\.org\/publicdomain|creativecommons\.org\/licenses\/zero|\bcc0\b|public domain/i.test(rights);
      return {
        id: "archive:" + identifier + ":" + name, provider: "Internet Archive",
        title: String(doc.title ?? name), artist: Array.isArray(doc.creator) ? doc.creator.join(", ") : String(doc.creator ?? "Internet Archive"),
        streamUrl: "https://archive.org/download/" + encodeURIComponent(identifier) + "/" + name.split("/").map(encodeURIComponent).join("/"),
        coverUrl: "https://archive.org/services/img/" + encodeURIComponent(identifier),
        durationMs: 0, downloadAllowed: allowed, license: rights, live: false,
      };
    } catch { return null; }
  }));
  return results.filter(Boolean);
}
async function searchRadio(genre: string) {
  const curatedPromise = rest(
    "/rest/v1/radio_stations?select=id,station_uuid,name,genre,stream_url,homepage,favicon,country,codec,bitrate,hls,votes,clickcount,source&genre=eq." +
      encodeURIComponent(genre) + "&is_active=eq.true&lastcheckok=eq.true&order=votes.desc"
  ).then((rows: Record<string, unknown>[]) =>
    (Array.isArray(rows) ? rows : []).map(s => ({
      id: "radio:curated:" + String(s.id ?? s.station_uuid ?? ""),
      provider: "TrackBox • Radio Browser",
      title: String(s.name ?? "Радиостанция"),
      artist: String(s.country ?? "Интернет-радио"),
      streamUrl: String(s.stream_url ?? ""),
      coverUrl: String(s.favicon ?? ""),
      durationMs: 0,
      downloadAllowed: false,
      license: "",
      live: true,
      hls: Boolean(s.hls),
      codec: String(s.codec ?? ""),
      bitrate: Number(s.bitrate ?? 0),
    })).filter(s => s.streamUrl.startsWith("https://"))
  );

  const tags = RADIO_TAGS[genre] ?? [];
  const attempts = tags.slice(0, 3).map(async tag => {
    const url = "https://de1.api.radio-browser.info/json/stations/search?tag=" +
      encodeURIComponent(tag) + "&language=Russian&hidebroken=true&is_https=true&limit=8&order=clickcount&reverse=true";
    const r = await externalFetch(url, { "User-Agent": "TrackBox/2.1 (Android music player)" });
    if (!r.ok) throw new Error("Radio Browser HTTP " + r.status);
    const stations = await r.json();
    return (Array.isArray(stations) ? stations : []).filter((s: Record<string, unknown>) =>
      s.lastcheckok === true || s.lastcheckok === 1 || s.lastcheckok === "1"
    ).map((s: Record<string, unknown>) => ({
      id: "radio:" + String(s.stationuuid ?? ""),
      provider: "Radio Browser",
      title: String(s.name ?? "Радиостанция"),
      artist: String(s.country ?? "Интернет-радио"),
      streamUrl: String(s.url_resolved ?? s.url ?? ""),
      coverUrl: String(s.favicon ?? ""),
      durationMs: 0,
      downloadAllowed: false,
      license: "",
      live: true,
      hls: Boolean(s.hls),
      codec: String(s.codec ?? ""),
      bitrate: Number(s.bitrate ?? 0),
    })).filter((s: Record<string, unknown>) => String(s.streamUrl).startsWith("https://"));
  });
  const [curated, ...results] = await Promise.allSettled([curatedPromise, ...attempts]);
  const curatedRows = curated.status === "fulfilled" ? curated.value : [];
  const discovered = results.flatMap(x => x.status === "fulfilled" ? x.value : []);
  return [...curatedRows, ...discovered]
    .filter((s, i, a) => a.findIndex(v => v.id === s.id) === i)
    .slice(0, 20);
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  const requestId = crypto.randomUUID();
  let action = "unknown";
  try {
    if (!SERVICE_KEY || !PUBLISHABLE_KEY) return response({ error: "Сервер не настроен: отсутствует API key" }, 503);
    if (req.headers.get("apikey") !== PUBLISHABLE_KEY) return response({ error: "Недействительный ключ приложения" }, 401);
    if (req.method !== "POST") return response({ error: "Используй POST" }, 405);
    const input = await req.json();
    action = String(input.action ?? "");
    console.log("[trackbox-api] request", JSON.stringify({ requestId, action, method: req.method }));

    if (action === "register") {
      const performer = String(input.performerName ?? "").trim();
      const nickname = String(input.nickname ?? "").trim().toLowerCase();
      const password = String(input.password ?? "");
      if (performer.length < 1 || performer.length > 80 || !/^[\p{L}\p{N}_.-]{3,30}$/u.test(nickname) || password.length < 8 || password.length > 128)
        return response({ error: "Проверь имя, псевдоним (3–30 символов: буквы, цифры, . _ -) и пароль (не менее 8 символов)" }, 400);
      const salt = crypto.getRandomValues(new Uint8Array(16));
      const hash = "pbkdf2_sha256$310000$" + hex(salt) + "$" + await passwordHash(password, salt);
      const artist = await rest("/rest/v1/rpc/trackbox_register_artist", { method: "POST", body: JSON.stringify({ p_performer: performer, p_nickname: nickname, p_password_hash: hash }) });
      const session = await issueSession(artist.id);
      return response({ artist, session });
    }

    if (action === "login") {
      const nickname = String(input.nickname ?? "").trim().toLowerCase();
      const password = String(input.password ?? "");
      const allowed = await rest("/rest/v1/rpc/trackbox_check_login_limit", { method: "POST", body: JSON.stringify({ p_nickname: nickname }) });
      if (!allowed) return response({ error: "Слишком много попыток. Попробуй войти через 15 минут." }, 429);
      const credentials = await rest("/rest/v1/rpc/trackbox_get_credentials", { method: "POST", body: JSON.stringify({ p_nickname: nickname }) });
      if (!credentials) return response({ error: "Неверный псевдоним или пароль" }, 401);
      const [scheme, iterations, saltHex, stored] = String(credentials.password_hash).split("$");
      if (scheme !== "pbkdf2_sha256" || iterations !== "310000" || !saltHex || !stored) return response({ error: "Не удалось проверить пароль" }, 500);
      const actual = await passwordHash(password, unhex(saltHex));
      if (!constantTimeEqual(actual, stored)) return response({ error: "Неверный псевдоним или пароль" }, 401);
      await rest("/rest/v1/rpc/trackbox_reset_login_limit", { method: "POST", body: JSON.stringify({ p_nickname: nickname }) });
      const session = await issueSession(credentials.id);
      return response({ artist: { id: credentials.id, performer_name: credentials.performer_name, nickname: credentials.nickname }, session });
    }

    if (action === "catalog") {
      const [songs, albums] = await Promise.all([
        rest("/rest/v1/songs?select=id,artist_id,album_id,title,lyrics,is_reupload,original_author,audio_path,cover_path,genre,created_at,artists(performer_name,nickname,avatar_path)&is_published=eq.true&order=created_at.desc"),
        rest("/rest/v1/albums?select=id,artist_id,title,cover_path,genre,created_at,artists(performer_name,nickname,avatar_path)&is_published=eq.true&order=created_at.desc"),
      ]);
      return response({ songs, albums });
    }


    if (action === "external_search") {
      const query = String(input.query ?? "").trim().slice(0, 120);
      const genre = String(input.genre ?? "").trim();
      if (!query && !genre) return response({ tracks: [], stations: [] });
      const requests = await Promise.allSettled([
        searchAudius(query || genre),
        searchArchive(query || genre),
        genre ? searchRadio(genre) : Promise.resolve([]),
      ]);
      const tracks = requests.slice(0, 2).flatMap(x => x.status === "fulfilled" ? x.value : []);
      const stations = requests[2].status === "fulfilled" ? requests[2].value : [];
      return response({
        tracks: tracks.slice(0, 24),
        stations,
        sourceErrors: requests.map((x, i) => x.status === "rejected" ? ["Audius", "Archive.org", "Radio Browser"][i] : null).filter(Boolean),
      });
    }

    const artist = await requireArtist(req);
    if (action === "artist_profile") {
      const rows = await rest("/rest/v1/artists?select=id,performer_name,nickname,avatar_path&id=eq." + encodeURIComponent(artist.id));
      if (!Array.isArray(rows) || rows.length === 0) return response({ error: "Профиль исполнителя не найден" }, 404);
      return response({ artist: rows[0] });
    }
    if (action === "create_avatar_upload") {
      const path = "avatars/" + artist.id + "/" + crypto.randomUUID() + "-avatar.jpg";
      const { data, error } = await supabase.storage.from("covers").createSignedUploadUrl(path, { upsert: false });
      if (error) throw new Error("Storage createSignedUploadUrl (covers/avatars): " + error.message);
      const token = String(data.token ?? "");
      if (!token) throw new Error("Storage не вернул токен загрузки аватарки");
      const encodedPath = path.split("/").map(part => encodeURIComponent(part)).join("/");
      const uploadUrl = URL.replace(/\/+$/, "") + "/storage/v1/object/upload/sign/covers/" + encodedPath + "?token=" + encodeURIComponent(token);
      return response({ path, token, uploadUrl, contentType: "image/jpeg" });
    }
    if (action === "set_avatar") {
      const path = String(input.avatarPath ?? "");
      if (!path.startsWith("avatars/" + artist.id + "/") || path.split("/").some(part => !part || part === "." || part === "..")) {
        return response({ error: "Некорректный путь аватарки" }, 400);
      }
      const oldRows = await rest("/rest/v1/artists?select=avatar_path&id=eq." + encodeURIComponent(artist.id));
      await rest("/rest/v1/artists?id=eq." + encodeURIComponent(artist.id), {
        method: "PATCH",
        headers: { Prefer: "return=representation" },
        body: JSON.stringify({ avatar_path: path })
      });
      const previous = Array.isArray(oldRows) ? String(oldRows[0]?.avatar_path ?? "") : "";
      if (previous.startsWith("avatars/" + artist.id + "/") && previous !== path) {
        try { await removeStorageObjects("covers", [previous]); } catch (e) {
          console.warn("[trackbox-api] old avatar cleanup failed", String(e));
        }
      }
      return response({ ok: true, avatar_path: path });
    }
    if (action === "logout") {
      const token = req.headers.get("x-trackbox-session")!;
      await rest("/rest/v1/rpc/trackbox_delete_session", { method: "POST", body: JSON.stringify({ p_token_hash: await sha256(token) }) });
      return response({ ok: true });
    }
    if (action === "my_publications") {
      const [songs, albums] = await Promise.all([
        rest("/rest/v1/songs?select=id,title,cover_path,album_id,genre,created_at&artist_id=eq." + encodeURIComponent(artist.id) + "&is_published=eq.true&album_id=is.null&order=created_at.desc"),
        rest("/rest/v1/albums?select=id,title,cover_path,genre,created_at&artist_id=eq." + encodeURIComponent(artist.id) + "&is_published=eq.true&order=created_at.desc"),
      ]);
      return response({ songs, albums });
    }
    if (action === "update_publication_genre") {
      const id = String(input.id ?? "");
      const isAlbum = Boolean(input.isAlbum);
      const genre = normalizeGenre(input.genre);
      if (!/^[0-9a-f-]{36}$/i.test(id)) return response({ error: "Некорректный ID публикации" }, 400);
      if (isAlbum) {
        const owned = await rest("/rest/v1/albums?select=id&id=eq." + encodeURIComponent(id) +
          "&artist_id=eq." + encodeURIComponent(artist.id) + "&is_published=eq.true");
        if (!Array.isArray(owned) || owned.length === 0) return response({ error: "Альбом не найден или принадлежит другому исполнителю" }, 404);
        await rest("/rest/v1/albums?id=eq." + encodeURIComponent(id) + "&artist_id=eq." + encodeURIComponent(artist.id), {
          method: "PATCH", headers: { Prefer: "return=minimal" }, body: JSON.stringify({ genre })
        });
        await rest("/rest/v1/songs?album_id=eq." + encodeURIComponent(id) + "&artist_id=eq." + encodeURIComponent(artist.id), {
          method: "PATCH", headers: { Prefer: "return=minimal" }, body: JSON.stringify({ genre })
        });
      } else {
        const owned = await rest("/rest/v1/songs?select=id&id=eq." + encodeURIComponent(id) +
          "&artist_id=eq." + encodeURIComponent(artist.id) + "&is_published=eq.true&album_id=is.null");
        if (!Array.isArray(owned) || owned.length === 0) return response({ error: "Песня не найдена или принадлежит другому исполнителю" }, 404);
        await rest("/rest/v1/songs?id=eq." + encodeURIComponent(id) + "&artist_id=eq." + encodeURIComponent(artist.id), {
          method: "PATCH", headers: { Prefer: "return=minimal" }, body: JSON.stringify({ genre })
        });
      }
      return response({ ok: true, genre });
    }
    if (action === "album_cover_editor") {
      const albumId = String(input.albumId ?? "");
      if (!/^[0-9a-f-]{36}$/i.test(albumId)) return response({ error: "Некорректный ID альбома" }, 400);
      const albums = await rest("/rest/v1/albums?select=id,title,cover_path&id=eq." + encodeURIComponent(albumId) +
        "&artist_id=eq." + encodeURIComponent(artist.id) + "&is_published=eq.true");
      if (!Array.isArray(albums) || albums.length === 0) return response({ error: "Альбом не найден или принадлежит другому исполнителю" }, 404);
      const tracks = await rest("/rest/v1/songs?select=id,title,cover_path,created_at&album_id=eq." +
        encodeURIComponent(albumId) + "&artist_id=eq." + encodeURIComponent(artist.id) +
        "&is_published=eq.true&order=created_at.asc");
      return response({ album: albums[0], tracks: tracks ?? [] });
    }
    if (action === "update_album_covers") {
      const albumId = String(input.albumId ?? "");
      const trackCovers = Array.isArray(input.trackCovers) ? input.trackCovers : [];
      if (!/^[0-9a-f-]{36}$/i.test(albumId)) return response({ error: "Некорректный ID альбома" }, 400);
      if (trackCovers.length < 1 || trackCovers.length > 40) return response({ error: "Выбери от 1 до 40 обложек" }, 400);
      const albums = await rest("/rest/v1/albums?select=id&id=eq." + encodeURIComponent(albumId) +
        "&artist_id=eq." + encodeURIComponent(artist.id) + "&is_published=eq.true");
      if (!Array.isArray(albums) || albums.length === 0) return response({ error: "Альбом не найден или принадлежит другому исполнителю" }, 404);
      const seen = new Set<string>();
      const updates = trackCovers.map((item: Record<string, unknown>) => {
        const songId = String(item.songId ?? "");
        const coverPath = String(item.coverPath ?? "");
        if (!/^[0-9a-f-]{36}$/i.test(songId) || seen.has(songId)) throw new Error("Некорректный или повторяющийся ID трека");
        seen.add(songId);
        if (!coverPath.startsWith(artist.id + "/") ||
            coverPath.split("/").some(part => !part || part === "." || part === "..")) {
          throw new Error("Некорректный путь обложки трека");
        }
        return { songId, coverPath };
      });
      const idsFilter = updates.map(item => item.songId).join(",");
      const ownedTracks = await rest("/rest/v1/songs?select=id&id=in.(" + idsFilter + ")&album_id=eq." +
        encodeURIComponent(albumId) + "&artist_id=eq." + encodeURIComponent(artist.id) + "&is_published=eq.true");
      if (!Array.isArray(ownedTracks) || ownedTracks.length !== updates.length) {
        return response({ error: "Один или несколько треков не принадлежат этому альбому" }, 403);
      }
      for (const update of updates) {
        await rest("/rest/v1/songs?id=eq." + encodeURIComponent(update.songId) +
          "&album_id=eq." + encodeURIComponent(albumId) + "&artist_id=eq." + encodeURIComponent(artist.id), {
          method: "PATCH",
          headers: { Prefer: "return=minimal" },
          body: JSON.stringify({ cover_path: update.coverPath })
        });
      }
      console.log("[trackbox-api] album covers updated", JSON.stringify({ requestId, albumId, artistId: artist.id, trackCount: updates.length }));
      return response({ ok: true, updatedTracks: updates.length });
    }
    if (action === "delete_song") {
      const id = String(input.id ?? "");
      if (!/^[0-9a-f-]{36}$/i.test(id)) return response({ error: "Некорректный ID песни" }, 400);
      const rows = await rest("/rest/v1/songs?select=id,artist_id,audio_path,cover_path&id=eq." + encodeURIComponent(id) + "&artist_id=eq." + encodeURIComponent(artist.id));
      if (!Array.isArray(rows) || rows.length === 0) return response({ error: "Песня не найдена или принадлежит другому исполнителю" }, 404);
      const row = rows[0];
      await rest("/rest/v1/songs?id=eq." + encodeURIComponent(id) + "&artist_id=eq." + encodeURIComponent(artist.id), { method: "DELETE" });
      let cleanupWarning: string | null = null;
      try {
        await removeStorageObjects("tracks", [String(row.audio_path ?? "")].filter(path => path.startsWith(artist.id + "/")));
        await removeStorageObjects("covers", [String(row.cover_path ?? "")].filter(path => path.startsWith(artist.id + "/")));
      } catch (e) { cleanupWarning = e instanceof Error ? e.message : "Не удалось удалить все файлы Storage"; }
      return response({ ok: true, cleanupWarning });
    }
    if (action === "delete_album") {
      const id = String(input.id ?? "");
      if (!/^[0-9a-f-]{36}$/i.test(id)) return response({ error: "Некорректный ID альбома" }, 400);
      const albums = await rest("/rest/v1/albums?select=id,artist_id,cover_path&id=eq." + encodeURIComponent(id) + "&artist_id=eq." + encodeURIComponent(artist.id));
      if (!Array.isArray(albums) || albums.length === 0) return response({ error: "Альбом не найден или принадлежит другому исполнителю" }, 404);
      const tracks = await rest("/rest/v1/songs?select=id,audio_path,cover_path&album_id=eq." + encodeURIComponent(id) + "&artist_id=eq." + encodeURIComponent(artist.id));
      await rest("/rest/v1/songs?album_id=eq." + encodeURIComponent(id) + "&artist_id=eq." + encodeURIComponent(artist.id), { method: "DELETE" });
      await rest("/rest/v1/albums?id=eq." + encodeURIComponent(id) + "&artist_id=eq." + encodeURIComponent(artist.id), { method: "DELETE" });
      let cleanupWarning: string | null = null;
      try {
        await removeStorageObjects("tracks", (tracks ?? []).map((row: Record<string, unknown>) => String(row.audio_path ?? "")).filter(path => path.startsWith(artist.id + "/")));
        await removeStorageObjects("covers", [String(albums[0].cover_path ?? ""), ...(tracks ?? []).map((row: Record<string, unknown>) => String(row.cover_path ?? ""))].filter(path => path.startsWith(artist.id + "/")));
      } catch (e) { cleanupWarning = e instanceof Error ? e.message : "Не удалось удалить все файлы Storage"; }
      return response({ ok: true, deletedTracks: (tracks ?? []).length, cleanupWarning });
    }
    if (action === "create_upload") {
      const bucket = input.bucket === "covers" ? "covers" : input.bucket === "tracks" ? "tracks" : null;
      if (!bucket) return response({ error: "Неизвестный тип файла" }, 400);
      const name = String(input.filename ?? "file");
      const mime = String(input.contentType ?? "application/octet-stream");
      if (name.length > 160 || mime.length > 100) return response({ error: "Слишком длинное имя файла" }, 400);
      const signed = await signedUpload(bucket, artist.id, name, mime);
      console.log("[trackbox-api] signed upload created", JSON.stringify({ requestId, action, bucket, path: signed.path }));
      return response(signed);
    }
    if (action === "publish_song") {
      const title = String(input.title ?? "").trim();
      const audioPath = String(input.audioPath ?? "");
      if (!title || title.length > 120 || !audioPath.startsWith(artist.id + "/") || (Boolean(input.isReupload) && !String(input.originalAuthor ?? "").trim())) return response({ error: "Некорректные данные песни или не указан оригинальный автор" }, 400);
      const coverPath = input.coverPath ? String(input.coverPath) : null;
      const genre = normalizeGenre(input.genre);
      if (coverPath && !coverPath.startsWith(artist.id + "/")) return response({ error: "Некорректная обложка" }, 400);
      const row = await rest("/rest/v1/songs", { method: "POST", headers: { Prefer: "return=representation" }, body: JSON.stringify({
        artist_id: artist.id, title, lyrics: String(input.lyrics ?? "").slice(0, 12000) || null,
        is_reupload: Boolean(input.isReupload), original_author: String(input.originalAuthor ?? "").slice(0, 120) || null,
        audio_path: audioPath, cover_path: coverPath, genre, is_published: true,
      }) });
      console.log("[trackbox-api] song published", JSON.stringify({ requestId, songId: row[0]?.id, artistId: artist.id }));
      return response(row[0]);
    }
    if (action === "publish_album") {
      const title = String(input.title ?? "").trim();
      const coverPath = input.coverPath ? String(input.coverPath) : null;
      const genre = normalizeGenre(input.genre);
      const tracks = Array.isArray(input.tracks) ? input.tracks : [];
      if (!title || title.length > 120 || tracks.length < 1 || tracks.length > 40) {
        return response({ error: "Проверь название и количество треков (1–40)" }, 400);
      }
      if (coverPath && !coverPath.startsWith(artist.id + "/")) return response({ error: "Некорректная обложка" }, 400);
      for (const t of tracks) {
        const trackCover = t.coverPath ? String(t.coverPath) : "";
        if (!String(t.audioPath ?? "").startsWith(artist.id + "/") ||
            (trackCover && (!trackCover.startsWith(artist.id + "/") || trackCover.split("/").some((part: string) => !part || part === "." || part === ".."))) ||
            !String(t.title ?? "").trim() ||
            (Boolean(t.isReupload) && !String(t.originalAuthor ?? "").trim())) {
          return response({ error: "Некорректный трек альбома или не указан оригинальный автор" }, 400);
        }
      }
      const album = await rest("/rest/v1/rpc/trackbox_publish_album", {
        method: "POST",
        body: JSON.stringify({
          p_artist_id: artist.id,
          p_title: title,
          p_cover_path: coverPath,
          p_tracks: tracks
        })
      });
      await rest("/rest/v1/albums?id=eq." + encodeURIComponent(String(album.id)) + "&artist_id=eq." + encodeURIComponent(artist.id), {
        method: "PATCH", headers: { Prefer: "return=minimal" }, body: JSON.stringify({ genre })
      });
      await rest("/rest/v1/songs?album_id=eq." + encodeURIComponent(String(album.id)) + "&artist_id=eq." + encodeURIComponent(artist.id), {
        method: "PATCH", headers: { Prefer: "return=minimal" }, body: JSON.stringify({ genre })
      });
      console.log("[trackbox-api] album published", JSON.stringify({
        requestId, albumId: album?.id, artistId: artist.id, trackCount: tracks.length
      }));
      return response(album);
    }
    return response({ error: "Неизвестная команда" }, 400);
  } catch (e) {
    const message = e instanceof Error ? e.message : String(e ?? "Внутренняя ошибка");
    const status = /Сессия|Требуется вход/.test(message) ? 401
      : /duplicate key|unique constraint/i.test(message) ? 409
      : e instanceof SyntaxError || /Выбран неизвестный жанр/.test(message) ? 400
      : /Supabase REST HTTP|Storage HTTP|Не удалось создать ссылку загрузки/i.test(message) ? 502
      : 500;
    console.error("[trackbox-api] request failed", JSON.stringify({
      requestId, action, status, message,
      stack: e instanceof Error ? e.stack : undefined
    }));
    return response({ error: status === 409 ? "Этот псевдоним уже занят" : message, requestId }, status);
  }
});