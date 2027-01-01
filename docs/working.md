# Working on blud

What the code cannot tell you. For everything else: `blood map front/state.blood`, `blood show front.parcel.Parcel`.

| When | Command |
|---|---|
| Once | `tools/setup.sh`, then `export BLOOD_CC="$PWD/vendor/wgpu/bin/clang" BLOOD_CACHE_MAX_GB=40 BLOOD_JOBS=12 BLOOD_JOBSERVER_SLOTS=12`. A changed value throws results away |
| After an edit | `blood check front` |
| The part you change | `blood test front/parcel_tests.blood` |
| Before a commit | `blood check`, `blood test front t3 wire line next works phone` and the packages you touched |
| See it | `blood build --dev look.main -o dist/eye`, then [the look tool](#looking-at-it) |
| Run it | `blood build --dev next.main -o dist/blud`, `BLUD_FONTS=assets/fonts dist/blud`. `BLUD_DEMO=1` opens made-up sessions |
| Phone | `TMPDIR=$scratch sh phone/build.sh --fast`, `sh phone/check.sh` |
| Dead code | `blood lint --dead --entry next.main --entry look.main` |
| A second checkout | `tools/tree.sh add NAME`, later `tools/tree.sh drop NAME` |
| Release | From a clean commit, `tools/release.sh --prepare VERSION` builds both packages with Podman and the Android SDK. Then `tools/release.sh [--dry-run] VERSION NEWS [NOTES]` signs and publishes them. A dry run uses a debug key and stops before committing |

The program opens your real sessions. Set `BLUD_READ_ONLY=1` whenever a script drives it, and give it its own `BLUD_CONFIG` and `BLUD_RUN`. Then it holds back everything `t3.say.changes` names, streams too. A new request that changes something belongs into that list.

One `blood test` per checkout at a time, a second one cancels the first. A new field or variant in `State` checks nearly everything again, so add all of a change in one go. The compiler refuses most often: a borrowed view that is kept (`.clone()`), a parameter that is stored without `move`, `.None` and `[]` without a type, a name that exists in another file of the namespace.

## How it is put together

`next` opens the window and starts everything. `front` keeps the state and draws. `t3` says what T3 Code says. `line` stays connected, keeps what has not been sent yet and decides about several computers, with no rights of its own, so the phone uses it too. `wire` carries its bytes. `works` turns the front's jobs (`front.plate.Job`) into pictures. `phone` is the Android app around the same `front`. `pkg` knows nothing of blud.

- Text and rows are laid out in `State.settle`, before drawing. `draw` only paints, parents before children. Two children with the same name in one parent are drawn once.
- Colours come from the service `front.look.Skin`, letter widths from `front.ink.Letters`. A test provides both.
- A message leaves through `State.post` and nothing else. Its `front.parcel.Parcel` lives from Enter until T3 Code shows the message, and survives an end of the program.
- Everything people write outside a reply lives in `s.slips.drafts` under a name, remarks on lines in `s.board.own`, answers to an agent's questions in `s.asks.drafts`. `front/drafts.blood` keeps all of it. A new place to write needs a name there, a place where the pen sign shows that it waits (`State.waits_unsent`), and a test in `front/written_tests.blood` that quits in the middle. Keys and passwords never get a name.
- One reader for each kind of words: filters in `front/query.blood`, times in `front/when.blood`, limits in `front/limits.blood`, links in `front/links.blood`, names of accounts in `front.spent.brief`.
- `State.leap(chat, entry, words, nth)` is the one way to jump to a place in a conversation. It reads older parts, opens the turn and lands.
- Pages of one session are tabs of the kind `Tab.Of { session, page }` on the same part as the pages of the window. They lay out only what is in sight, so add no loop over all rows to drawing.
- Agents are gathered in `front.mates.gather` and nowhere else, and `t3.crew.Agent.stop` decides how one is stopped. In `t3/list.blood` `parent` means an agent of a session and `beside` a side chat. A plain fork is a session like any other.
- Handlers go beside an element, not inside it: `v.on_input` in the body of a `v.stack` hears nothing.
- Real commands arrive empty and are often done 20 to 600 ms after their text. That is why `front.stage` stands between events and layout.
- Every key goes through `State.typed`, which decides by what is open and never by which element had the focus. `front/keys.blood` is the one table of actions: settings, finder, hints and the `:` line read it.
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
| Show more kinds of things | `app ['server']`, `table [ROWS]`, `long` a command that writes for a while, `deep` an older part, `right X,Y` the right button |
| Restart | `again` saves, forgets and restores everything, `state` prints what every session holds |
| Look at the phone | `phone` |

What would be sent is printed as `did: sends`, every request as `did: asks`. `LOOK_CONFIG=file` takes a real `server.getConfig`, `LOOK_HOME=folder` another home folder, `LOOK_BARE=1` pretends that no tool is installed, `LOOK_SAVES` is where saved files go, `breaks N` lets the line break N times. `LOOK_DOOR=folder` connects to a T3 Code server of your own, whose home is that folder. Everything pressed is then really sent, `raw TAG PAYLOAD` sends one request and prints the answer, and it refuses your own home.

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
- Local servers are looked for only while a menu with them is open. On another computer a page comes through `wire/gate.blood`, which listens on 127.0.0.1, lets in only programs of the same user and carries every connection as a socket of its own. Nothing opens before `State.ask_sure` has said what is safe and what is not, and an agent cannot open one.
- The card at the foot of a pane is one part for all writing that leaves the computer: `front/slip*.blood`. An issue is read in the same view as a pull request.
- `front/save.blood` decides what is saved under which name and how far it is, and has no rights. Whoever serves its jobs sets `State.saves.reach`, and only then the sign is there: `Disk` where files can be copied, `Line` where T3 Code has to be asked for them.
- `t3/cost.blood` works out prices from T3 Code's own daily sums, never from a list of ours. `front/spend.blood` asks for at most four at once.
- `front/ledger.blood` prices projects from the sessions themselves, started by a press and later only what changed. `front/paces.blood` counts speed from answers without tools.
- `t3/rank.blood` makes the same order keys as T3 Code: a smaller key stands higher. By day a place given by hand counts until something new happens in the session, among pins and in groups it stays. Colours and folded groups are ours alone.
- A message for later is a scheduled task that runs once in its session (`front/later.blood`).
- Problem reports: `pkg/glass/keep.c` keeps the log of this run and writes the last signal into it, `front/report.blood` decides what may leave. Only words from `STEPS`, names from the key table, known fault lines and numbers pass. A new message needs a word in `front.report.step`.
- Only tabs T3 Code runs on the server are streamed. Every picture is answered with an `ack` once it is drawn, that is how the server finds its pace. Android devices send H.264, which `pkg/film/live.blood` decodes with an end mark after each packet, and never with `-fflags nobuffer`, which drops the first ones.
- `next/door` is the socket of the command `blud`, `next/call` its command line. `front/steer_see` reads names and places from what was drawn, `front/steer_words` holds the commands, `front/steer_hand` the queue and the pointer.
- What an agent may do through `blud` is the table in `front/rights.blood` and nothing else: each request, command and setting of T3 Code has one need there (`Free`, `Others` for not its own session, `Full` for full access, `Person`), and what has none is for the person. `State.order_to` asks it for everything that leaves. `s.helm.who` names the agent only while its press or command is carried out (`acts_as`, `acted`), never in `settle`, so what the owner started goes on. A deed with a later step asks `State.may` for all of its steps before the first, and changes nothing when the answer is no. What an agent wrote into a field stays its own (`s.hub.hands`): whoever saves it, it is saved as the agent. `front/rights_tests.blood` goes through every key, button, menu, field and question as an agent, and lets T3 Code answer.
- Waiting messages lie in `~/.local/state/blud/waiting`, one file for each computer. The cache holds only what can be fetched again.

## Fonts and icons

- Our icons: edit `assets/signs.txt`, then `uv run --with fonttools --with skia-pathops python tools/signs.py assets/signs.txt assets/fonts/Signs.ttf front/sign.blood`.
- Formulas: `tools/maths.py` makes `Maths.ttf` from Lete Sans Math.
- Terminals: `uv run --with fonttools python tools/shell_fonts.py assets/fonts SymbolsNerdFontMono-Regular.ttf front/term_cover.blood`. Blood's window knows one spare font, so letters the code font lacks are left empty there and painted by `front/term_letters.blood`.
