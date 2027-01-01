import { always } from "@antithesishq/bombadil";
import { extract } from "@antithesishq/bombadil/external";
import { fresh } from "./hand.ts";
import { type Rule, judge } from "./judge.ts";
import known from "./known.json";
import type { Fault, State } from "./see.ts";

const memory = fresh();

const faults = extract((state: State): Fault[] => judge(memory, state));
faults.setStateKeyBehavior("excluded");

const KNOWN = new Set((known as { rule: string; key: string }[]).map((k) => `${k.rule} ${k.key}`));

export const never = (rule: Rule) =>
  always(() => !faults.current.some((f) => f.rule === rule && !KNOWN.has(`${f.rule} ${f.key}`)));

export const neverThis = (rule: string, key: string) =>
  always(() => !faults.current.some((f) => f.rule === rule && f.key === key));
