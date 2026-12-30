const max = 256 * 1024
const hour = 3600000, day = 24 * hour
const alphabet = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
const encoder = new TextEncoder()
const digest = s => crypto.subtle.digest("SHA-256", encoder.encode(s))

function reply(body, status = 200) {
  return new Response(body, { status, headers: {
    "Content-Type": "text/plain; charset=utf-8",
    "X-Content-Type-Options": "nosniff",
    "Cache-Control": "no-store"
  } })
}

async function read(stream, limit) {
  const bytes = new Uint8Array(limit)
  let n = 0
  for await (const chunk of stream) {
    if (chunk.length > limit - n) throw new RangeError()
    bytes.set(chunk, n)
    n += chunk.length
  }
  return bytes.subarray(0, n)
}

async function receive(req, db, secret) {
  const length = req.headers.get("Content-Length")
  if (!length || !/^\d+$/.test(length)) return reply("length required", 411)
  if (+length > max) return reply("too large", 413)
  if (!+length || !req.body) return reply("empty", 400)
  const type = (req.headers.get("Content-Type") || "text/plain").split(";")[0].toLowerCase()
  const encoding = req.headers.get("Content-Encoding") || "identity"
  if (!["text/plain", "application/gzip"].includes(type) || !["gzip", "identity"].includes(encoding))
    return reply("expected text or gzip", 415)
  let text, bytes
  try {
    bytes = await read(req.body, +length)
    if (bytes.length !== +length) return reply("wrong length", 400)
    if (type === "application/gzip" || encoding === "gzip")
      bytes = await read(new Response(bytes).body.pipeThrough(new DecompressionStream("gzip")), max)
    text = new TextDecoder("utf-8", { fatal: true, ignoreBOM: true }).decode(bytes)
    if (!text.trim() || /[\p{Cc}\p{Cf}]/u.test(text.replace(/[\t\r\n]/g, ""))) return reply("invalid text", 400)
  } catch (e) {
    return e instanceof RangeError ? reply("too large", 413) : reply("invalid body", 400)
  }

  const now = Date.now()
  const until = now - now % hour + hour, midnight = now - now % day + day
  const key = await crypto.subtle.importKey("raw", encoder.encode(secret), { name: "HMAC", hash: "SHA-256" }, false, ["sign"])
  const hash = await crypto.subtle.sign("HMAC", key, encoder.encode(until + ":" + req.headers.get("CF-Connecting-IP")))
  const sender = btoa(String.fromCharCode(...new Uint8Array(hash)))
  const chars = Array.from(crypto.getRandomValues(new Uint8Array(6)), b => alphabet[b % 32])
  chars.splice(3, 0, "-")
  const code = chars.join("")
  const count = (id, expires) => db.prepare(`INSERT INTO quota
    SELECT ?, ?, 1 WHERE EXISTS (SELECT 1 FROM reports WHERE code = ?)
    ON CONFLICT(id) DO UPDATE SET n = n + 1`).bind(id, expires, code)
  const [saved] = await db.batch([
    db.prepare(`INSERT INTO reports SELECT ?, ?, ?, ?
      WHERE NOT EXISTS (SELECT 1 FROM quota WHERE id = ? AND n >= 3)
        AND NOT EXISTS (SELECT 1 FROM quota WHERE id = ? AND n >= 40)`)
      .bind(code, now, bytes.length, text, sender, String(midnight)),
    count(sender, until), count(String(midnight), midnight)
  ])
  return saved.meta.changes ? reply(code, 201) : reply("try later", 429)
}

async function handle(req, { DB, TOKEN }) {
  const { pathname, search } = new URL(req.url)
  const code = pathname.slice(1)
  if (search || (code && !/^[2-9A-HJ-NP-Z]{3}-[2-9A-HJ-NP-Z]{3}$/.test(code))) return reply("not found", 404)
  if (!TOKEN) return reply("not configured", 503)
  if (req.method === "POST" && !code) return receive(req, DB, TOKEN)
  if (req.method !== "GET" && !(code && req.method === "DELETE")) return reply("method refused", 405)
  if (!crypto.subtle.timingSafeEqual(await digest(req.headers.get("Authorization") || ""), await digest("Bearer " + TOKEN)))
    return reply("unauthorized", 401)

  const cutoff = Date.now() - 30 * day
  if (code) {
    const sql = req.method === "GET" ? "SELECT body FROM" : "DELETE FROM"
    const row = await DB.prepare(sql + " reports WHERE code = ? AND time > ?" +
      (req.method === "GET" ? "" : " RETURNING 'deleted' AS body")).bind(code, cutoff).first()
    return row ? reply(row.body) : reply("not found", 404)
  }
  const { results } = await DB.prepare(`SELECT code, time, size, substr(body,1,160) AS start FROM reports
    WHERE time > ? ORDER BY time DESC, rowid DESC LIMIT 50`).bind(cutoff).all()
  return reply(results.map(({ code, time, size, start }) => {
    const first = start.split(/[\r\n]/, 1)[0].replaceAll("\t", " ")
    const [, version, platform] = /^blud ([\d.]+) (android|linux)$/.exec(first) || ["", "-", "-"]
    return [code, new Date(time).toISOString(), version, platform, size, first].join("\t") + "\n"
  }).join(""))
}

export default {
  async fetch(req, env) {
    try { return await handle(req, env) }
    catch { return reply("unavailable", 503) }
  },
  async scheduled(event, { DB }) {
    await DB.batch([
      DB.prepare("DELETE FROM quota WHERE expires <= ?").bind(event.scheduledTime),
      DB.prepare("DELETE FROM reports WHERE time <= ?").bind(event.scheduledTime - 30 * day)
    ])
  }
}
