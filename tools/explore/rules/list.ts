import type { Found, Moment } from "./hand.ts";
import { type Node, type Scene, above, called, heading, listed, narrowed, push, shown, unsettled } from "./see.ts";

const box = (s: Scene, n: Node) => above(s, n.up, (a) => a.role === "scroll")?.id ?? "";

const lists = (s: Scene) => {
  const found = new Map<string, Node[]>();
  for (const n of listed(s)) push(found, `${n.layer ?? 0} ${box(s, n)}`, n);
  return [...found.values()];
};

const titled = (s: Scene, id: string) => s.state.world.sessions.find((o) => o.id === id)?.title ?? id;
const named = (s: Scene, id: string) => s.state.world.projects.find((o) => o.id === id)?.name ?? id;

export function aSessionIsListedTwice({ is }: Moment): Found {
  const found: Found = [];
  for (const rows of lists(is)) {
    const seen = new Set<string>();
    for (const n of rows) {
      if (!n.session) continue;
      if (seen.has(n.session)) found.push(["twice", `"${titled(is, n.session)}" stands twice in one list.`]);
      seen.add(n.session);
    }
  }
  return found;
}

export function aSessionStandsUnderAnotherProject({ is }: Moment): Found {
  if (is.state.world.search !== "") return [];
  const found: Found = [];
  for (const rows of lists(is)) {
    const other = is.state.nodes.filter((n) => n.role === "button" && n.up === rows[0]!.up && /^\p{L}.* \d+$/u.test(n.name) && shown(n.seen));
    let head: Node | undefined;
    const moving = is.state.settled === false && is.state.why?.some((why) => ["spring", "motion", "front", "scroll"].includes(why));
    const order = moving
      ? is.state.nodes.filter((n) => rows.includes(n) || other.includes(n))
      : [...rows, ...other].sort((a, b) => a.at[1] - b.at[1]);
    for (const n of order) {
      if (heading(n)) head = n;
      else if (n.role === "button") head = undefined;
      else if (head && n.session && n.up === head.up) {
        const own = is.state.world.sessions.find((o) => o.id === n.session)?.project;
        if (own !== undefined && own !== head.project)
          found.push(["under another", `"${titled(is, n.session)}" belongs to "${named(is, own)}" and stands under "${named(is, head.project!)}".`]);
      }
    }
  }
  return found;
}

export function aHeadingVanishes({ was, is, did }: Moment): Found {
  if (narrowed(was) || narrowed(is)) return [];
  const after = listed(is);
  const long = is.state.scrolls.some((c) => c.most > 1 && after.some((n) => box(is, n) === c.id));
  if (long) return [];
  const heads = new Set(after.filter(heading).map((n) => n.project));
  if (heads.size === 0) return [];
  const before = listed(was);
  const open = new Set(is.state.world.projects.map((p) => p.id));
  const found: Found = [];
  for (const n of before)
    if (heading(n) && !heads.has(n.project) && open.has(n.project!))
      found.push([`after ${Object.keys(did)[0]}`, `The heading of "${named(is, n.project!)}" was in the list and is gone, and the project is still there.`]);
  return found;
}

export function aScrollRestsPastItsEnd({ is }: Moment): Found {
  if (unsettled(is)) return [];
  return is.state.scrolls
    .filter((c) => c.at < -0.75 || c.at > Math.max(0, c.most) + 0.75)
    .map((c) => {
      const of = is.by.get(c.id);
      return [`${of ? of.name : "scroll"}`, `${of ? called(of) : "Something"} rests at ${c.at.toFixed(1)}, and its end is at ${c.most.toFixed(1)}.`];
    });
}

const place = (s: Scene) => `${s.state.layers.filter((l) => l !== "menu").join("/")} ${s.state.layers.includes("list") ? "" : s.state.world.open}`;

const rooted = (s: Scene) => s.state.nodes.some((n) => n.role === "button" && n.name === "Pulls" && shown(n.seen));

export function backLosesThePlace({ was, is, did, memory }: Moment): Found {
  if (!is.phone) return [];
  const { trail } = memory;
  if (did.World || did.Resize || did.Restart) {
    trail.length = 0;
    return [];
  }
  if (place(was) === place(is)) return [];
  if (!did.Back) {
    trail.push(was);
    if (trail.length > 20) trail.shift();
    return [];
  }
  const from = trail.pop();
  if (!from) return [];
  const top = was.state.layers[was.front] ?? "";
  if (place(from) !== place(is)) {
    trail.length = 0;
    if (rooted(was) && is.state.layers[0] === "list") return [];
    return [[`elsewhere from ${top}`, `Back from "${top}" leads to ${place(is)}, and one came from ${place(from)}.`]];
  }
  const stays = listed(is).some((n) => Math.abs((from.by.get(n.id)?.at[1] ?? Infinity) - n.at[1]) <= 2);
  if (stays) return [];
  for (const c of from.state.scrolls) {
    const now = is.state.scrolls.find((d) => d.id === c.id);
    if (now && Math.abs(now.at - Math.min(c.at, now.most)) > 1.5)
      return [[`scroll from ${top}`, `Back from "${top}": the page was scrolled to ${c.at.toFixed(0)} and is now at ${now.at.toFixed(0)}.`]];
  }
  return [];
}
