import {
  type Action,
  type Node,
  type Scene,
  above,
  below,
  called,
  escapes,
  layerOf,
  loose,
  only,
  plain,
  pressable,
  quiet,
  shown,
  target,
  within,
  wordsIn,
} from "./see.ts";

export type Opened = { was: Scene; by: string };
export type Turned = { was: Scene; id: string; name: string; swaps: boolean };
export type Kept = { words: string; of: string; names: string[] };

export type Memory = {
  before: Scene | null;
  opened: Opened | null;
  turned: Turned | null;
  stuck: number;
  chosen: boolean;
  news: boolean;
  backs: number;
  menus: Map<string, Kept>;
  trail: Scene[];
  written: Map<string, string>;
  unsearched: { rows: string; spot: string; world: string } | null;
};

export const fresh = (): Memory => ({
  before: null,
  opened: null,
  turned: null,
  stuck: 0,
  chosen: false,
  news: true,
  backs: 0,
  menus: new Map(),
  trail: [],
  written: new Map(),
  unsearched: null,
});

export type Moment = { was: Scene; is: Scene; did: Action; memory: Memory };

export type Found = [key: string, words: string][];

const FOLDS = /\b(show|hide|more|less|fold|unfold|expand|collapse|open|close)\b/i;
const ROWS = new Set(["row", "button"]);

const left = (did: Action) =>
  did.Press !== undefined && (did.Press.button ?? "left") === "left";

export function aPressDoesNothing({ was, is, did }: Moment): Found {
  if (!left(did)) return [];
  const n = target(was, did);
  if (!n || !pressable(n) || n.off) return [];
  if (n.on && n.role !== "switch" && n.role !== "button") return [];
  if (is.lines !== was.lines || !quiet(is.state)) return [];
  if (moved(was, is) || (n.role === "button" && below(was, n.id).some(pressable))) return [];
  return [[`${n.role} ${plain(n.name)}`, `Pressing ${called(n)} changes nothing and says nothing.`]];
}

const moved = (a: Scene, b: Scene) =>
  a.state.scrolls.some((s) => {
    const t = b.state.scrolls.find((t) => t.id === s.id);
    return !t || Math.abs(t.at - s.at) > 1;
  });

const spoken = (s: Scene) =>
  new Set(s.state.texts.filter((t) => !loose(s, t) && /\p{L}{3}/u.test(t.text)).map((t) => plain(t.text)));

const pointedAt = (s: Scene, id: string) => {
  const p = s.state.pointer;
  const b = s.by.get(id)!.seen;
  return p != null && p[1] >= b[1] - 4 && p[1] <= b[1] + b[3] + 4 && Math.abs(p[0] - b[0] - b[2] / 2) < 400;
};

function unlike(was: Scene, is: Scene): string[] {
  const found: string[] = [];
  const slid = new Set(
    was.state.scrolls.filter((c) => Math.abs((is.state.scrolls.find((d) => d.id === c.id)?.at ?? c.at) - c.at) > 1).map((c) => c.id),
  );
  const out = (s: Scene, id: string) => slid.size > 0 && above(s, id, (a) => slid.has(a.id)) !== undefined;
  for (const [id, shape] of was.shape) {
    const now = is.shape.get(id);
    const n = was.by.get(id)!;
    const m = is.by.get(id);
    if (n.role === "text" || (now === undefined && (out(was, id) || pointedAt(was, id)))) continue;
    if (now === undefined) found.push(`${called(n)} is gone`);
    else if (now !== shape || plain(m!.name) !== plain(n.name)) found.push(`${called(n)} is not as it was`);
  }
  for (const id of is.shape.keys())
    if (!was.shape.has(id) && !out(is, id) && !pointedAt(is, id) && is.by.get(id)!.role !== "text") found.push(`${called(is.by.get(id)!)} is new`);
  if (found.length > 0 || slid.size > 0) return found;
  const before = spoken(was);
  const after = spoken(is);
  for (const t of before) if (!after.has(t)) found.push(`the words "${t}" are gone`);
  for (const t of after) if (!before.has(t)) found.push(`the words "${t}" are new`);
  return found;
}

export function somethingDoesNotClose(m: Moment): Found {
  const { was, is, did, memory } = m;
  const found: Found = [];
  const { opened, turned } = memory;
  const n = target(was, did);

  if (opened && is.front <= opened.was.front && escapes(did)) {
    const left = unlike(opened.was, is);
    if (left.length > 0)
      found.push([
        `after ${plain(opened.by)}`,
        `${opened.by} opened something. Closed again, the page is not as before: ${left.slice(0, 4).join(", ")}.`,
      ]);
  }
  if (turned && left(did) && n && n.id === turned.id) {
    const rest = turned.swaps
      ? is.by.get(n.id)?.on === turned.was.by.get(n.id)?.on
        ? []
        : [`${called(n)} does not turn back`]
      : unlike(turned.was, is);
    if (rest.length > 0)
      found.push([
        `twice ${n.role} ${plain(turned.name)}`,
        `Pressing "${turned.name}" twice does not lead back: ${rest.slice(0, 4).join(", ")}.`,
      ]);
  }
  const before = memory.stuck;
  memory.stuck =
    escapes(did) && was.front > 0 && is.front >= was.front ? before + 1 : 0;
  if (memory.stuck >= 3)
    found.push([
      `stays ${is.state.layers[is.front]}`,
      `Three times ${only(did)} and "${is.state.layers[is.front]}" is still open.`,
    ]);

  const still = did.Wait || did.Hover;
  if (!still) {
    memory.opened = null;
    memory.turned = null;
  }
  if (is.front > was.front && was.state.did?.Resize === undefined && !did.World && !did.Resize && !did.Type)
    memory.opened = { was, by: n ? `${only(did)} on ${called(n)}` : `${only(did)} ${did.Key?.keys ?? ""}`.trim() };
  else if (left(did) && n && is.front === was.front && is.lines !== was.lines) {
    const after = is.by.get(n.id);
    const swaps = n.role === "switch";
    const folds =
      ROWS.has(n.role) &&
      !n.session &&
      after !== undefined &&
      quiet(is.state) &&
      (FOLDS.test(n.name) || (after.on !== n.on && !is.state.nodes.some((o) => o.id !== n.id && was.by.get(o.id) && was.by.get(o.id)!.on !== o.on)));
    if (after && !turned && (swaps || folds) && is.state.world.open === was.state.world.open)
      memory.turned = { was, id: n.id, name: n.name, swaps };
  }
  return found;
}

const straight = (did: Action) => {
  if (did.Scroll) return true;
  const s = did.Swipe;
  if (!s) return false;
  return Math.abs(s.to[0] - s.from[0]) * 3 < Math.abs(s.to[1] - s.from[1]);
};

const source = (did: Action): [number, number] | null =>
  did.Scroll ? [did.Scroll.x, did.Scroll.y] : (did.Swipe?.from ?? null);

export function scrollingPresses({ was, is, did }: Moment): Found {
  const found: Found = [];
  if (straight(did)) {
    const from = source(did);
    const sheet = did.Swipe !== undefined && was.front > 0;
    for (const [id, n] of was.by) {
      const now = is.by.get(id);
      if (now && pressable(n) && now.on !== n.on && n.role !== "tab")
        found.push([`turns ${n.role} ${plain(n.name)}`, `${only(did)} at ${from} turned ${called(n)} ${now.on ? "on" : "off"}.`]);
    }
    if (is.front > was.front || (is.front < was.front && !sheet))
      found.push([
        `layers ${was.state.layers.join("/")} to ${is.state.layers.join("/")}`,
        `${only(did)} at ${from} went from ${was.state.layers.join(", ")} to ${is.state.layers.join(", ")}.`,
      ]);
    if (is.state.world.open !== was.state.world.open)
      found.push(["opens a session", `${only(did)} at ${from} opened another session.`]);
  }
  return found;
}

export function somethingStaysPressed({ was, is, did }: Moment): Found {
  const found: Found = [];
  for (const n of is.state.nodes)
    if (n.down && shown(n.seen))
      found.push([
        `down ${n.role} ${n.session ? "session" : plain(n.name)}`,
        `After ${only(did)} ${called(n)} is still drawn as pressed.`,
      ]);
  const pointer = is.state.pointer;
  if (is.phone || pointer === undefined || did.Resize) return found;
  for (const n of is.state.nodes)
    if (n.hot && shown(n.seen) && (!pointer || !within(n.seen, pointer, 3)) && !holds(is, n, pointer))
      found.push([
        `hot ${n.role} ${n.session ? "session" : n.project ? "project" : plain(n.name)}`,
        `After ${only(did)} ${called(n)} is drawn as pointed at, but the pointer is at ${pointer ?? "no place"}.`,
      ]);
  return found;
}

const holds = (s: Scene, n: Node, p: [number, number] | null | undefined) =>
  p != null && below(s, n.id).some((k) => shown(k.seen) && within(k.seen, p, 3));

export function thePhoneShowsAPointer({ is }: Moment): Found {
  if (!is.phone) return [];
  return is.state.nodes
    .filter((n) => n.hot && shown(n.seen))
    .map((n) => [`${n.role} ${n.session ? "session" : plain(n.name)}`, `${called(n)} is drawn as pointed at on a phone.`]);
}

export function backDoesNotLeadOut({ was, is, did, memory }: Moment): Found {
  if (!did.Back) {
    memory.backs = 0;
    return [];
  }
  const out = (s: Scene) => s.front === 0 && s.state.layers[0] === "list";
  memory.backs += 1;
  if (out(is)) {
    memory.backs = 0;
    return [];
  }
  const top = was.state.layers[was.front] ?? "";
  const field = was.state.nodes.some((n) => n.role === "field" && n.keys);
  const found: Found = [];
  if (is.front > was.front)
    found.push([`deeper ${top}`, `Back on "${top}" opened "${is.state.layers[is.front]}".`]);
  if (out(was)) found.push(["leaves the list", "Back on the list led into something."]);
  if (is.lines === was.lines && !field && quiet(is.state) && !moved(was, is))
    found.push([`nothing ${top}`, `Back on "${top}" does nothing.`]);
  if (memory.backs >= 12)
    found.push([`never ${top}`, `Twelve times Back and still in "${is.state.layers.join(", ")}".`]);
  return found;
}

export function somethingOtherOpens({ was, is, did }: Moment): Found {
  if (!left(did)) return [];
  const n = target(was, did);
  if (!n || n.role !== "row" || !n.session || n.off) return [];
  if (is.state.world.open === n.session || is.front > was.front) return [];
  const title = is.state.world.sessions.find((s) => s.id === is.state.world.open)?.title ?? "nothing";
  return [[is.state.world.open === was.state.world.open ? "none" : "another session", `Pressing ${called(n)} leads to "${title}".`]];
}

export function menusDiffer({ is, memory }: Moment): Found {
  const found: Found = [];
  for (const menu of is.state.nodes) {
    if (menu.role !== "menu" || layerOf(is, menu) !== is.front || !shown(menu.seen)) continue;
    const world = is.state.world;
    const session = world.sessions.find((s) => s.id === menu.session);
    const project = session ? undefined : world.projects.find((p) => p.id === menu.project);
    if (!session && !project) continue;
    const entries = below(is, menu.id).filter(pressable);
    if (entries.length === 0) continue;
    const names = entries
      .map((n) => plain(n.name || wordsIn(is, n.id).map((t) => t.text).join(" ")))
      .map((n) => n.replace(/^Un(\w)/, (_, c: string) => c.toUpperCase()))
      .sort();
    const computer = world.computers.find((c) => c.id === (session ?? project)!.computer);
    const kind = session
      ? `session ${session.state} ${session.settled ? "settled" : "here"} ${session.parent ? "helper" : ""} ${computer?.online ? "online" : "offline"}`
      : `project ${computer?.online ? "online" : "offline"}`;
    const of = session?.title ?? project!.name;
    const sort = session ? "session" : "project";
    if (!session?.parent && !session?.settled && !names.some((n) => /new session/i.test(n)))
      found.push([`no new session ${sort}`, `The menu of the ${sort} "${of}" offers no new session. It offers: ${names.join(", ")}.`]);
    const words = names.join(", ");
    const kept = memory.menus.get(kind);
    if (!kept) memory.menus.set(kind, { words, of, names });
    else if (kept.words !== words && kept.of !== of) {
      const less = kept.names.filter((n) => !names.includes(n));
      const more = names.filter((n) => !kept.names.includes(n));
      for (const entry of [...less, ...more]) found.push([
        `${sort} ${entry}`,
        `Two menus of the same kind (${kind.trim()}) differ: "${kept.of}" alone offers ${less.join(", ") || "nothing more"}, "${of}" alone offers ${more.join(", ") || "nothing more"}.`,
      ]);
    }
  }
  return found;
}
