import { type Found, type Moment } from "./hand.ts";
import {
  type Scene,
  above,
  below,
  called,
  layerOf,
  narrowed,
  plain,
  pressable,
  round,
  shown,
  target,
  wordsIn,
  unsettled,
} from "./see.ts";

const focused = (s: Scene) => s.state.nodes.filter((n) => n.role === "field" && n.keys);

const added = (before: string, after: string, typed: string) => {
  if (after.length !== before.length + typed.length) return false;
  for (let i = after.indexOf(typed); i >= 0; i = after.indexOf(typed, i + 1))
    if (after.slice(0, i) + after.slice(i + typed.length) === before) return true;
  return false;
};

export function typingGoesAstray({ was, is, did, memory }: Moment): Found {
  const all = (s: Scene) => s.state.nodes.filter((n) => n.role === "field").map((n) => `${n.id}${n.text}`).join("|");
  const chosen = memory.chosen;
  const gained = focused(is).some((n) => n.text !== "" && !was.by.get(n.id)?.keys);
  memory.chosen = did.Key?.keys === "ctrl+a" || gained || (chosen && all(is) === all(was));
  const found: Found = [];
  const many = focused(is);
  if (many.length > 1)
    found.push(["two fields", `Two fields hold the keyboard: ${many.map(called).join(" and ")}.`]);
  if (!did.Type) return found;
  const typed = did.Type.text;
  const [field] = focused(was);
  for (const n of is.state.nodes) {
    if (n.role !== "field") continue;
    const before = was.by.get(n.id);
    if (!before || before.text === n.text || n.id === field?.id) continue;
    if (!n.keys)
      found.push([`elsewhere ${plain(n.name)}`, `Typing "${typed}" changed ${called(n)}, which does not hold the keyboard.`]);
  }
  if (!field) return found;
  const now = is.by.get(field.id);
  if (now && !/^•+$/.test(now.text) && !added(field.text, now.text, typed) && !(chosen && now.text === typed))
    found.push([`lost ${plain(field.name)}`, `Typing "${typed}" into ${called(field)} with "${field.text}" gave "${now.text}".`]);
  return found;
}

const rows = (s: Scene) =>
  s.state.nodes.filter((n) => (n.session || n.project) && n.role === "row" && shown(n.seen));

const order = (s: Scene) =>
  rows(s)
    .filter((n) => layerOf(s, n) === s.front)
    .sort((a, b) => a.at[1] - b.at[1])
    .map((n) => n.id)
    .join(" ");

const spot = (s: Scene) => s.state.scrolls.map((c) => `${c.id}@${round(c.at)}`).join(" ");

const worldly = (s: Scene) => JSON.stringify([s.state.world.sessions, s.state.world.projects, s.state.world.computers, s.state.world.open, s.state.w, s.state.h, s.state.layers]);

export function searchLosesTheList({ was, is, did, memory }: Moment): Found {
  const before = was.state.world.search;
  const now = is.state.world.search;
  if (before === "" && now !== "" && did.Type) memory.unsearched = { rows: order(was), spot: spot(was), world: worldly(was) };
  if (before === "" || now !== "") return [];
  if (!did.Key && !did.Type) return [];
  const kept = memory.unsearched;
  memory.unsearched = null;
  if (!kept || kept.world !== worldly(is)) return [];
  if (kept.spot !== spot(is)) return [["scroll", `The search is empty again, but the list is not scrolled to where it was before "${before}".`]];
  if (kept.rows === order(is)) return [];
  return [["after clearing", `The search is empty again, but the list is not as it was before "${before}".`]];
}

const letters = (words: string) => words.toLowerCase().normalize("NFKD").replace(/[\u0300-\u036f]/g, "");

const contains = (text: string, asked: string) => {
  const all = letters(text);
  return letters(asked)
    .split(/\s+/)
    .filter((w) => w !== "")
    .every((w) => all.includes(w));
};

export function aResultDoesNotSayWhy({ is }: Moment): Found {
  const asked = is.state.world.search.trim();
  if (asked === "" || /[:"]/.test(asked) || unsettled(is)) return [];
  const results = new Set(is.state.world.results);
  const found: Found = [];
  for (const n of rows(is)) {
    if (!n.session || !results.has(n.session) || layerOf(is, n) !== is.front) continue;
    const words = [n.name, ...wordsIn(is, n.id).map((t) => t.text)].join(" ");
    if (!contains(words, asked))
      found.push(["result", `A search for "${asked}" shows ${called(n)}, and nothing on that row says why: "${words.slice(0, 160)}".`]);
  }
  return found.slice(0, 1);
}

export function aSearchMissesASession({ is }: Moment): Found {
  const { world, texts, nodes, scrolls } = is.state;
  const asked = world.search.trim();
  if (asked.length < 3 || !/^[a-z\d ]+$/i.test(asked) || unsettled(is) || is.front > 0) return [];
  const scopes = nodes.filter((n) => n.on && /^(text|files|sessions|all)$/i.test(n.name));
  if (is.phone ? !scopes.some((n) => /^(all|sessions)$/i.test(n.name)) || is.state.layers[0] !== "list" : scopes.length > 0) return [];
  if (scrolls.some((c) => c.most > 0 && nodes.some((n) => n.session && above(is, n.up, (a) => a.id === c.id)))) return [];
  const told = [...texts.map((t) => t.text), ...nodes.map((n) => n.name)].map((t) => letters(t).trim());
  const named = (title: string) => told.some((t) => t === title || (t.length >= 14 && title.startsWith(t)) || (is.phone && t.includes(title)));
  for (const s of world.sessions) {
    if (s.settled || s.parent || !contains(s.title, asked)) continue;
    if (nodes.some((n) => n.session === s.id && n.role === "row") || named(letters(s.title))) continue;
    const open = nodes.some((n) => n.session === s.id);
    return [[open ? "the open one" : "session", `A search for "${asked}" does not find the session "${s.title}".`]];
  }
  return [];
}

export function theListJumps({ was, is, did, memory }: Moment): Found {
  const news = memory.news;
  memory.news = did.World !== undefined || did.Restart !== undefined || (news && !(did.Wait && did.Wait.ms >= 5000));
  if (news) return [];
  if (!did.Hover && !did.Wait) return [];
  if (unsettled(was) || is.front !== was.front) return [];
  if (is.state.scrolls.some((s) => was.state.scrolls.find((t) => t.id === s.id)?.at !== s.at)) return [];
  for (const n of is.state.nodes) {
    const before = was.by.get(n.id);
    if (!before || !pressable(n) || !shown(n.seen) || !shown(before.seen)) continue;
    if (Math.abs(before.at[1] - n.at[1]) > 1 || Math.abs(before.at[0] - n.at[0]) > 1)
      return [[
        `${did.Hover ? "hover" : "wait"} ${n.role} ${n.session ? "session" : plain(n.name)}`,
        `${did.Hover ? "Pointing" : "Waiting"} moved ${called(n)} from ${before.at.slice(0, 2).map(round)} to ${n.at.slice(0, 2).map(round)}.`,
      ]];
  }
  return [];
}

const FOLDED = /\b(show|more|all|older|settled|snoozed|folded)\b/i;

export function aSessionIsMissing({ is }: Moment): Found {
  const s = is.state;
  if (s.world.search !== "" || unsettled(is) || is.front > 0) return [];
  if (is.phone && s.layout === "phone" && s.layers[0] !== "list") return [];
  const named = s.nodes.filter((n) => n.session || n.project);
  const listed = named.filter((n) => n.role === "row" || n.project);
  if (listed.length < 2) return [];
  const scrolled = s.scrolls.filter((c) => c.most > 0 && listed.some((n) => inScroll(is, n.up, c.id)));
  if (scrolled.length > 0) return [];
  if (narrowed(is) || s.texts.some((t) => t.text === "Archived")) return [];
  const found: Found = [];
  const online = new Map(s.world.computers.map((c) => [c.id, c.online]));
  const seen = new Set(listed.map((n) => n.session));
  const heads = new Map(listed.filter((n) => n.project && !n.session).map((n) => [n.project!, n]));
  const snoozed = Math.max(0, ...s.nodes.map((n) => Number(/^snoozed\D*(\d+)/i.exec(n.name)?.[1] ?? 0)));
  let hidden = 0;
  for (const project of s.world.projects) {
    const own = s.world.sessions.filter((o) => o.project === project.id && o.computer === project.computer && !o.parent && !o.settled);
    const state = online.get(project.computer) ? "answers" : "does not answer";
    const missing = own.filter((o) => !seen.has(o.id));
    const head = heads.get(project.id);
    const folded = head ? Math.max(0, ...wordsIn(is, head.id).map((t) => (/^\d+$/.test(t.text) ? Number(t.text) : 0))) : 0;
    if (missing.length <= folded || (head && missing.length === own.length)) continue;
    const more = s.nodes.some((n) => pressable(n) && FOLDED.test(n.name) && (n.project === project.id || (head && inside(is, n.up, head.up))));
    if (more && head) continue;
    hidden += missing.length;
    if (!head && missing.length === own.length)
      found.push([`project, computer ${state}`, `The project "${project.name}" has ${own.length} open sessions and is not in the list. Its computer ${state}.`]);
    else
      found.push([
        `session ${missing[0]!.state}, computer ${state}`,
        `"${missing[0]!.title}" (${missing[0]!.state}) is not in the list under "${project.name}", and nothing there says that there is more. Its computer ${state}.`,
      ]);
  }
  if (hidden <= snoozed) return [];
  return found;
}

const inside = (s: Scene, from: string, id: string) => {
  let at = s.by.get(from);
  for (let i = 0; at && i < 64; i++) {
    if (at.id === id) return true;
    at = s.by.get(at.up);
  }
  return false;
};

const inScroll = (s: Scene, from: string, id: string) => inside(s, from, id);

export function newsIsSilent({ was, is, did }: Moment): Found {
  if (!did.World || is.state.said.length > 0 || is.state.held) return [];
  const found: Found = [];
  const before = new Map(was.state.world.sessions.map((s) => [s.id, s.state]));
  for (const s of is.state.world.sessions) {
    const old = before.get(s.id);
    if (old === undefined || old === s.state) continue;
    const row = is.state.nodes.find((n) => n.session === s.id && n.role === "row" && shown(n.seen));
    const past = row && was.by.get(row.id);
    if (!row || !past || !shown(past.seen) || row.seen[3] < row.at[3] - 1) continue;
    const tell = (c: Scene, id: string) =>
      [c.by.get(id)!.name, c.shape.get(id), ...below(c, id).map((n) => `${n.role}${n.name}${c.shape.get(n.id)}`), ...wordsIn(c, id).map((t) => t.text)].join("|");
    if (tell(was, row.id) === tell(is, row.id))
      found.push([`${old} to ${s.state}`, `"${s.title}" went from ${old} to ${s.state}, and its row looks and reads the same.`]);
  }
  return found;
}

export function itDoesNotRest({ was, is, did }: Moment): Found {
  const found: Found = [];
  const top = is.state.layers[is.front] ?? "";
  if (unsettled(is))
    found.push([`never ${top}`, `Three seconds after ${Object.keys(did)[0]} "${top}" still moves.`]);
  if (did.Wait && !is.state.active && !unsettled(was) && (is.state.drew ?? 0) > 0 && quietWorld(was) && focused(is).length === 0)
    found.push([`draws ${top}`, `Nothing happens, and "${top}" is drawn ${is.state.drew} times in ${did.Wait.ms} ms.`]);
  return found;
}

const quietWorld = (s: Scene) => s.state.asked.length === 0 && !s.state.world.sessions.some((o) => o.state === "working");


const fields = (s: Scene) => s.state.nodes.filter((n) => n.role === "field" && layerOf(s, n) === 0 && !/search|find|filter/i.test(n.name));

export function wordsAreLost({ was, is, did, memory }: Moment): Found {
  const { written } = memory;
  const found: Found = [];
  const asked = is.state.asked.length > 0;
  const writes = did.Type !== undefined || did.Key !== undefined;
  if (/\baside\b/i.test(target(was, did)?.name ?? ""))
    for (const k of written.keys()) if (k.startsWith(`${was.state.world.open} `)) written.delete(k);
  const all = fields(is);
  for (const n of all) {
    if (!n.session && all.length > 1) continue;
    const place = `${n.session || is.state.world.open} ${n.id}`;
    const kept = written.get(place);
    const same = is.state.world.open === was.state.world.open && was.by.has(n.id);
    if (kept !== undefined && kept !== n.text && !(same && (writes || asked || did.Press)))
      found.push([`${plain(n.name)} after ${Object.keys(did)[0]}`, `"${kept}" was written into ${called(n)}, and now there is "${n.text}".`]);
    if (n.text === "") written.delete(place);
    else written.set(place, n.text);
  }
  if (is.state.world.open === was.state.world.open) return found;
  for (const s of is.state.world.sessions) if (s.settled) for (const k of written.keys()) if (k.startsWith(`${s.id} `)) written.delete(k);
  return found;
}

export function searchChangesMore({ was, is, did }: Moment): Found {
  if (!did.Type || was.state.world.search === "" || is.state.world.search === was.state.world.search) return [];
  const found: Found = [];
  if (is.state.world.open !== was.state.world.open) found.push(["opens", `Typing into the search opened another session.`]);
  if (is.front !== was.front) found.push(["layers", `Typing into the search went from ${was.state.layers.join(", ")} to ${is.state.layers.join(", ")}.`]);
  const results = new Set(rows(was).map((n) => above(was, n.up, (a) => a.role === "scroll")?.id));
  for (const c of was.state.scrolls) {
    const now = is.state.scrolls.find((d) => d.id === c.id);
    if (now && !results.has(c.id) && Math.abs(now.at - c.at) > 1.5) found.push(["scrolls", `Typing into the search moved ${is.by.has(c.id) ? called(is.by.get(c.id)!) : "another page"}.`]);
  }
  return found;
}

const SAYS = /\b(wait|load|connect|slow|reach|answer|away|offline|still|try|look|fetch|asking|read)/i;

export function itWaitsWithoutWords({ is }: Moment): Found {
  const long = (is.state.waits ?? []).filter((w) => w.ms >= 10_000);
  if (long.length === 0 || [...is.state.said, ...is.state.texts.map((t) => t.text)].some((t) => SAYS.test(t))) return [];
  const field = is.state.nodes.find((n) => n.role === "field" && n.name === "Reply" && layerOf(is, n) === 0);
  if (!field || is.front > 0) return [];
  const [x, y, w] = field.at;
  const inside = is.state.texts.some((t) => t.at[1] > 60 && t.at[1] < y - 20 && t.at[0] > x - 60 && t.at[0] < x + w + 60);
  if (inside) return [];
  return long.slice(0, 1).map((w) => [`on ${is.state.layers[is.front]}`, `"${w.tag}" has had no answer for ${Math.round(w.ms / 1000)} s, and the page is empty and nothing says what it waits for.`]);
}
