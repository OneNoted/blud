import * as hand from "./hand.ts";
import * as list from "./list.ts";
import * as menu from "./menu.ts";
import * as place from "./place.ts";
import { type Fault, type Scene, type State, look } from "./see.ts";
import * as words from "./words.ts";

const DEEDS = {
  aPressDoesNothing: hand.aPressDoesNothing,
  somethingDoesNotClose: hand.somethingDoesNotClose,
  scrollingPresses: hand.scrollingPresses,
  somethingStaysPressed: hand.somethingStaysPressed,
  thePhoneShowsAPointer: hand.thePhoneShowsAPointer,
  backDoesNotLeadOut: hand.backDoesNotLeadOut,
  anotherSessionOpens: hand.somethingOtherOpens,
  menusDiffer: hand.menusDiffer,
  typingGoesAstray: words.typingGoesAstray,
  searchLosesTheList: words.searchLosesTheList,
  aResultDoesNotSayWhy: words.aResultDoesNotSayWhy,
  aSearchMissesASession: words.aSearchMissesASession,
  theListJumps: words.theListJumps,
  aSessionIsMissing: words.aSessionIsMissing,
  newsIsSilent: words.newsIsSilent,
  itDoesNotRest: words.itDoesNotRest,
  aSessionIsListedTwice: list.aSessionIsListedTwice,
  aSessionStandsUnderAnotherProject: list.aSessionStandsUnderAnotherProject,
  aHeadingVanishes: list.aHeadingVanishes,
  aScrollRestsPastItsEnd: list.aScrollRestsPastItsEnd,
  backLosesThePlace: list.backLosesThePlace,
  aMenuIsEmpty: menu.aMenuIsEmpty,
  aMenuEntryIsGreyWithoutWords: menu.aMenuEntryIsGreyWithoutWords,
  aMenuEntryIsOutOfReach: menu.aMenuEntryIsOutOfReach,
  wordsAreLost: words.wordsAreLost,
  searchChangesMore: words.searchChangesMore,
  itWaitsWithoutWords: words.itWaitsWithoutWords,
};

const SIGHTS = {
  somethingIsCut: place.somethingIsCut,
  somethingLiesOutside: place.somethingLiesOutside,
  twoThingsOverlap: place.twoThingsOverlap,
  wordsOverlap: place.wordsOverlap,
  wordsLieOnAButton: place.wordsLieOnAButton,
  wordsRunOut: place.wordsRunOut,
  aRowIsCrooked: place.aRowIsCrooked,
  rowsDiffer: place.rowsDiffer,
  tooSmallToTap: place.tooSmallToTap,
  aNameIsSpelledOut: place.aNameIsSpelledOut,
};

export type Rule = keyof typeof DEEDS | keyof typeof SIGHTS;

const tidy = (rule: string, found: [string, string][]): Fault[] => {
  const keys = new Set<string>();
  const kept: Fault[] = [];
  for (const [key, text] of found) {
    if (keys.has(key)) continue;
    keys.add(key);
    kept.push({ rule, key, words: text });
  }
  return kept;
};

export function judge(memory: hand.Memory, state: State): Fault[] {
  const is: Scene = look(state);
  const faults: Fault[] = [];
  const tall = state.h > 2000;
  if ((state.settled !== false || state.active) && !tall)
    for (const [rule, see] of Object.entries(SIGHTS)) faults.push(...tidy(rule, see(is)));
  const was = memory.before;
  const did = state.did;
  if (was && did && !state.refused) {
    const moment: hand.Moment = { was, is, did, memory };
    for (const [rule, tell] of Object.entries(DEEDS)) faults.push(...tidy(rule, tell(moment)));
  }
  memory.before = is;
  return faults;
}

