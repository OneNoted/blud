import { execFileSync, exec, spawn } from "node:child_process";
import crypto from "node:crypto";
import fs from "node:fs";
import net from "node:net";

const USAGE = `usage: node trouble.mjs DRIVE DIRECTORY SECONDS

Runs the drive program against a private T3 server through a proxy that cuts, freezes and slows,
kills the program and restarts the server, then counts what arrived.

T3_PORT     port of the private server
T3_PAIR     command that prints "Token: <pairing code>"; it gets --scope arguments
T3_STOP     command that stops the server
T3_START    command that starts it again and returns when it answers
T3_PROJECT  id of the project new sessions belong to
T3_MODEL    provider and model, as in codex:gpt
T3_ASK      a first message that makes the model ask for approval (optional)
T3_TALK     a message that makes the model write a long answer slowly (optional)`;

const [DRIVE, directory, SECONDS] = process.argv.slice(2);
const { T3_PORT, T3_PAIR, T3_STOP, T3_START, T3_PROJECT, T3_MODEL, T3_ASK, T3_TALK } = process.env;
if (!SECONDS || !T3_PORT || !T3_PAIR || !T3_STOP || !T3_START || !T3_PROJECT || !T3_MODEL) {
  console.error(USAGE);
  process.exit(2);
}

fs.mkdirSync(directory, { recursive: true, mode: 0o700 });
const HOME = fs.mkdtempSync(`${directory}/drive-`);
process.on("exit", () => fs.rmSync(HOME, { recursive: true, force: true }));

const PORT = Number(T3_PORT);
const ORIGIN = `http://127.0.0.1:${PORT}`;
const RIGHTS = "--scope orchestration:read --scope orchestration:operate";
const [instanceId, model] = T3_MODEL.split(":");
const TAG = `trouble ${Date.now().toString(36)}`;

const id = () => crypto.randomUUID();
const sleep = (ms) => new Promise((done) => setTimeout(done, ms));
const chance = (share) => Math.random() < share;
const any = (list) => list[Math.floor(Math.random() * list.length)];
const saved = (lane) => [...written].some(([command, item]) => item.lane === lane && states.has(command));
const run = (command) => new Promise((done) => exec(command, done));

function pairingCode() {
  const said = execFileSync("/bin/bash", ["-c", `${T3_PAIR} ${RIGHTS}`], { stdio: ["ignore", "pipe", "ignore"] });
  return /Token:\s+(\S+)/.exec(said.toString())[1];
}

async function ownToken() {
  const kind = (name) => `urn:${name}`;
  const body = new URLSearchParams({
    grant_type: kind("ietf:params:oauth:grant-type:token-exchange"),
    subject_token: pairingCode(),
    subject_token_type: kind("t3:params:oauth:token-type:environment-bootstrap"),
    requested_token_type: kind("ietf:params:oauth:token-type:access_token"),
  });
  const reply = await fetch(`${ORIGIN}/oauth/token`, { method: "POST", body });
  return (await reply.json()).access_token;
}

class Road {
  constructor(delay, kbps = 0) {
    this.delay = delay;
    this.kbps = kbps;
    this.frozen = false;
    this.pairs = new Set();
  }

  async open() {
    this.server = net.createServer((near) => this.join(near));
    await new Promise((done) => this.server.listen(0, "127.0.0.1", done));
    this.port = this.server.address().port;
    return this;
  }

  join(near) {
    if (this.frozen) return;
    const far = net.connect(PORT, "127.0.0.1");
    const pair = { near, far, dead: false };
    this.pairs.add(pair);
    this.carry(near, far, pair);
    this.carry(far, near, pair);
  }

  carry(from, to, pair) {
    let free = 0;
    let due = 0;
    from.setNoDelay(true);
    from.on("data", (bytes) => {
      if (this.frozen) return;
      const now = performance.now();
      free = Math.max(free, now) + (this.kbps ? (bytes.length * 8) / this.kbps : 0);
      due = Math.max(due, free + this.delay);
      setTimeout(() => {
        if (!this.frozen && !pair.dead && !to.destroyed) to.write(bytes);
      }, due - now);
    });
    from.on("error", () => to.destroy());
    from.on("close", () => {
      this.pairs.delete(pair);
      if (!this.frozen) setTimeout(() => to.destroy(), this.delay + 10);
    });
  }

  cut(bothEnds) {
    for (const pair of this.pairs) {
      pair.dead = true;
      pair.near.resetAndDestroy();
      if (bothEnds) pair.far.destroy();
    }
  }
}

class Desk {
  constructor(token) {
    this.token = token;
    this.asks = new Map();
    this.waits = new Map();
    this.last = 0;
    this.open();
  }

  open() {
    this.socket = new WebSocket(`ws://127.0.0.1:${PORT}/ws?orchestrationProtocol=2`, {
      headers: { Authorization: `Bearer ${this.token}` },
    });
    this.socket.onopen = () => {
      this.list = this.request("orchestration.subscribeShell", { requestCompletionMarker: true, acceptShellDeltas: true });
    };
    this.socket.onmessage = (event) => this.hear(JSON.parse(event.data));
    this.socket.onerror = () => {};
    this.socket.onclose = () => {
      for (const done of this.waits.values()) done(undefined);
      this.waits.clear();
      setTimeout(() => this.open(), 500);
    };
  }

  request(tag, payload) {
    this.last += 1;
    this.socket.send(JSON.stringify({ _tag: "Request", id: String(this.last), tag, payload, headers: [] }));
    return String(this.last);
  }

  hear(message) {
    if (message._tag === "Chunk") {
      this.socket.send(JSON.stringify({ _tag: "Ack", requestId: message.requestId }));
      if (message.requestId === this.list) for (const item of message.values) this.note(item);
    }
    if (message._tag === "Exit") {
      this.waits.get(message.requestId)?.(message.exit._tag === "Success");
      this.waits.delete(message.requestId);
    }
  }

  note(item) {
    const rows = item.snapshot?.threads ?? (item.thread ? [item.thread] : [{ id: item.threadId, ...item.patch }]);
    for (const row of rows) if ("pendingRuntimeRequest" in row) this.asks.set(row.id, row.pendingRuntimeRequest?.id);
  }

  async answer(lane, request) {
    if (this.socket.readyState !== WebSocket.OPEN) return undefined;
    const command = { type: "runtime-request.respond", commandId: id(), threadId: lane, requestId: request, decision: "accept" };
    const ticket = this.request("orchestration.dispatchCommand", command);
    return new Promise((done) => this.waits.set(ticket, done));
  }
}

class Page {
  constructor() {
    this.cursor = 0;
    this.texts = new Map();
    this.pieces = 0;
    this.windows = 0;
    this.misfits = 0;
  }

  put(record) {
    if (record?.id && typeof record.text === "string") this.texts.set(record.id, record.text);
  }

  read(cursor, items) {
    for (const item of items) {
      if (item.kind === "snapshot") {
        this.windows += 1;
        this.texts.clear();
        for (const one of [...item.projection.messages, ...item.projection.turnItems]) this.put(one);
      }
      if (item.kind === "event") this.put(item.event.payload);
      if (item.kind === "text-delta" && !this.append(item)) return false;
    }
    this.cursor = cursor;
    return true;
  }

  append({ id, offset, chunk, mirrorItemId }) {
    const before = this.texts.get(id) ?? "";
    this.pieces += 1;
    if (before.length !== offset) {
      this.misfits += 1;
      this.cursor = 0;
      return false;
    }
    this.texts.set(id, before + chunk);
    if (mirrorItemId) this.texts.set(mirrorItemId, before + chunk);
    return true;
  }
}

const page = new Page();
const seen = { cuts: 0, freezes: 0, moves: 0, kills: 0, restarts: 0, confirmed: 0, takenBack: 0 };
const roads = [await new Road(30).open(), await new Road(110, 1500).open()];
const { privateKey, publicKey } = crypto.generateKeyPairSync("ec", { namedCurve: "P-256" });
const written = new Map();
const states = new Map();
const lanes = [];
const questions = [];
let here = 0;
let network = 0;
let life = 0;
let orders = "";
let quitAt = 0;
let program;

function prepare(environmentId) {
  const { x, y } = publicKey.export({ format: "jwk" });
  const link = `blud://pair?id=${environmentId}&name=test&to=${encodeURIComponent(ORIGIN)}#token=${pairingCode()}`;
  fs.writeFileSync(`${HOME}/invite`, link, { mode: 0o600 });
  fs.writeFileSync(`${HOME}/key`, Buffer.concat([x, y].map((half) => Buffer.from(half, "base64url"))));
}

const order = (text) => fs.appendFileSync(orders, `${text}\n`);

function join() {
  network += 1;
  order(`network ${network} ${roads[here].port} ${here === 0 ? "local" : "mobile"}`);
}

function listen(line) {
  const words = line.split(" ");
  if (words[0] === "sign") {
    const signature = crypto.sign("sha256", Buffer.from(words[2]), privateKey).toString("base64");
    order(`signed ${words[1]} ${signature}`);
  }
  if (words[0] === "session") {
    const items = JSON.parse(line.slice(line.indexOf("[")));
    if (!page.read(Number(words[2]), items)) order(`watch ${words[1]} 0`);
  }
  if (words[0] === "item") note(words[1], words.slice(2).join(" "));
}

function note(command, state) {
  states.set(command, state);
  if (!state.startsWith("held") || state.endsWith("Behind")) return;
  seen.confirmed += 1;
  setTimeout(() => order(`confirm ${command}`), 1000);
}

function takeBack() {
  const open = [...written].filter(([command, item]) => item.messageId && !item.starts && waits(states.get(command) ?? "State.Done"));
  if (open.length === 0) return;
  seen.takenBack += 1;
  order(`drop ${any(open)[0]}`);
}

function start() {
  life += 1;
  orders = `${HOME}/orders.${life}`;
  fs.writeFileSync(orders, "");
  join();
  order("front");
  if (lanes.length > 0) order(`watch ${lanes[0]} ${page.cursor}`);
  program = spawn(DRIVE, [HOME, orders], { stdio: ["ignore", "pipe", "inherit"] });
  let held = "";
  program.stdout.on("data", (bytes) => {
    const lines = (held + bytes).split("\n");
    held = lines.pop();
    for (const line of lines) listen(line);
  });
  program.gone = new Promise((done) => program.on("exit", done));
}

function write(tag, payload, item) {
  written.set(payload.commandId, { lane: payload.threadId, ...item });
  order(`write ${tag} ${JSON.stringify(payload)}`);
}

function launch(text, runtimeMode) {
  const lane = id();
  const messageId = id();
  const payload = {
    commandId: id(),
    creationSource: "mobile",
    threadId: lane,
    projectId: T3_PROJECT,
    title: TAG,
    generateTitle: false,
    modelSelection: { instanceId, model },
    runtimeMode,
    interactionMode: "default",
    workspaceStrategy: { type: "root" },
    initialMessage: { messageId, text, attachments: [] },
  };
  write("orchestration.launchThread", payload, { messageId, starts: true });
  return lane;
}

function message(threadId = any(lanes.filter(saved)), text = `${TAG} ${written.size}`) {
  const messageId = id();
  const payload = {
    type: "message.dispatch",
    commandId: id(),
    createdBy: "user",
    creationSource: "mobile",
    threadId,
    messageId,
    text,
    attachments: [],
    dispatchMode: { type: "queue_after_active" },
  };
  write("orchestration.dispatchCommand", payload, { messageId });
}

function answer(desk) {
  for (const question of questions) {
    const request = desk.asks.get(question.lane);
    if (question.request || !request) continue;
    question.request = request;
    question.command = id();
    const payload = { type: "runtime-request.respond", commandId: question.command, threadId: question.lane, requestId: request, decision: "accept" };
    write("orchestration.dispatchCommand", payload, { request });
    if (chance(0.4)) question.elsewhere = sleep(Math.random() * 400).then(() => desk.answer(question.lane, request));
  }
}

async function use(desk, end) {
  while (Date.now() < end) {
    if (chance(0.06)) lanes.push(launch(`${TAG} launch`, "full-access"));
    else if (T3_ASK && chance(0.08)) questions.push({ lane: launch(T3_ASK, "approval-required") });
    else if (T3_TALK && chance(0.08)) message(lanes[0], T3_TALK);
    else message();
    if (chance(0.1)) takeBack();
    answer(desk);
    await sleep(200 + Math.random() * 1200);
  }
}

async function harm() {
  const road = roads[here];
  const kind = Math.random();
  if (kind < 0.4) {
    seen.cuts += 1;
    road.cut(chance(0.6));
  } else if (kind < 0.55) {
    seen.freezes += 1;
    road.frozen = true;
    setTimeout(() => {
      road.frozen = false;
      road.cut(true);
    }, 9000);
  } else if (kind < 0.7) {
    seen.moves += 1;
    here = 1 - here;
    join();
    setTimeout(() => road.cut(true), 1500);
  } else if (kind < 0.92) {
    seen.kills += 1;
    program.kill("SIGKILL");
    await program.gone;
    start();
  } else {
    seen.restarts += 1;
    await run(T3_STOP);
    await run(T3_START);
  }
}

const waits = (state) => !/^(State\.Done|held|refused|dropped)/.test(state);

async function settled(lane) {
  const end = Date.now() + 120_000;
  while (Date.now() < end) {
    const { runs } = await read(lane, token);
    if (runs.every((one) => one.completedAt)) return;
    await sleep(500);
  }
}

async function finish(desk) {
  const end = Date.now() + 90_000;
  while (Date.now() < end) {
    answer(desk);
    if (![...states.values()].some(waits)) break;
    await sleep(200);
  }
  await settled(lanes[0]);
  await sleep(1500);
  quitAt = Date.now();
  order("quit");
  await program.gone;
}

async function read(lane, token) {
  const headers = { Authorization: `Bearer ${token}`, "x-t3-orchestration-protocol": "2" };
  const reply = await fetch(`${ORIGIN}/api/orchestration/threads/${lane}`, { headers });
  return (await reply.json()).projection ?? { messages: [], runs: [] };
}

function steppedBack(ids, messages) {
  const places = ids.map((one) => messages.findIndex((other) => other.id === one));
  return places.filter((place, i) => i > 0 && place < places[i - 1]).length;
}

async function count(token) {
  const sum = { written: written.size, arrived: 0, lost: 0, twice: 0, ranTwice: 0, outOfOrder: 0, overtakenOnServer: 0, unsaved: 0, held: 0, refused: 0, refusedForNothing: 0, dropped: 0, droppedButThere: 0, shownWrong: 0, waiting: 0 };
  const byLane = Map.groupBy([...written], ([, item]) => item.lane);
  for (const [lane, items] of byLane) {
    const { messages, runs } = await read(lane, token);
    const inTime = messages.toSorted((a, b) => Date.parse(a.createdAt) - Date.parse(b.createdAt));
    const arrived = [];
    for (const [command, { messageId }] of items) {
      const state = states.get(command);
      if (state?.startsWith("held")) sum.held += 1;
      if (state?.startsWith("refused")) sum.refused += 1;
      if (messageId && state?.startsWith("refused") && messages.length > 0) sum.refusedForNothing += 1;
      if (state === "dropped") sum.dropped += 1;
      if (state && waits(state)) sum.waiting += 1;
      if (!state) sum.unsaved += 1;
      if (!messageId) continue;
      const times = messages.filter((one) => one.id === messageId).length;
      if (times > 0) {
        sum.arrived += 1;
        arrived.push(messageId);
      }
      if (times > 1) sum.twice += 1;
      if (runs.filter((one) => one.userMessageId === messageId).length > 1) sum.ranTwice += 1;
      if (times === 0 && state === "State.Done") sum.lost += 1;
      if (times > 0 && state === "dropped") sum.droppedButThere += 1;
      if (times > 0 && state !== "State.Done" && state !== "held Why.KeptBreaking") sum.shownWrong += 1;
    }
    sum.outOfOrder += steppedBack(arrived, inTime);
    sum.overtakenOnServer += steppedBack(arrived, messages);
  }
  return sum;
}

async function compare(token) {
  const { messages, turnItems } = await read(lanes[0], token);
  const known = [...messages, ...turnItems].filter(
    (one) => typeof one.text === "string" && page.texts.has(one.id) && Date.parse(one.updatedAt) < quitAt - 1000,
  );
  const wrong = known.filter((one) => page.texts.get(one.id) !== one.text);
  const { pieces, windows, misfits } = page;
  for (const { id, status, text } of wrong) console.error(`${id} is ${status}: read ${page.texts.get(id).length}, has ${text.length}`);
  return { texts: known.length, wrong: wrong.length, lastMissing: !page.texts.has(messages.at(-1).id), pieces, windows, misfits };
}

async function expired(question, token) {
  const { runtimeRequests = [] } = await read(question.lane, token);
  return runtimeRequests.some((one) => one.id === question.request && one.status === "expired");
}

async function judge(token) {
  const sum = { asked: questions.length, answered: 0, wonHere: 0, wonElsewhere: 0, wonTwice: 0, expiredOnServer: 0, wonByNobody: 0 };
  for (const question of questions.filter((one) => one.request)) {
    const wonHere = states.get(question.command) === "State.Done";
    const wonElsewhere = (await question.elsewhere) === true;
    sum.answered += 1;
    sum.wonHere += wonHere;
    sum.wonElsewhere += wonElsewhere;
    sum.wonTwice += wonHere && wonElsewhere;
    if (wonHere || wonElsewhere) continue;
    if (await expired(question, token)) sum.expiredOnServer += 1;
    else sum.wonByNobody += 1;
  }
  return sum;
}

const token = await ownToken();
const environment = await (await fetch(`${ORIGIN}/.well-known/t3/environment`)).json();
prepare(environment.environmentId);
const desk = new Desk(token);
start();
for (let i = 0; i < 3; i += 1) lanes.push(launch(`${TAG} launch`, "full-access"));
order(`watch ${lanes[0]} 0`);
await sleep(6000);
const end = Date.now() + Number(SECONDS) * 1000;
const using = use(desk, end);
while (Date.now() < end) {
  await sleep(2500 + Math.random() * 4500);
  await harm();
}
await using;
for (const road of roads) road.frozen = false;
await finish(desk);
console.log(JSON.stringify({ messages: await count(token), approvals: await judge(token), reading: await compare(token), trouble: seen }, null, 2));
process.exit(0);
