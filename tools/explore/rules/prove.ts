import { actions, extract, type ActionTemplate } from "@antithesishq/bombadil/external";
import { aPerson } from "./acts.ts";
import type { State } from "./see.ts";

const press = (id: string, button = "left") => ({ Press: { id, button } });
const key = (keys: string) => ({ Key: { keys } });
const type = (text: string) => ({ Type: { text } });
const phone: ActionTemplate[] = [press("ss0"), { Back: {} }, press("search")];
const desktop: ActionTemplate[] = [
  { Wait: { ms: 11000 } },
  { Hover: { id: "ss0" } },
  press("details"), press("details"),
  press("reply"), type("draft"), press("ss2"), press("ss0"),
  press("search"), type("ret"), type("ry"), key("ctrl+backspace"),
  type("again"), press("ss8", "right"), key("escape"),
  press("search"), key("ctrl+backspace"), key("escape"),
  { Scroll: { x: 120, y: 510, dy: -40 } },
  { Resize: { w: 1280, h: 4000 } },
  { World: { what: "question", session: "s0" } },
  { World: { what: "finish", session: "s0" } },
  { World: { what: "answer", session: "s0" } },
  { Wait: { ms: 1000 } },
  { Wait: { ms: 1000 } },
  { Resize: { w: 1280, h: 800 } },
];

let step = 0;
const next = extract((s: State) => (s.layout === "desktop" ? desktop : phone)[step++] ?? null);
export const walk = actions(() => next.current ? [next.current] : aPerson.generate());
