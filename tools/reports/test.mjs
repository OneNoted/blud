import assert from "node:assert/strict"
import { DatabaseSync } from "node:sqlite"
import { timingSafeEqual } from "node:crypto"
import { gzipSync } from "node:zlib"
import { createServer } from "node:http"
import { execFile } from "node:child_process"
import { promisify } from "node:util"
import worker from "./worker.js"

crypto.subtle.timingSafeEqual = timingSafeEqual
const sql = new DatabaseSync(":memory:")
sql.exec(`CREATE TABLE reports(code TEXT PRIMARY KEY, time INTEGER, size INTEGER, body TEXT);
CREATE INDEX newest ON reports(time);
CREATE TABLE quota(id TEXT PRIMARY KEY, expires INTEGER, n INTEGER);`)
const DB = {
  prepare(query) {
    const stmt = sql.prepare(query)
    return { bind: (...args) => ({
      first: () => stmt.get(...args),
      all: () => ({ results: stmt.all(...args) }),
      run: () => ({ meta: stmt.run(...args) })
    }) }
  },
  batch(items) {
    sql.exec("BEGIN")
    try {
      const results = items.map(i => i.run())
      sql.exec("COMMIT")
      return results
    } catch (e) {
      sql.exec("ROLLBACK")
      throw e
    }
  }
}

const env = { DB, TOKEN: "local-only" }
const auth = { Authorization: "Bearer " + env.TOKEN }
const ip = "192.0.2.77"
const max = 256 * 1024
let now = Date.UTC(2026, 11, 1)
Date.now = () => now
async function request(method, path, status, headers = {}, body) {
  const res = await worker.fetch(new Request("http://localhost/" + path, { method, headers, body }), env)
  assert.equal(res.headers.get("X-Content-Type-Options"), "nosniff")
  assert.match(res.headers.get("Content-Type"), /^text\/plain/)
  assert.equal(res.status, status)
  return res.text()
}
const post = (body, status, headers = {}) => request("POST", "", status, {
  "Content-Length": Buffer.byteLength(body), "CF-Connecting-IP": ip, ...headers
}, body)
const tooBig = { url: "http://localhost/", method: "POST", headers: new Headers({ "Content-Length": max + 1 }),
  get body() { throw Error("read before checking length") } }
assert.equal((await worker.fetch(tooBig, env)).status, 413)
assert.equal((await worker.fetch(new Request("http://localhost/"), { DB })).status, 503)
assert.equal((await worker.fetch(new Request("http://localhost/", { headers: auth }), { TOKEN: env.TOKEN })).status, 503)
await request("POST", "", 411, {}, "a")
await post("a", 413, { "Content-Length": max + 1 })
await post("abc", 413, { "Content-Length": 1 })
await post(gzipSync("x".repeat(max + 1)), 413, { "Content-Encoding": "gzip" })
await post("bad", 400, { "Content-Encoding": "gzip" })
await post("bad", 415, { "Content-Type": "application/json" })
await post("bad", 415, { "Content-Encoding": "br" })
await post("", 400)
await post("a", 400, { "Content-Length": 2 })
await post("  ", 400)
await post("\x1b[2J", 400)
await post(Buffer.of(255), 400)
await request("GET", "bad", 404, auth)
await request("GET", "?q=a", 404, auth)
await request("PUT", "", 405)
await request("GET", "ABC-234/more", 404, auth)
await request("PATCH", "ABC-234", 405, auth)
await request("DELETE", "", 405)
await request("POST", "ABC-234", 405)
const text = "blud 0.41.2 android\n<script>hi</script>\n"
const code = await post(text, 201)
assert.match(code, /^[2-9A-HJ-NP-Z]{3}-[2-9A-HJ-NP-Z]{3}$/)
for (const [method, path] of [["GET", ""], ["GET", code], ["DELETE", code]]) {
  for (const headers of [{}, { Authorization: "Bearer local-onlx" }, { Authorization: "Bearer abc" }])
    await request(method, path, 401, headers)
}
assert.equal(await request("GET", code, 200, auth), text)
const large = "blud 0.41.2 linux\n".padEnd(max, "x")
const other = await post(gzipSync(large), 201, { "Content-Type": "application/gzip" })
assert.equal(await request("GET", other, 200, auth), large)
assert.equal(await request("GET", "", 200, auth),
  other + "\t2026-12-01T00:00:00.000Z\t0.41.2\tlinux\t262144\tblud 0.41.2 linux\n" +
  code + "\t2026-12-01T00:00:00.000Z\t0.41.2\tandroid\t" + text.length + "\tblud 0.41.2 android\n")
const server = createServer(async (req, res) => {
  const reply = await worker.fetch(new Request("http://localhost" + req.url, req), env)
  res.writeHead(reply.status, Object.fromEntries(reply.headers))
  res.end(await reply.text())
})
await new Promise(resolve => server.listen(0, "127.0.0.1", resolve))
const cli = async (...args) => (await promisify(execFile)(new URL("../reports.sh", import.meta.url).pathname, args, {
  env: { PATH: process.env.PATH, BLUD_REPORTS_URL: "http://127.0.0.1:" + server.address().port, BLUD_REPORTS_TOKEN: env.TOKEN }
})).stdout
try {
  assert.equal(await cli("list"), await request("GET", "", 200, auth))
  assert.equal(await cli("read", code.toLowerCase()), text)
  assert.equal(await cli("delete", code), "deleted")
  await request("GET", code, 404, auth)
  await request("DELETE", code, 404, auth)
} finally { server.close() }

await post(large, 201)
await post("too many", 429)
const quota = () => sql.prepare("SELECT id FROM quota WHERE length(id) = 44").all()
assert.equal(quota().length, 1)
assert.ok(!JSON.stringify(sql.prepare("SELECT * FROM quota").all()).includes(ip))
assert.ok(!JSON.stringify(sql.prepare("SELECT * FROM reports").all()).includes(ip))
const first = quota()[0].id
now += 3600000
await worker.scheduled({ scheduledTime: now }, env)
assert.equal(quota().length, 0)
await post(gzipSync("fresh"), 201, { "Content-Encoding": "gzip" })
assert.notEqual(first, quota()[0].id)
const responses = await Promise.all(Array.from({ length: 40 }, (_, i) =>
  worker.fetch(new Request("http://localhost/", { method: "POST", headers: {
    "Content-Length": 1, "CF-Connecting-IP": "192.0.2." + i }, body: "x" }), env)))
assert.equal(responses.filter(r => r.status === 201).length, 36)
assert.equal(responses.filter(r => r.status === 429).length, 4)
now += 23 * 3600000
await post("another day", 201)
now += 29 * 86400000
await request("GET", other, 404, auth)
assert.ok(!(await request("GET", "", 200, auth)).includes(other))
await worker.scheduled({ scheduledTime: now }, env)
assert.equal(sql.prepare("SELECT count(*) n FROM reports WHERE time <= ?").get(now - 30 * 86400000).n, 0)
assert.equal(sql.prepare("SELECT count(*) n FROM reports").get().n, 38)
console.log("reports and terminal commands passed")
