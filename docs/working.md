# Working on blud

One page on where things are, what an edit costs, and what to run. Times are from a 32-thread machine with Blood 0.0.23.

## Run this

| When | Command | Time |
|---|---|---|
| After every edit | `blood check` | 0.1 to 0.5 s |
| On the part you change | `blood test app/usage_tests.blood` | about 5 s |
| To see a phone screen | `tools/preview/look.sh SCRIPT OUTDIR` | about 5 s |
| To see the desktop app | `blood build --dev app.main -o dist/blud` | 3 s after an edit |
| To put it on a phone | `sh android/build.sh --fast` | about 10 s |
| Once, before a commit | `blood test app android line && sh android/check.sh` | about a minute |

- Set `BLOOD_CC="$PWD/vendor/wgpu/bin/clang"` once in your shell and leave it alone. A changed value throws away remembered test results.
- Always run plain `blood check`. `blood check app` keeps its own results, and going back and forth between the two costs 5 to 10 seconds each time.
- Test by file. A new `-k` name builds a test program of its own, which takes longer than all tests of `app` together.
- One `blood test` for each checkout at a time. A second one cancels the first.
- Each program has its own store: the preview tool and the phone build pass `--slot`. Without it, two programs throw out each other's work.
- A clean release build is fastest with `BLOOD_JOBS=12 BLOOD_JOBSERVER_SLOTS=12`.
- For a second checkout use `tools/tree.sh add NAME`, and `tools/tree.sh drop NAME` when you are done. Blood keeps its stores in `~/.cache/blood/v1/ws`, and removing a checkout alone leaves them there.

## What an edit costs

Changing what a function does rebuilds in 3 to 9 seconds. Adding a field or a variant to a type that `State` holds rebuilds nearly everything, about 40 seconds. So add all the fields and variants of a change in one go, first, and then write the functions.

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

## Orders between Blood and Java

`android/shell.blood` and `Shell.java`, and `android/core.blood` and `Core.java`, share numbers. Change both. `blood test android/orders_tests.blood` fails when a number is missing, moved or used twice.

## Before it counts as done

- Try phone work on an emulator with a real on-screen keyboard. The tests never show one.
- Several people at once: merge the shared branch at least every two hours, and right before changing a shared type.
