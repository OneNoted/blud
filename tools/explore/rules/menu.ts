import type { Found, Moment } from "./hand.ts";
import { type Node, type Scene, below, called, plain, pressable, round, shown, wordsIn, unsettled } from "./see.ts";

const menus = (s: Scene) => s.state.nodes.filter((n) => n.role === "menu" && shown(n.seen) && (n.layer ?? s.front) === s.front);

const entries = (s: Scene, menu: Node) => below(s, menu.id).filter(pressable);

export function aMenuIsEmpty({ is }: Moment): Found {
  if (unsettled(is)) return [];
  return menus(is)
    .filter((m) => entries(is, m).length === 0 && wordsIn(is, m.id).length === 0)
    .map((m) => [plain(m.name), `The menu "${m.name}" is open and empty.`]);
}

export function aMenuEntryIsGreyWithoutWords({ is }: Moment): Found {
  const found: Found = [];
  for (const m of menus(is))
    for (const n of entries(is, m)) {
      if (!n.off) continue;
      const words = new Set(wordsIn(is, n.id).map((t) => t.text.trim()).filter((t) => t !== ""));
      if (words.size < 2 && !/[,:.(]/.test(n.name)) found.push([plain(n.name), `${called(n)} in a menu cannot be pressed, and nothing says why.`]);
    }
  return found;
}

export function aMenuEntryIsOutOfReach({ is }: Moment): Found {
  const found: Found = [];
  for (const m of menus(is)) {
    const [x, y, w, h] = m.at;
    if (x < -1.5 || y < -1.5 || x + w > is.state.w + 1.5 || y + h > is.state.h + 1.5)
      found.push(["menu", `A menu at ${m.at.map(round)} reaches over the edge of a window of ${is.state.w} by ${is.state.h}.`]);
    const all = entries(is, m);
    const last = all.sort((a, b) => a.at[1] - b.at[1])[all.length - 1];
    const scrolls = is.state.scrolls.some((c) => c.most > 0 && (c.id === m.id || below(is, m.id).some((n) => n.id === c.id)));
    if (last && !scrolls && last.seen[3] < last.at[3] - 1.5) found.push(["last entry", `The last entry of a menu, ${called(last)}, is cut off and the menu does not scroll.`]);
  }
  return found;
}
