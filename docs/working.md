# Working on blud

One page on where things are, what an edit costs, and what to run. Times are from a 32-thread machine with Blood 0.0.23.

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
- Let a `blood check` finish. With Blood 0.0.23, stopping one, also with `timeout`, makes every later test by file refuse with `cannot locate retired K2 definitions` ([#5311](https://github.com/anomalyco/blood/issues/5311)). A plain `blood check` that finishes repairs it.
- Without `--slot near`, always run plain `blood check`. `blood check app` keeps its own results, and going back and forth between the two costs 5 to 10 seconds each time.
- Test by file. A new `-k` name builds a test program of its own, which takes longer than all tests of `app` together.
- One `blood test` for each checkout at a time. A second one cancels the first.
- Each program has its own store: the preview tool and the phone build pass `--slot`. Without it, two programs throw out each other's work.
- A clean release build is fastest with `BLOOD_JOBS=12 BLOOD_JOBSERVER_SLOTS=12`.
- For a second checkout use `tools/tree.sh add NAME`, and `tools/tree.sh drop NAME` when you are done. If an idle checkout has exactly the same Blood code and a finished check, it copies the stores of that one: the first check takes 0.1 s instead of 19, and the first preview 4 s instead of 31. In a checkout that something else made, run `tools/tree.sh warm` before the first Blood command.
- Stores of a checkout with other code are not copied. With those, the first check took 34 to 38 s, which is slower than starting cold.
- Blood trims the compiled code that all checkouts share to 10 GB. Several checkouts fill that within an hour, and then each one compiles again what another pushed out. Set `BLOOD_CACHE_MAX_GB=40` for every Blood command on the machine, not only here.
- `cannot read safe package tree` means that the same trimming removed a package. Run `blood pkg fetch`.
- `android/build.sh` finds the NDK in `ndk/` inside the Android SDK. Set `ANDROID_NDK_HOME` only if it is somewhere else.

## What an edit costs

Changing what a function does rebuilds in 3 to 9 seconds. Adding a field or a variant to a type that `State` holds rebuilds nearly everything, about 40 seconds, and so does switching to a branch that did. So add all the fields and variants of a change in one go, first, and then write the functions.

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

## Adding a page

1. The rules in `app/NAME.blood`, the desktop's drawing in `app/NAME_paint.blood`, the phone's in `android/NAME.blood`, the tests in `app/NAME_tests.blood`.
2. One field in `State` and one variant in `Msg` (`app/state.blood`), one arm in `app/act.blood`.
3. On the phone one variant in `Page` or `Over` (`android/phone.blood`), and its arms in `android/draw.blood` and `android/act.blood`.
4. An entry in search: `State.entries` in `app/act.blood`, and `ORDERS` in `android/find.blood`.

## Text and fonts

- Measure text with `blud.type`: `wide`, `cells` and `fit` take the letters in use, which travel in the look as `s.look.letters`. Counting characters times a cell is only right for code.
- Code, changes, files, commands and terminals use the `CODE*` faces of `app/look.blood`, everything else the others.
- `app/letters.blood` holds the width of every letter of the text fonts. Make it again after changing a font file: `uv run --with fonttools python tools/letters.py assets/fonts app/letters.blood`.

## Orders between Blood and Java

`android/shell.blood` and `Shell.java`, and `android/core.blood` and `Core.java`, share numbers. Change both. `blood test android/orders_tests.blood` fails when a number is missing, moved or used twice.

## Before it counts as done

- Try phone work on an emulator with a real on-screen keyboard. The tests never show one.
- Several people at once: merge the shared branch at least every two hours, and right before changing a shared type.
