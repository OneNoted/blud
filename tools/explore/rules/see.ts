export type Box = [number, number, number, number];

export type Node = {
  id: string;
  role: string;
  name: string;
  at: Box;
  seen: Box;
  on: boolean;
  off: boolean;
  hot: boolean;
  down: boolean;
  keys: boolean;
  text: string;
  up: string;
  layer?: number;
  under?: boolean;
  session?: string;
  project?: string;
};

export type Text = {
  text: string;
  at: Box;
  base: number;
  up: string;
  cut: boolean;
  short?: boolean;
  tip?: boolean;
  seen?: Box;
  layer?: number;
  under?: boolean;
};

export type Scroll = { id: string; at: number; most: number; view: number };

export type World = {
  computers: { id: string; name: string; online: boolean }[];
  projects: { id: string; name: string; computer: string }[];
  sessions: {
    id: string;
    project: string;
    computer: string;
    parent: string;
    title: string;
    state: string;
    settled: boolean;
  }[];
  open: string;
  unsent: string;
  search: string;
  results: string[];
};

export type Point = [number, number];

export type Action = {
  Press?: { id?: string; x?: number; y?: number; button?: string };
  Hold?: { id?: string };
  Drag?: { from: Point; to: Point; ms: number };
  Swipe?: { from: Point; to: Point; ms: number };
  Scroll?: { x: number; y: number; dy: number };
  Hover?: { id?: string };
  Type?: { text: string };
  Key?: { keys: string };
  Back?: {};
  Resize?: { w: number; h: number };
  Wait?: { ms: number };
  Restart?: {};
  World?: { what: string; computer?: string; session?: string };
};

export type State = {
  layout: string;
  w: number;
  h: number;
  now: number;
  settled?: boolean;
  layers: string[];
  nodes: Node[];
  texts: Text[];
  scrolls: Scroll[];
  world: World;
  asked: { tag: string; summary: string }[];
  said: string[];
  picture: string;
  did?: Action | null;
  refused?: string;
  pointer?: Point | null;
  drew?: number;
  active?: boolean;
  why?: string[];
  waits?: { tag: string; ms: number }[];
};

export type Fault = { rule: string; key: string; words: string };

export type Scene = {
  state: State;
  phone: boolean;
  front: number;
  by: Map<string, Node>;
  kids: Map<string, Node[]>;
  words: Map<string, Text[]>;
  shape: Map<string, string>;
  lines: string;
};

const PRESSED = new Set(["button", "row", "tab", "switch", "choice"]);

export const pressable = (n: Node) => PRESSED.has(n.role);

export const round = (n: number) => Math.round(n);

export const shown = (b: Box) => b[2] > 1 && b[3] > 1;

export const within = (b: Box, p: Point, slack = 0) =>
  p[0] >= b[0] - slack &&
  p[0] <= b[0] + b[2] + slack &&
  p[1] >= b[1] - slack &&
  p[1] <= b[1] + b[3] + slack;

export const common = (a: Box, b: Box): Point => [
  Math.min(a[0] + a[2], b[0] + b[2]) - Math.max(a[0], b[0]),
  Math.min(a[1] + a[3], b[1] + b[3]) - Math.max(a[1], b[1]),
];

export const plain = (words: string) =>
  words.replace(/\d+/g, "#").replace(/\s+/g, " ").trim().slice(0, 60);

export const called = (n: Node) => `${n.role} "${n.name.slice(0, 60)}"`;

export const layerOf = (s: Scene, n: { layer?: number }) => n.layer ?? s.front;

export function above(s: Scene, from: string, test: (n: Node) => boolean) {
  let at = s.by.get(from);
  for (let i = 0; at && i < 64; i++) {
    if (test(at)) return at;
    at = s.by.get(at.up);
  }
  return undefined;
}

export const inside = (s: Scene, n: { up: string }, id: string) =>
  above(s, n.up, (a) => a.id === id) !== undefined;

export function below(s: Scene, id: string): Node[] {
  const found: Node[] = [];
  const left = [...(s.kids.get(id) ?? [])];
  while (left.length > 0 && found.length < 4000) {
    const n = left.pop()!;
    found.push(n);
    left.push(...(s.kids.get(n.id) ?? []));
  }
  return found;
}

export function wordsIn(s: Scene, id: string): Text[] {
  const found = [...(s.words.get(id) ?? [])];
  for (const n of below(s, id)) found.push(...(s.words.get(n.id) ?? []));
  return found;
}

export function push<K, V>(map: Map<K, V[]>, key: K, value: V) {
  const list = map.get(key);
  if (list) list.push(value);
  else map.set(key, [value]);
}

export function look(state: State): Scene {
  const by = new Map<string, Node>();
  const kids = new Map<string, Node[]>();
  const words = new Map<string, Text[]>();
  const shape = new Map<string, string>();
  for (const n of state.nodes) {
    by.set(n.id, n);
    push(kids, n.up, n);
    if (shown(n.seen))
      shape.set(
        n.id,
        `${n.role}|${n.on ? 1 : 0}|${n.off ? 1 : 0}|${n.text}`,
      );
  }
  for (const t of state.texts) push(words, t.up, t);
  const lines =
    state.layers.join("/") +
    state.nodes
      .filter((n) => shown(n.seen))
      .map((n) => `${shape.get(n.id)}|${n.id}|${n.name}|${n.role === "field" && n.keys}|${n.at.map(round)}`)
      .join("\n") +
    state.texts.map((t) => `${t.text}|${t.at.map(round)}`).join("\n");
  return {
    state,
    phone: state.layout !== "desktop",
    front: state.layers.length - 1,
    by,
    kids,
    words,
    shape,
    lines,
  };
}

export const target = (s: Scene, did: Action): Node | undefined => {
  const id = did.Press?.id ?? did.Hold?.id ?? did.Hover?.id;
  return id === undefined ? undefined : s.by.get(id);
};

export const escapes = (did: Action) =>
  did.Back !== undefined || did.Key?.keys === "escape";

export const listed = (s: Scene): Node[] =>
  s.state.nodes
    .filter((n) => n.role === "row" && (n.session || n.project) && shown(n.seen))
    .sort((a, b) => a.at[1] - b.at[1]);

export const narrowed = (s: Scene) =>
  s.state.world.search !== "" || s.state.nodes.some((n) => n.on && n.role !== "row" && /^\d+( need you| working| new)?$/.test(n.name));

export const heading = (n: Node) => n.role === "row" && !n.session && !!n.project;

export const loose = (s: Scene, t: Text) =>
  t.under === true ||
  t.tip === true ||
  s.by.get(t.up)?.role === "field" ||
  (t.text.length > 1 && s.state.said.some((w) => w.includes(t.text))) ||
  (t.up === "" && s.state.nodes.some((n) => n.hot && n.name.startsWith(t.text)));

export const roller = (s: Scene, up: string) => above(s, up, (n) => n.role === "scroll")?.id ?? "";

export const holdsBox = (a: Box, b: Box) =>
  b[0] >= a[0] - 1 && b[1] >= a[1] - 1 && b[0] + b[2] <= a[0] + a[2] + 1 && b[1] + b[3] <= a[1] + a[3] + 1;

const WAITS = new Set(["connection", "request", "reply"]);

export const unsettled = (s: Scene) =>
  s.state.settled === false && !s.state.active && !(s.state.why?.length && s.state.why.every((w) => WAITS.has(w)));

export const quiet = (s: State) => s.asked.length === 0 && s.said.length === 0;

export const only = (did: Action) => Object.keys(did)[0] ?? "";
