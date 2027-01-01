import {
  type Box,
  type Node,
  type Scene,
  type Text,
  above,
  called,
  common,
  holdsBox,
  layerOf,
  loose,
  plain,
  pressable,
  push,
  roller,
  round,
  shown,
  within,
  wordsIn,
} from "./see.ts";

type Found = [key: string, words: string][];

const naming = (n: Node) => `${n.role} ${n.session ? "session" : n.project ? "project" : plain(n.name)}`;

const scrolls = (s: Scene, up: string) => above(s, up, (n) => n.role === "scroll") !== undefined;

export function somethingIsCut(s: Scene): Found {
  const found: Found = [];
  for (const t of s.state.texts) {
    if (t.cut && shown(t.seen ?? t.at) && layerOf(s, t) === s.front && !scrolls(s, t.up)) {
      const of = above(s, t.up, pressable);
      found.push([`text ${of ? naming(of) : plain(t.text)}`, `"${t.text.slice(0, 80)}" is cut by an edge at ${t.at.map(round)}.`]);
    }
  }
  for (const n of s.state.nodes) {
    if (!pressable(n) || !shown(n.seen) || layerOf(s, n) !== s.front || scrolls(s, n.up)) continue;
    const [, , w, h] = n.at;
    if (n.seen[2] < w - 1.5 || n.seen[3] < h - 1.5)
      found.push([`node ${naming(n)}`, `${called(n)} is ${round(w)} by ${round(h)}, and only ${round(n.seen[2])} by ${round(n.seen[3])} of it is in sight.`]);
  }
  return found;
}

function crossing<T>(things: { box: Box; of: T; layer: string }[], least: number, meet: (a: T, b: T) => void) {
  things.sort((a, b) => a.box[1] - b.box[1]);
  for (let i = 0; i < things.length; i++) {
    const a = things[i]!;
    const end = a.box[1] + a.box[3] - least;
    for (let j = i + 1; j < things.length && things[j]!.box[1] < end; j++) {
      const b = things[j]!;
      if (a.layer !== b.layer) continue;
      const [x, y] = common(a.box, b.box);
      if (x > least && y > least) meet(a.of, b.of);
    }
  }
}

const ground = (s: Scene, n: { layer?: number; up: string }) => `${layerOf(s, n)} ${roller(s, n.up)}`;

const size = (n: Node) => n.seen[2] * n.seen[3];

const nested = (a: Node, b: Node) =>
  (holdsBox(a.seen, b.seen) && size(b) < size(a) * 0.5) || (holdsBox(b.seen, a.seen) && size(a) < size(b) * 0.5);

const extent = (n: Node) => `${n.role} ${n.at[2] > 100 ? "wide" : round(n.at[2])} by ${round(n.at[3])}`;

const family = (s: Scene, a: Node, b: Node) =>
  above(s, a.up, (n) => n.id === b.id) !== undefined || above(s, b.up, (n) => n.id === a.id) !== undefined;

export function twoThingsOverlap(s: Scene): Found {
  const found: Found = [];
  const things = s.state.nodes
    .filter((n) => pressable(n) && shown(n.seen) && !n.under)
    .map((n) => ({ box: n.seen, of: n, layer: ground(s, n) }));
  crossing(things, 2, (a, b) => {
    if (family(s, a, b) || nested(a, b)) return;
    found.push([
      s.phone ? [extent(a), extent(b)].sort().join(" + ") : [naming(a), naming(b)].sort().join(" + "),
      `${called(a)} at ${a.seen.map(round)} and ${called(b)} at ${b.seen.map(round)} lie on each other.`,
    ]);
  });
  return found;
}

export function wordsOverlap(s: Scene): Found {
  const found: Found = [];
  const things = s.state.texts
    .filter((t) => t.text.trim() !== "" && shown(t.seen ?? t.at) && !loose(s, t))
    .map((t) => ({ box: t.seen ?? t.at, of: t, layer: ground(s, t) }));
  crossing(things, 3, (a, b) => {
    const of = above(s, a.up, pressable) ?? above(s, b.up, pressable);
    found.push([
      of ? naming(of) : [plain(a.text), plain(b.text)].sort().join(" + "),
      `"${a.text.slice(0, 60)}" at ${a.at.map(round)} and "${b.text.slice(0, 60)}" at ${b.at.map(round)} lie on each other.`,
    ]);
  });
  return found;
}

export function wordsLieOnAButton(s: Scene): Found {
  const found: Found = [];
  const things = s.state.nodes.filter((n) => pressable(n) && shown(n.seen) && !n.under);
  for (const t of s.state.texts) {
    const box = t.seen ?? t.at;
    if (t.text.trim() === "" || !shown(box) || loose(s, t)) continue;
    const own = above(s, t.up, pressable);
    for (const n of things) {
      if (ground(s, n) !== ground(s, t) || (own && nested(own, n))) continue;
      const [x, y] = common(box, n.seen);
      if (x <= 3 || y <= 3 || t.up === n.id || above(s, t.up, (a) => a.id === n.id) || above(s, n.up, (a) => a.id === t.up)) continue;
      found.push([`words on ${naming(n)}`, `The words "${t.text.slice(0, 60)}" at ${box.map(round)} lie on ${called(n)} at ${n.seen.map(round)}.`]);
    }
  }
  return found;
}

export function wordsRunOut(s: Scene): Found {
  const found: Found = [];
  for (const t of s.state.texts) {
    const of = s.by.get(t.up);
    if (!of || of.role === "scroll" || of.role === "text" || loose(s, t) || t.at[3] > 30 || t.text.trim() === "" || !shown(of.at)) continue;
    const right = t.at[0] + t.at[2] - of.at[0] - of.at[2];
    const low = t.at[1] + t.at[3] - of.at[1] - of.at[3];
    const over = Math.max(right, low, of.at[0] - t.at[0], of.at[1] - t.at[1]);
    if (over > 2) found.push([naming(of), `"${t.text.slice(0, 60)}" at ${t.at.map(round)} runs ${round(over)} px out of ${called(of)} at ${of.at.map(round)}.`]);
  }
  return found;
}

const middle = (b: Box) => b[1] + b[3] / 2;

type Part = { box: Box; base: number | null; words: string };

export function aRowIsCrooked(s: Scene): Found {
  const found: Found = [];
  const parts = new Map<string, Part[]>();
  for (const t of s.state.texts) {
    const of = above(s, t.up, pressable);
    if (of && t.text.trim() !== "" && shown(of.seen)) push(parts, of.id, { box: t.at, base: t.base, words: `"${t.text.slice(0, 40)}"` });
  }
  for (const n of s.state.nodes) {
    if (n.role !== "sign" && n.role !== "image") continue;
    const of = above(s, n.up, pressable);
    if (of && shown(of.seen) && shown(n.at) && n.at[3] <= 32) push(parts, of.id, { box: n.at, base: null, words: `sign "${n.name}"` });
  }
  for (const n of s.state.nodes) {
    const of = pressable(n) ? above(s, n.up, pressable) : undefined;
    const all = of && parts.get(of.id);
    if (all && shown(n.seen) && lines(wordsIn(s, of.id)) === 1) all.push({ box: n.at, base: null, words: called(n) });
  }
  for (const [id, all] of parts) {
    const of = s.by.get(id)!;
    for (let i = 0; i < all.length; i++)
      for (let j = i + 1; j < all.length; j++) {
        const [a, b] = [all[i]!, all[j]!];
        if (common(a.box, b.box)[1] < Math.min(a.box[3], b.box[3]) * 0.6) continue;
        const off = Math.abs(middle(a.box) - middle(b.box));
        if (off <= 1.5) continue;
        if (a.base !== null && b.base !== null && Math.abs(a.base - b.base) <= 1.25) continue;
        if (Math.max(a.box[3], b.box[3]) > 1.9 * Math.min(a.box[3], b.box[3])) continue;
        found.push([naming(of), `In ${called(of)} ${a.words} and ${b.words} are ${off.toFixed(1)} px apart in height.`]);
        i = all.length;
        break;
      }
  }
  return found;
}

const lines = (words: Text[]) => new Set(words.map((t) => round(t.at[1] / 4))).size;

export function rowsDiffer(s: Scene): Found {
  const found: Found = [];
  const first = new Map<string, Node>();
  for (const n of s.state.nodes) {
    if (n.role !== "row" && above(s, n.up, (a) => a.role === "menu") === undefined) continue;
    const menu = above(s, n.up, (a) => a.role === "menu");
    if (!pressable(n) || !shown(n.at) || (n.role !== "row" && menu && n.at[2] < menu.at[2] * 0.7)) continue;
    const kind = `${n.up} ${n.role} ${n.session ? "session" : n.project ? "project" : ""} ${lines(wordsIn(s, n.id))}`;
    const other = first.get(kind);
    if (!other) first.set(kind, n);
    else if (Math.abs(other.at[3] - n.at[3]) > 1)
      found.push([
        `${n.role} ${n.session ? "session" : n.project ? "project" : "plain"}`,
        `${called(other)} is ${round(other.at[3])} high and ${called(n)} ${round(n.at[3])}, and both are rows of one kind.`,
      ]);
  }
  return found;
}

export function tooSmallToTap(s: Scene): Found {
  if (!s.phone) return [];
  return s.state.nodes
    .filter((n) => pressable(n) && !n.off && shown(n.seen) && (n.at[2] < 43.5 || n.at[3] < 43.5))
    .map((n) => [`${n.role} ${Math.min(44, round(n.at[2]))} by ${Math.min(44, round(n.at[3]))}`, `${called(n)} is ${round(n.at[2])} by ${round(n.at[3])}, smaller than a finger needs.`]);
}

export function somethingLiesOutside(s: Scene): Found {
  const edge: Box = [0, 0, s.state.w, s.state.h];
  return s.state.nodes
    .filter((n) => pressable(n) && layerOf(s, n) === s.front && !scrolls(s, n.up) && shown(n.at))
    .filter((n) => !within(edge, [n.at[0], n.at[1]], 1.5) || !within(edge, [n.at[0] + n.at[2], n.at[1] + n.at[3]], 1.5))
    .map((n) => [naming(n), `${called(n)} at ${n.at.map(round)} reaches over the edge of a window of ${s.state.w} by ${s.state.h}.`]);
}


export function aNameIsSpelledOut(s: Scene): Found {
  return s.state.nodes
    .filter((n) => shown(n.seen) && /(?:^|\s)(?:\S\s){5,}/.test(n.name))
    .map((n) => [n.role, `${called(n)} is told to agents and screen readers letter by letter.`]);
}
