# Working on blud

One page on where things are, what an edit costs, and what to run. Times are from a 32-thread machine.

## Run this

| When | Command | Time |
|---|---|---|
| After changing what a function does | `blood check` | 0.1 to 0.5 s |
| After adding a field, a variant or a parameter | `blood --slot near check FILES`, with the files you changed | 2 to 7 s |
| On the part you change | `blood test app/usage_tests.blood` | about 5 s |
| To see a phone screen | `tools/preview/look.sh SCRIPT OUTDIR` | 5 s after an edit, under 1 s when nothing changed |
| To see the desktop app | `blood build --dev app.main -o dist/blud` | 3 s after an edit |
| To put it on a phone | `sh android/build.sh --fast` | about 10 s |
| Once, before a commit | `blood test app android line & sh android/check.sh && wait $!` | about a minute |

- Set `BLOOD_CC="$PWD/vendor/wgpu/bin/clang"` once in your shell and leave it alone. A changed value throws away remembered test results.
- `--slot near` keeps the quick check in a store of its own. It sees the files you name and what they use, not who uses them, so finish with a plain `blood check`.
- Run the slow ones side by side: `blood check & tools/preview/look.sh SCRIPT OUTDIR && wait $!`. After a new field that takes 34 s instead of 62.
- Without `--slot near`, always run plain `blood check`. `blood check app` keeps its own results, and going back and forth between the two costs 5 to 10 seconds each time.
- Test by file. A new `-k` name builds a test program of its own, which takes longer than all tests of `app` together.
- One Blood process holds everything it translates until it ends ([upstream bug](https://github.com/anomalyco/blood/issues/3265)). A test of `android` reaches nearly the whole app and needs 4.7 to 5.7 GB, a test of `app` 2 to 2.7. Fewer workers, the interpreter, separate clang processes and `BLOOD_TEST_COHORT=0` were all tried on 27 December and do not lower that. So where a queue gives runs that only name test files less memory, start phone tests as `blood test android -k WORD`.
- One `blood test` for each checkout at a time. A second one cancels the first.
- Each program has its own store: the preview tool and the phone build pass `--slot`. Without it, two programs throw out each other's work.
- Builds are fastest with `BLOOD_JOBS=12 BLOOD_JOBSERVER_SLOTS=12`. Without them Blood allows one worker for each 3 GB of free memory, which is often one to three.
- `tools/clang` has to answer `-v` without linking anything. When it failed there, Blood stopped trusting the compiler and compiled all 294 parts again in every build: 18 s instead of 7 after changing one line. After changing it, copy it to `vendor/wgpu/bin/clang`. `--self-profile-json` on a build shows `obj_local_hits`.
- For a second checkout use `tools/tree.sh add NAME`, and `tools/tree.sh drop NAME` when you are done. If an idle checkout has exactly the same Blood code and a finished check, it copies the stores of that one: the first check takes 0.1 s instead of 19, and the first preview 4 s instead of 31. In a checkout that something else made, run `tools/tree.sh warm` before the first Blood command.
- Stores of a checkout with other code are not copied. With those, the first check took 34 to 38 s, which is slower than starting cold.
- Blood trims the compiled code that all checkouts share to 10 GB. Several checkouts fill that within an hour, and then each one compiles again what another pushed out. Set `BLOOD_CACHE_MAX_GB=40` for every Blood command on the machine, not only here.
- `cannot read safe package tree` means that the same trimming removed a package. Run `blood pkg fetch`.
- `android/build.sh` finds the NDK in `ndk/` inside the Android SDK. Set `ANDROID_NDK_HOME` only if it is somewhere else.

## What an edit costs

Changing what a function does rebuilds in 3 to 9 seconds. Adding a field or a variant to a type that `State` holds rebuilds nearly everything, about 40 seconds, and so does switching to a branch that did. So add all the fields and variants of a change in one go, first, and then write the functions.

Measured on 27 December with `blood check app`: nothing changed 0.5 s, one line in a function 1.8 s, a new parameter 1.6 s, one new field in `State` 24 s, because 2,933 of 10,743 definitions are checked again.

## What the compiler refuses most

About one check in six is refused. These come back most often:

- A view that is returned or kept, `view_escapes`: write `.clone()` where the value is kept, or return `view T from { x }`.
- `.to_owned()` does not exist: write `.clone()`.
- A parameter without `move` is only borrowed. Write `move` on it before you store or return it, and `.clone()` a value that you use again afterwards.
- A bare `.None`, `.Some(x)` or `[]` needs a type: `let x: Option<str> = .None`.
- A name that exists already, `duplicate_definition`: files of one package share a namespace, so look first with `blood map '*name*'`.

## Where things are

| Layer | What it holds | May use |
|---|---|---|
| `line/` | The phone's connection: finding a computer, staying connected, sending each thing once. No drawing, no `State` | nothing of ours |
| `app/`, plain parts | Reading and laying out: `thread`, `transcript`, `prose`, `diff`, `session`, `limits`, `spend`, `qr`, `icons` | each other |
| `app/`, features | One file of rules and one `_paint` file each: `inbox`, `palette`, `picker`, `usage`, `overview`, `lanes`, `changes` | the plain parts and `State` |
| `app/state`, `app/act` | Everything the app knows, and what each message does | the features |
| `app/scene`, `app/world`, `app/paint` | The desktop's stage and drawing | all of the above |
| `android/` | The phone: `phone` is its state, `act` its messages, `draw` its drawing. It shares the rules in `app/` | `app/`, `line/` |
| `android/java` | What only Android can do: sockets, camera, notifications, web pages, the keyboard | |
| `pkg/ui` | Blood's own UI package with our changes, listed in `pkg/README.md` | |

Names that don't explain themselves: `hunt` and `palette` are search, `peek` keeps the first sentence of a result, `ask` holds requests from agents, `alive` and `light` draw what an agent does right now, `sides` are the other computers on the phone, `hold` is the keyboard, `glass` is a browser or device an agent shares.

Read with `blood map 'app/usage.blood'` and `blood show blud.usage.page` before opening whole files. Several have more than 1,500 lines.

## Where to start

Three real changes were checked on 27 December: the parts that mattered were 9 to 17 % of the lines in the files they are in. So find the function first, then read around it.

| Task | Start in | Then |
|---|---|---|
| Usage, costs, limits | `app/usage.blood`, `app/usage_page.blood` (phone), `app/usage_paint.blood` (desktop, and the drawing helpers) | `app/usage_table.blood`, `app/usage_camps.blood` (limits by agent), `app/ledger.blood` (cost per project), `app/spend.blood`, `app/limits.blood`; one session: `app/tally.blood` |
| Pull requests, issues | `app/pulls.blood`, `app/pull_page.blood`, `app/issue_page.blood` | `app/pull_paint.blood`, `app/prose.blood` (Markdown) |
| The list of sessions | `app/inbox.blood`, `app/inbox_paint.blood` | `android/home.blood`, `android/sides.blood` (several computers) |
| A conversation | `app/thread.blood` (data), `app/transcript.blood` (rows) | `app/prose.blood`, `app/figures.blood`, `android/talk.blood` |
| Touch on the phone | `android/touch.blood`, `android/act.blood` | `android/phone.blood`, `android/draw.blood`, tests in `android/scroll_tests.blood`, `android/hold_tests.blood` |
| Several computers | desktop: `app/afar.blood`, `app/hosts.blood` | phone: `android/sides.blood`, one whole `State` for each computer |
| Settings, agents, rules | `app/settings.blood`, `app/setup.blood` | `android/settings.blood`, `android/setup.blood` |

Names that do not explain themselves: `seek` is search inside a session, `hunt` and `palette` search everywhere, `sift` is a filter, `things` are links, pictures, pages and files, `tend` is the regular tick, `lent` is something from another computer, `far` is that computer, `sides` are the other computers on the phone, `brow` is the phone's top bar, `camp` is one agent's accounts, `Paper` is a drawn page.

## How fast it runs

- `blood --slot gauge build tools/gauge --symbols -o dist/gauge-sym`, then `dist/gauge-sym replay DIR` flings through a saved conversation (`snapshot.json`, `page-N.json`, `sizes.tsv`) and lists the slowest frames and what arrived in them. It knows nothing about the graphics card.
- On a phone or an emulator the app writes to the log by itself: `adb logcat | grep blud`. Every 240 frames it says how long they took and why they were drawn (`drawn for`), and each frame over 24 ms says which step took the time (`slow frame`).
- `drawn for` must stop when nothing moves. If it goes on, something asks for frames that nobody needs.
- The first flings after an install are slow on an emulator, because it translates the app's code. Fling three times before you measure.
- `simpleperf record --app io.github.onenoted.blud` works with every build.

## Adding a page

1. The rules in `app/NAME.blood`, the desktop's drawing in `app/NAME_paint.blood`, the phone's in `android/NAME.blood`, the tests in `app/NAME_tests.blood`.
2. One field in `State` and one variant in `Msg` (`app/state.blood`), one arm in `app/act.blood`.
3. On the phone one variant in `Page` or `Over` (`android/phone.blood`), and its arms in `android/draw.blood` and `android/act.blood`.
4. An entry in search: `State.entries` in `app/act.blood`, and `ORDERS` in `android/find.blood`.

## Blood's version

No version is fixed anywhere. Builds use the newest Blood, `blood update` gets it, and `blood pkg update` brings its packages along. When a new release refuses something, fix that in a commit of its own.

## Text and fonts

- Measure text with `blud.type`: `wide`, `cells` and `fit` take the letters in use, which travel in the look as `s.look.letters`. Counting characters times a cell is only right for code.
- Code, changes, files, commands and terminals use the `CODE*` faces of `app/look.blood`, everything else the others.
- `app/letters.blood` holds the width of every letter of the text fonts. Make it again after changing a font file: `uv run --with fonttools python tools/letters.py assets/fonts app/letters.blood`.

## Orders between Blood and Java

`android/shell.blood` and `Shell.java`, and `android/core.blood` and `Core.java`, share numbers. Change both. `blood test android/orders_tests.blood` fails when a number is missing, moved or used twice.

## Before it counts as done

- Try phone work on an emulator with a real on-screen keyboard. The tests never show one.
- Several people at once: merge the shared branch at least every two hours, and right before changing a shared type.
