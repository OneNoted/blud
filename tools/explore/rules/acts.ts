import { actions, integer, string, type ActionTemplate } from "@antithesishq/bombadil/external";
import { extract } from "@antithesishq/bombadil/external";
import { type ActionGenerator, type Tree, branch, leaf } from "@antithesishq/bombadil/actions";
import { type State, above, look, plain, pressable, round, shown } from "./see.ts";

type Offer = {
  phone: boolean;
  deep: boolean;
  typing: string;
  again: string;
  kinds: { kind: string; ids: string[] }[];
  rows: string[];
  fields: string[];
  spots: [number, number, number][];
  searching: boolean;
  chosen: boolean;
  back: string[];
  words: string[];
  things: { session: string[]; computer: string[] };
  size: [number, number];
  home: [number, number];
};

let home: [number, number] | null = null;
let visited: string[] = [];

const offer = extract((state: State): Offer => {
  home ??= [state.w, state.h];
  const open = state.world.open;
  if (open !== "" && visited[0] !== open) visited = [open, ...visited.filter((v) => v !== open)].slice(0, 4);
  const s = look(state);
  const near = state.nodes.filter(
    (n) => (n.layer ?? s.front) === s.front && n.seen[2] >= 6 && n.seen[3] >= 6,
  );
  const kinds = new Map<string, string[]>();
  for (const n of near) {
    if (!pressable(n) && n.role !== "image") continue;
    const box = above(s, n.up, (a) => a.role === "menu" || a.role === "scroll")?.id ?? "";
    const kind = n.session ? "session" : n.project ? "project" : `${box} ${n.role} ${plain(n.name)}`;
    const ids = kinds.get(kind);
    if (ids) ids.push(n.id);
    else kinds.set(kind, [n.id]);
  }
  const spots = state.scrolls
    .map((c) => ({ c, n: s.by.get(c.id) }))
    .filter(({ c, n }) => n && c.most > 0 && shown(n.seen) && (n.layer ?? s.front) === s.front)
    .map(({ c, n }): [number, number, number] => [
      round(n!.seen[0] + n!.seen[2] / 2),
      round(n!.seen[1] + n!.seen[3] / 2),
      Math.max(40, round(c.view * 0.8)),
    ]);
  const words = new Set<string>();
  for (const o of [...state.world.sessions.map((x) => x.title), ...state.world.projects.map((x) => x.name)])
    for (const w of o.split(/\s+/)) if (/^[\p{L}\d-]{3,}$/u.test(w)) words.add(w);
  const pressed = state.did?.Press?.id ?? "";
  return {
    phone: s.phone,
    deep: s.front > 0 || (s.phone && state.layers[0] !== "list"),
    typing: near.find((n) => n.role === "field" && n.keys)?.text ?? "\u0000",
    again: near.some((n) => n.id === pressed) ? pressed : "",
    kinds: [...kinds].map(([kind, ids]) => ({ kind, ids })),
    rows: near.filter((n) => n.role === "row" || n.session || n.project).map((n) => n.id),
    fields: near.filter((n) => n.role === "field" && !n.off).map((n) => n.id),
    spots,
    searching: state.world.search !== "",
    chosen: state.did?.Key?.keys === "ctrl+a",
    back: near.filter((n) => n.role === "row" && n.session && n.session !== open && visited.includes(n.session)).map((n) => n.id),
    words: [...words].sort().slice(0, 40),
    things: {
      session: state.world.sessions.filter((x) => !x.settled).map((x) => x.id),
      computer: state.world.computers.map((x) => x.id),
    },
    size: [state.w, state.h],
    home,
  };
}).setStateKeyBehavior("excluded");

type Act = ActionTemplate;

const leaves = (of: Act[]): Tree<Act> => branch(of.map((a) => [1, leaf(a)]));
const act = (make: (o: Offer) => Tree<Act> | Act[]): ActionGenerator<Act> =>
  actions(() => make(offer.current));

const press = (id: string, button = "left"): Act => ({ Press: { id, button } });

const pressing = act((o) => branch(o.kinds.map(({ ids }) => [1, leaves(ids.map((id) => press(id)))])));

const again = act((o) => (o.again ? [press(o.again)] : []));

const clearing = act((o) =>
  o.searching && o.typing !== "\u0000" ? [{ Key: { keys: "ctrl+a" } }, { Key: { keys: "backspace" } }, { Key: { keys: "backspace" } }] : [],
);

const returning = act((o) => o.back.map((id) => press(id)));

const deleting = act(() => [{ Key: { keys: "backspace" } }]);

const asking = act((o) => [
  ...o.rows.map((id) => (o.phone ? { Hold: { id } } : press(id, "right"))),
]);

const leaving = act((o) =>
  o.phone ? [{ Back: {} }] : o.deep ? [{ Key: { keys: "escape" } }] : [],
);

const pointing = act((o) =>
  o.phone ? [] : o.kinds.flatMap(({ ids }) => ids.slice(0, 3).map((id) => ({ Hover: { id } }))),
);

const scrolling = act((o) =>
  [...o.spots, [round(o.size[0] / 2), round(o.size[1] / 2), 200] as [number, number, number]].flatMap(([x, y, far]): Act[] =>
    o.phone
      ? [
          { Swipe: { from: [x, y + 60], to: [x, integer([Math.max(1, y - 200), y + 40])], ms: integer([60, 400]) } },
          { Swipe: { from: [x, y - 60], to: [x, integer([Math.max(1, y - 40), y + 200])], ms: integer([60, 400]) } },
        ]
      : [{ Scroll: { x, y, dy: integer([20, far]) } }, { Scroll: { x, y, dy: -far } }, { Scroll: { x, y, dy: -40 } }],
  ),
);

const typing = act((o) => {
  if (o.typing === "\u0000") return o.fields.map((id) => press(id));
  const type = (text: Act): Act => ({ Type: { text } });
  return branch([
    [4, leaves(o.words.map(type))],
    [3, leaves(o.words.flatMap((w) => [1, 2, 3].map((n) => type(w.slice(0, n).toLowerCase()))))],
    [2, leaf(type(string({ Regexp: "[a-z]{1,8}( [a-z]{1,6})?" })))],
    [1, leaf(type(string({ Regexp: "[äöüßéåñøçğ]{2,6}|[\"'()*:/#]{1,3}|[0-9]{1,5}|[日本語テスト]{1,4}" })))],
    [o.typing ? 6 : 0, leaves(["backspace", "ctrl+a", "ctrl+backspace", "left", "home"].map((keys) => ({ Key: { keys } })))],
    [o.typing ? 2 : 0, leaf({ Key: { keys: "delete" } })],
    [o.typing ? 1 : 0, leaf({ Key: { keys: "enter" } })],
  ]);
});

const KEYS = [
  "ctrl+k", "ctrl+p", "alt+s", "ctrl+shift+f", "ctrl+shift+k", "f1", "ctrl+n", "ctrl+t", "ctrl+w", "ctrl+shift+t", "ctrl+j", "ctrl+d", "ctrl+,",
  "alt+m", "f2", "ctrl+shift+s", "ctrl+shift+p", "ctrl+shift+[", "ctrl+shift+]", "alt+o", "alt+p", "alt+g", "alt+f", "alt+i", "alt+v", "alt+enter",
  "tab", "shift+tab", "up", "down", "pageup", "pagedown", "enter", "escape",
];

const keying = act((o) =>
  o.phone
    ? []
    : KEYS.map(
        (keys) => ({ Key: { keys } }),
      ),
);

const living = act((o) =>
  branch([
    [4, leaves(o.things.computer.flatMap((computer) => ["offline", "online", "slow"].map((what) => ({ World: { what, computer } }))))],
    [8, leaves(o.things.session.flatMap((session) => ["answer", "question", "finish", "fail"].map((what) => ({ World: { what, session } }))))],
    [o.things.session.length > 6 ? 1 : 0, leaves(o.things.session.flatMap((session) => ["settle", "gone"].map((what) => ({ World: { what, session } }))))],
    [1, leaf({ World: { what: "new" } })],
  ]),
);

const resizing = act((o) => {
  const [w, h] = o.home;
  const back: Act = { Resize: { w, h } };
  if (o.size[0] !== w || o.size[1] !== h) return [back];
  const tall: Act = { Resize: { w, h: 4000 } };
  return o.phone
    ? [tall]
    : [tall, { Resize: { w: integer([640, 1900]), h: integer([480, 1200]) } }];
});

const waiting = act(() => [{ Wait: { ms: 1000 } }, { Wait: { ms: 5000 } }, { Wait: { ms: 11000 } }]);

const restarting = act(() => [{ Restart: {} }]);

export const aPerson = act((o) =>
  branch([
    [24, pressing.generate()],
    [10, again.generate()],
    [30, clearing.generate()],
    [o.chosen ? 300 : 0, deleting.generate()],
    [14, returning.generate()],
    [10, asking.generate()],
    [o.deep ? 24 : 4, leaving.generate()],
    [5, pointing.generate()],
    [12, scrolling.generate()],
    [o.typing === "\u0000" ? 12 : o.typing === "" ? 60 : 20, typing.generate()],
    [6, keying.generate()],
    [8, living.generate()],
    [o.size[0] === o.home[0] && o.size[1] === o.home[1] ? 3 : 10, resizing.generate()],
    [5, waiting.generate()],
    [1, restarting.generate()],
  ]),
);
