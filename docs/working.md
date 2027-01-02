# Working on blud

What the code cannot tell you. For everything else: `blood map front/state.blood`, `blood show front.parcel.Parcel`.

| When | Command |
|---|---|
| Once | `tools/setup.sh`, then `export BLOOD_CC="$PWD/vendor/wgpu/bin/clang" BLOOD_CACHE_MAX_GB=40 BLOOD_JOBS=12 BLOOD_JOBSERVER_SLOTS=12`. A changed value throws results away |
| After an edit | `blood check front` |
| The part you change | `blood test front/parcel_tests.blood` |
| Before a commit | `blood check`, `blood test front t3 wire line next works hand phone` and the packages you touched |
| See it | `blood build --dev look.main -o dist/eye`, then [the look tool](#looking-at-it) |
| Run it | `blood build --dev next.main -o dist/blud`, `BLUD_FONTS=assets/fonts dist/blud`. `BLUD_DEMO=1` opens made-up sessions |
| Phone | `TMPDIR=$scratch sh phone/build.sh --fast`, `sh phone/check.sh` |
| Let it look for faults by itself | `tools/explore/run.sh [desktop\|phone] [MINUTES]`, then [what it found](#letting-it-explore) |
| Dead code | `blood lint --dead --entry next.main --entry look.main` |
| A second checkout | `tools/tree.sh add NAME`, later `tools/tree.sh drop NAME` |
| Release | `tools/release.sh [--dry-run] VERSION NEWS [NOTES]` on a commit of main, see [releases](#releases) |

The program opens your real sessions. Set `BLUD_READ_ONLY=1` whenever a script drives it, and give it its own `BLUD_CONFIG` and `BLUD_RUN`. Then it holds back everything `t3.say.changes` names, streams too. A new request that changes something belongs into that list.

One `blood test` per checkout at a time, a second one cancels the first. A new field or variant in `State` checks nearly everything again, so add all of a change in one go. The compiler refuses most often: a borrowed view that is kept (`.clone()`), a parameter that is stored without `move`, `.None` and `[]` without a type, a name that exists in another file of the namespace.

## How it is put together

`next` opens the window and starts everything. `front` keeps the state and draws. `t3` says what T3 Code says. `line` stays connected, keeps what has not been sent yet and decides about several computers, with no rights of its own, so the phone uses it too. `wire` carries its bytes. `works` turns the front's jobs (`front.plate.Job`) into pictures. `hand` is what the phone shows instead of the desktop's window: its own way through the app, its bar, sheets and search, drawn from the same `front`. `phone` is the Android app around both. `pkg` knows nothing of blud.

- Text and rows are laid out in `State.settle`, before drawing. `draw` only paints, parents before children. Two children with the same name in one parent are drawn once.
- Colours come from the service `front.look.Skin`, letter widths from `front.ink.Letters`. A test provides both.
- A message leaves through `State.post` and nothing else. Its `front.parcel.Parcel` lives from Enter until T3 Code shows the message, and survives an end of the program.
- Everything people write outside a reply lives in `s.slips.drafts` under a name, remarks on lines in `s.board.own`, answers to an agent's questions in `s.asks.drafts`. `front/drafts.blood` keeps all of it. A new place to write needs a name there, a place where the pen sign shows that it waits (`State.waits_unsent`), and a test in `front/written_tests.blood` that quits in the middle. Keys and passwords never get a name.
- One reader for each kind of words: filters in `front/query.blood`, times in `front/when.blood`, limits in `front/limits.blood`, links in `front/links.blood`, names of accounts in `front.spent.brief`.
- `State.leap(chat, entry, words, nth)` is the one way to jump to a place in a conversation. It reads older parts, opens the turn and lands.
- `State.inspect` is what a press on anything calls: the pop-up, or beside with Ctrl, the middle button or a line number. `State.put_beside` is the pane alone. The pop-up shows the views of a pane with the leaf `POPPED` (`front/viewer_card.blood`), so a view never asks which of the two it stands in.
- A file put into the words of a message is T3 Code's own link (`t3.say.refs`), and the text is what counts: `Box.ties` takes a chip away when its link is gone and brings it back with undo. `t3.say.with_kept` leaves links where they stand and adds only the missing ones at the end.
- Pages of one session are tabs of the kind `Tab.Of { session, page }` on the same part as the pages of the window. They lay out only what is in sight, so add no loop over all rows to drawing.
- Agents are gathered in `front.mates.gather` and nowhere else, and `t3.crew.Agent.stop` decides how one is stopped. In `t3/list.blood` `parent` means an agent of a session and `beside` a side chat. A plain fork is a session like any other.
- Handlers go beside an element, not inside it: `v.on_input` in the body of a `v.stack` hears nothing.
- What can be done with a thing stands in one place, `front/about.blood` for what stands in a conversation and `front/about_list.blood` for sessions, projects and groups. A menu is opened for a `front.about.Topic`, never for a row or a tab. An entry that cannot be used is left out. It is only dimmed while it waits for something, and then it says for what.
- The list (`front/list.blood`) holds still under the hand, but only against news. Whatever a person changes in it ends with `State.arranged`, and then it takes effect with the next picture. Within a project `front.list.class` orders it: pinned, needs you, the rest.
- Real commands arrive empty and are often done 20 to 600 ms after their text. That is why `front.stage` stands between events and layout.
- What matches what somebody typed is decided in `front/match.blood` alone: each word starts or sits in the name, a description counts from the start of its words, loose letters count for file paths only. The finder, the sidebar, menus and every filter ask it. Results that arrive late (`front.pick.Late`) go below the ones that are there and never move them.
- Every key goes through `State.typed`, which decides by what is open and never by which element had the focus. `front/keys.blood` is the one table of actions: settings, finder, hints and the `:` line read it.
- Every place to write is a `front.pen.Pen` named in `front.Field` (`front/field.blood`). Keys, letters, the mouse, the input method and what is pasted reach it through `State.field_hears`, `State.field_typed` says what follows, and `draw_pen` paints it. The one exception is `front.Veiled`, whose bytes are wiped.
- Only one selection exists (`front/picks.blood`). What it copies comes from `Sheet.taken`: whoever lays text says with `Sheet.lead` what stands before it in the source or is not copied, and with `Sheet.copies` what has a copy sign. Copy through `State.copied_at`, so that the sign turns into a check.
- What is copied from a reply box goes out as plain words, and `State.bag` (`front/bag.blood`) remembers the text with its links and the files that belong to it. It counts only while the clipboard holds exactly those words. Every box gets keys, uploads and sheets of its own.
- Settings are lines in `front.config.rules`, `name = value` in the file. The settings page and `blud set` read them from there.
- Whoever adds a way to answer a request or to change access calls `State.bars` or `State.widens` first. What cannot be taken back asks through `State.ask_sure`.
- The threads of `next.main` together capture as many values as Blood 0.0.30 bears. One more and the last `fork` is refused with `UseUninit`, so hand a new one over inside a value that is captured already.

## Looking at it

`look` needs no window. `eye record` saves your real sessions under `~/.cache/blud/eye` once (never commit them), `world` as the first verb replaces them with invented ones. Then:

```sh
SIZE=1720x1000 OUT=a.png BLUD_FONTS=assets/fonts eye "world; wait 600; login; film 40; click 'Worked 56 s'; wait 240; shot"
```

Time is set by the script, so every picture of a movement can be seen. Verbs are in `pkg/eye/script.blood` and `tools/look`.

| To | Verbs |
|---|---|
| See | `shot`, `film N` (N pictures in a row), `crop`, `zoom`, `text`, `find`, `see` (names and places, as agents see them), `parts` (how much of a picture is our own drawing), `cost`, `presses` (how long the slowest press took) |
| Prove that nothing jumps | `track NAME; ...; path` |
| Make a film | `reel PATH` writes sixty raw pictures a second with the pointer drawn in, `title 'words'` sets a caption, `reel` alone ends it, ffmpeg does the rest |
| Judge movement | `eye live NAME SECONDS` records a session with its real timing, `replay [MS]` as the first verb plays it back, `EYE=folder` keeps recordings apart |
| Play a conversation | `login`, `filters [run]`, `agent [PICTURE...]`, `lumps`, `say 'Markdown'`, `tell FILE [STEP MS]`, `sent PATH...`, `show PATH[:LINE]`, `page ID [HEIGHT] [TITLE]` with `KEPT=folder`, `slow MS`, `counted [shares]` |
| Be asked | `ask KIND` (`inline`, `one`, `many`, `several`, `preview`, `later`, `run`, `long`, `odd`, `change`, `offers`, `hooks`, `secret`, `fields`, `link`, `machine`, `move`, `report`), then `child` or `old`, and the troubles `ask stop`, `elsewhere`, `dead`, `held`, `mute` |
| Open a page | `turn overview`, `projects`, `pulls`, `usage`, `settings`, then `empty`, `refused`, `silent`, `stuck` or `off` |
| Press and type | `click`, `drag`, `keys '<leader>ff' [MS]`, `vim on`, `vims`, `part model` (`knobs`, `access`, `add`, `fill`, `project`, `place`, `base`), `paste [picture] PATH`, `paste 'words'` |
| Draw | `draw loop X,Y RX,RY [MS]`, `draw arrow X,Y X,Y [MS]`, `line`, `cross`. `did: sees` says what was found |
| Work with git and pull requests | `git`, `git behind 2`, `git refuse push_rejected_by_remote`, `board`, `board fails`, `runs`, `draft`, `refuse 'words'`. `afar` puts the session in front on an invented other computer |
| Use a terminal | `term` is an invented shell |
| Share a browser or device | `webs A.png B.png`, then `agent`, `you`, `only`, `clicks X Y`, `asks prompt`, `options X Y`, `file`, `setup`, `dark [CODE]`, `phone C.png` |
| Sign in | `signs code`, `key`, `plain`, `asks`, `screen` |
| Meet others and limits | `crew N [deaf]` agents and a workflow, `guest [NAME 'words']`, `jobs N [user]`, `waits [held]`, `plan`, `prep [fails]`, `limit out`, `limit soon`, `guess ['WORDS']`, `crowd [limit]` all at once, `olds`, `olds groups`, `olds limit`, `olds off` old sessions, `computers` two more |
| Show more kinds of things | `app ['server']`, `table [ROWS]`, `shifts [going]` a conversation that changed its model and its context, `long` a command that writes for a while, `deep` an older part, `right X,Y` the right button |
| Restart | `again` saves, forgets and restores everything, `state` prints what every session holds |
| Look at the phone | `phone` |

What would be sent is printed as `did: sends`, every request as `did: asks`. `LOOK_CONFIG=file` takes a real `server.getConfig`, `LOOK_HOME=folder` another home folder, `LOOK_BARE=1` pretends that no tool is installed, `LOOK_SAVES` is where saved files go, `breaks N` lets the line break N times. `LOOK_DOOR=folder` connects to a T3 Code server of your own, whose home is that folder. Everything pressed is then really sent, `raw TAG PAYLOAD` sends one request and prints the answer, and it refuses your own home.

## Letting it explore

`tools/explore/run.sh phone 10` uses blud like a person for ten minutes: it presses, holds, scrolls, types, goes back, lets computers go away and agents ask, and after every step it checks rules a person would say. It needs no window, no server and no sessions of yours. [Bombadil](https://github.com/antithesishq/bombadil) picks the steps and shrinks what it finds. The minutes cover both, a third goes to shrinking. It ends with 1 when it found something new.

- What it found is in `dist/explore/LAYOUT.json`, with the steps that lead there, the seed, a trace and a picture. `bombadil trace --screenshots FOLDER TRACE` shows every step. The program itself is at `~/.cache/blud-explore`.
- The rules are in `tools/explore/rules`, one function each, and say in a sentence what is wrong. They see only what is drawn and what the world knows, never a name from the code. `acts.ts` chooses what to do next.
- A new rule needs its name in `hunt.ts` and a defect of the same name in `stand.py`, a toy client of two hundred lines. `tools/explore/run.sh prove` plays the toy with every defect in turn. A rule that misses its own defect, or complains about the sound toy, fails. Each run starts with the same few steps for its layout, then Bombadil chooses freely.
- To run one case, use `tools/explore/run.sh prove desktop 2 good` or `tools/explore/run.sh prove desktop 3 searchLosesTheList`. The seed chooses the sessions. To repeat the exact steps, use the command printed on failure with `--reproduce`. For a GitHub run, unpack the `prove-traces` artifact into `dist/explore/prove/` first.
- A fault that is known and waits for its repair goes into `rules/known.json` as `{"rule": "...", "key": "..."}`, both as printed. Take it out with the repair, never to make a run pass.
- A rule that complains wrongly is repaired in the rule. Look at the picture first.
- `EXPLORE_SEED` starts at another seed, `EXPLORE_JOBS` sets how many run at once (4), `BLUD_EXPLORE` takes a driver that is built already.

## The phone's own interface

The phone shares what blud knows and how a conversation, a page or a picture looks. It does not share the desktop's layout: no panes, tabs, menus at the pointer or tools beside each other.

- **One way in, one way back.** `hand.Hand.trail` is the list of steps from the sessions to what is on screen. Opening something adds a step, Back takes one away, and the sessions are always the first. A file, a terminal or a browser has its conversation before it. Unfolded, the last two steps stand side by side, and what is chosen in the list takes the place of the right half. Folding keeps the half that was used last. What closes a tab or leaves a session writes it into `State.left`, and the trail drops those steps.
- **Inside a page** Back leads to its list first. A page says with `front.hub.crumb` that it shows one thing out of a list. The desktop draws that as a button, the phone uses its own header.
- **Everything that can be chosen comes in a sheet from below** (`hand/sheet.blood`), also what the desktop shows in a menu. Only what is suggested while writing stands above the box, because a sheet would take the keyboard away. Holding something opens what can be done with it, `front/about.blood` and `front/about_list.blood` say what that is.
- **A finger needs 44 units.** The constructors in `front/hub.blood` (`button`, `icon`, `dye`, `field`, `segment`, `switch_`, `Pour.row`) ask `front.ink.Letters.fingers()` and give every control of a page its size. Never write a size by hand, `front.hub.fit(mouse, finger)` is there for what lies around. `front/reach.blood` widens the touch areas by the last few units. `front/finger_tests.blood` walks over every page.
- **A touch waits 90 ms** before it reaches what lies under it, so a scroll presses nothing (`phone.touches`).
- **The text field is Android's, the text is Blood's.** `phone/field.blood` gives the native field what the pen holds and hears what was typed. A hidden field that is met again starts empty and the first letter takes the place of the old value, so no old secret reaches a keyboard app.
- `POCKET=1 SIZE=366x836 eye "world; wait 600; back; wait 600; shot"` draws it folded, `SIZE=760x850` unfolded, `SHARP=1` at twice the pixels. `click 'More places'` presses by name, `held` holds at the pointer, `back` goes back, `write 'words'` types.

## Checks on GitHub

- Thirteen parts run side by side. `tools/test.sh list PART` names the tests of a part, and a test file that is in none or in two stops every part.
- A part is skipped when none of its files changed since it last passed. `.github/key.sh PART` prints these files. A file that no test reads belongs into its `aside`.
- Main keeps what the compiler remembers, and pull requests start from it. They never write it. Every part of main starts from nothing, so what it keeps never grows and no check of main rests on an older one.
- A test that runs for seconds goes into `front/long`. Its parts share one program and one state, up to 128 tests in the folder.
- The checks compile every program but link only the tests. Main links them: `ready.yml` the desktop program and the phone's library, `tools.yml` the look tool and the explorer. A red `tools.yml` does not hold up a release.
- What comes from another server lies in a second cache: tools, packages and the jars of the phone's checks. `.github/tools.sh` fetches it, and `.github/key.sh` names the files that decide its version. Anything new that a check downloads belongs there.

## Checking the phone

On a disposable emulator, build with `BLUD_PHONE_CHECKS=1 TMPDIR=$scratch sh phone/build.sh --fast` and install the resulting probe. Run `adb shell am instrument -w io.github.onenoted.blud.next/.HostCheck`. The expected result is `INSTRUMENTATION_CODE: -1`. This checks the worker after a failed first read, closing before the view is ready, the edge of a tool panel, isolated pages and a lost renderer. Only the side-by-side build accepts this switch.

Use a private server and invented sessions for these checks.

| Action | Expected result |
|---|---|
| Open a valid pairing link with the app stopped. Then try a spent code. | Confirmation stays up after loading. A refused code leaves no new computer. |
| Revoke the test phone’s session on the server. Select its computer, choose **Connect again** and enter a fresh link. | One computer, its original sessions and drafts, and a working connection. |
| Forget the computer while online. | The server no longer lists its sign-in. An older pairing without permission to sign out shows a warning. |
| In 0.52.1, queue a message offline, type a different draft and upgrade in place. | The message waits once and the draft stays editable. |
| Share text with a slow file, choose a session and tap Send during the copy. Stop and reopen the app. | One app and one recoverable message containing both parts. |
| Reply from a notification after a newer turn has finished. | The old reply is put aside in the right session. The current draft stays intact. |

## Movement

- **Pages are moved in one place, `front/roll.blood`.** It has four ways: `.By(d)` adds to where the page is going, `.To(y)` gives it a new goal, `.At(y)` puts it there at once (only for a hand that holds it), `shift` moves page and goal together when something above changes its height. `.By` and `.To` steer the same spring of Blood's `ui`, which keeps its speed when its goal changes. Nobody else calls `eph.scroll_by`: it ends the running spring, and that is felt as a jerk.
- `front/steer.blood` decides where a conversation wants to be and never moves it by itself. It follows the end until a hand turns it away, and again once the hand has come to rest close to the end.
- Desktop sheets share one place in `front/panels.blood`. Drop the old sheet when its replacement takes over. Place all the new rows at once, even if a row has the same name in both menus. A close starts where the last picture left off. Use `sheet_ink` for a moving sheet and `panel_back` for a local card that appears in place. Keep the ground solid whenever words show, and fade the shade with its sheet. Check the handover and a quick reversal one picture at a time as in `front/vim_tests.blood` and `front/row_menu_tests.blood`.
- Colours never flip. `State.dresses` blends from what is shown to what is wanted, and a theme in the menu is tried on only after the pointer has rested on it, so nothing can flash.
- Graphics drivers decide at the first picture whether a window can be see-through. So it always can, and while `see-through` is off `pkg/glass/back.c` tells the compositor that nothing shows through.
- Blood leaves out sideways wheels and swipes on Linux ([issue 687](https://github.com/anomalyco/blood/issues/687)). `pkg/glass/drop.c` takes them from the same pointer, `glass.swept` hands them to the scene as if they came from Blood. Once Blood delivers them, both go.
- Curves and lengths are in `front/gait.blood` and nowhere else. Time comes from `Clock.tick`, by the pictures that were drawn.
- A change of movement needs its path in a test, one number per picture, as in `front/roll_tests.blood`: no step against the direction, no jump in speed. Then the same with a real wheel in a hidden window.

## Messages

`front.prose.read` turns text into pieces, `front.prose.set` lays them out. Before Markdown is read, `front.extras.prepare` handles what Markdown does not know (footnotes, `<details>`, what Codex writes for its own window) and `front.maths.lift` takes the formulas out. `front.grid` lays tables, `front.chart` diagrams with Blood's `mermaid`, `front.folio` PDF pages. What opens and shuts inside a message has a key in `Folds.coded` (in a file `Paper.coded`) and its place in `Sheet.turns`, so that `front.slit` can let the text below slide.

`pkg/page` speaks to a headless Chromium, `pkg/page/engine` starts and ends it, `pkg/film` does the same for `ffmpeg`, `pkg/leaf` for PDF pages. `pkg/cell` puts each of them behind `bwrap` without network, home folder or environment, and with a memory limit.

`pkg/marks` reads a stroke against the picture (`Ground.mark` finds the thing meant, `burn` draws marks in, `told` and `note` say them in words). `front.easel` holds the pictures with marks, `front/marks_state.blood` the pen. The pixels live in `works.Studio` on a thread of its own. A picture is drawn in and uploaded only when somebody sends.

Apps of tool servers run in a frame of their own inside our page. `pkg/page/inner.blood` is the small script between them and only carries words, every rule is in `front/apps.blood`. Chromium has no network: every request stops at the door, and `works/web.blood` fetches what the app named, without cookies and without saying who asks. Pictures by web address (`front/looks.blood`) are fetched only after a press, and an agent cannot press for its owner.

`front/spread.blood` reads comma and tab files. T3 Code reads at most 1 MB of a file, so a longer one shows its start at once and is then fetched whole. `front/turned.blood` orders Hebrew and Arabic: runs stay in the order of the text and only their places change, so whoever maps a place to a letter goes through `front.ink.lies` and `front.ink.mirrored`.

## Computers, terminals, git, files

- A folder on another computer is written `ID~/path` in the front (`front.far.mark`), a session keeps its plain id, and `State.order` finds the computer from what the order names. `wire/keep` holds everything secret in `~/.local/state/blud`, nothing of it reaches `front`.
- `front/around.blood` is the switchboard for everything asked of a named computer. Whatever changes who reaches a computer calls `State.only_person` first. `line/near.blood` reads SSH settings and `tailscale status` without contacting anyone. To try it: `blood build fleetry.main`, then `fleetry look ssh=NAME wait=5000` with a `HOME` of your own.
- A terminal that is there is only ever looked at (`terminal.attach` without a folder): with another folder or environment T3 Code ends what runs in it. Blood's `ui.terminal` draws the cells, unchanged, and brings its own network and process code, which is why `front`, `works`, `next` and `look` name those rights.
- Git has one stream per folder in sight (`subscribeVcsStatus`), and whatever could lose work asks for a fresh look first. A session leaves its own copy with an answered command before the folder is removed.
- `front/compare.blood` keeps what a session compares with. T3 Code cuts a whole comparison at 120 KB and names the rest only, so those files come one by one as they get near, and it leaves changes in spaces out unless it is told not to. It counts marks in UTF-16 units.
- Local servers are looked for only while a menu with them or the overview of a session is open. On another computer a page comes through `wire/gate.blood`, which listens on 127.0.0.1, lets in only programs of the same user and carries every connection as a socket of its own. Nothing opens before `State.ask_sure` has said what is safe and what is not, and an agent cannot open one.
- `State.counts` is the only source of added and deleted lines: the list, the bar under the reply, the card and the view ask it. T3 Code compares two snapshots of a folder for a session, so files git ignores by now, what came with the base branch and the work of other sessions are in there. `State.fates` takes the first two out, and where others worked there is no number.
- The overview of a session (`front/brief.blood`) is a page like the others, drawn in its own pane: beside the text while there is room (`front.brief.beside`), over it otherwise, and as a page of its own on the phone. What belongs to one session goes in there before it gets a page or a menu.
- The card at the foot of a pane is one part for all writing that leaves the computer: `front/slip*.blood`. An issue is read in the same view as a pull request.
- `front/save.blood` decides what is saved under which name and how far it is, and has no rights. Whoever serves its jobs sets `State.saves.reach`, and only then the sign is there: `Disk` where files can be copied, `Line` where T3 Code has to be asked for them.
- `t3/cost.blood` works out prices from T3 Code's own daily sums, never from a list of ours. `front/spend.blood` asks for at most four at once.
- `front/ledger.blood` prices projects from the sessions themselves, started by a press and later only what changed. `front/paces.blood` counts speed from answers without tools.
- `t3/rank.blood` makes the same order keys as T3 Code: a smaller key stands higher. By day a place given by hand counts until something new happens in the session, among pins and in groups it stays. Colours and folded groups are ours alone.
- A message for later is a scheduled task that runs once in its session (`front/later.blood`).
- Problem reports: `pkg/glass/keep.c` keeps the log of this run and writes the last signal into it, `front/report.blood` decides what may leave. Only words from `STEPS`, names from the key table, known fault lines and numbers pass. A new message needs a word in `front.report.step`.
- Only tabs T3 Code runs on the server are streamed. Every picture is answered with an `ack` once it is drawn, that is how the server finds its pace. Android devices send H.264, which `pkg/film/live.blood` decodes with an end mark after each packet, and never with `-fflags nobuffer`, which drops the first ones.
- `next/door` is the socket of the command `blud`, `next/call` its command line. `front/steer_see` reads names and places from what was drawn, `front/steer_words` holds the commands, `front/steer_hand` the queue and the pointer.
- What an agent may do through `blud` is the table in `front/rights.blood` and nothing else: each request, command and setting of T3 Code has one need there (`Free`, `Others` for not its own session, `Full` for full access, `Person`), and what has none is for the person. `State.order_to` asks it for everything that leaves. `s.helm.who` names the agent only while its press or command is carried out (`acts_as`, `acted`), never in `settle`, so what the owner started goes on. A deed with a later step asks `State.may` for all of its steps before the first, and changes nothing when the answer is no. What an agent wrote into a field stays its own (`s.hub.hands`): whoever saves it, it is saved as the agent. `front/long/rights_tests.blood` goes through every key, button, menu, field and question as an agent, and lets T3 Code answer.
- Waiting messages lie in `~/.local/state/blud/waiting`, one file for each computer. The cache holds only what can be fetched again.

## Fonts and icons

- Our icons: edit `assets/signs.txt`, then `uv run --with fonttools --with skia-pathops python tools/signs.py assets/signs.txt assets/fonts/Signs.ttf front/sign.blood`.
- Formulas: `tools/maths.py` makes `Maths.ttf` from Lete Sans Math.
- Terminals: `uv run --with fonttools python tools/shell_fonts.py assets/fonts SymbolsNerdFontMono-Regular.ttf front/term_cover.blood`. Blood's window knows one spare font, so letters the code font lacks are left empty there and painted by `front/term_letters.blood`.

## Releases

Nothing in the code names the next version. A build says 0.0.0, and a release writes its version into the finished packages: `pkg/glass/stamp.c` is the place in the program, the manifest the one in the phone app. So one build of a commit serves any version.

- `.github/workflows/ready.yml` builds the packages of every commit on main, without a version and without a signature, and has GitHub attest them.
- `tools/release.sh VERSION NEWS` takes the packages from `dist/ready`, or else from GitHub, and then only with proof that this workflow built them from this very commit on main. If GitHub has none, it builds them here with Podman and the Android SDK. `tools/release.sh --prepare` does that ahead of time and needs GitHub for nothing but the source of a few dependencies.
- It refuses a commit that is not on main or whose content GitHub has not checked. `BLUD_CHECKED=COMMIT` says that you have checked it yourself.
- If the Nix package is there, its version and hash follow right after the release, as a commit on main.
- Everything goes into a draft, `latest.json` last. Phones and desktops see nothing until the draft is published with all of it. After a break, run the same command again.
- `--dry-run` signs with a temporary key, leaves the files in `dist/dry-run.*` and changes nothing outside.
