What the code cannot tell you. Everything else: `blood map 'app/usage/usage.blood'`, `blood show blud.usage.page`.

| When | Command |
|---|---|
| After an edit | `blood check` |
| The part you change | `blood test app/usage/usage_tests.blood`, for the phone `blood test android -k WORD` |
| See a phone screen | `tools/preview/look.sh SCRIPT OUTDIR` |
| See any desktop page | `tools/preview/desk.sh issues`, or after any steps in the words of the `blud` command: `tools/preview/desk.sh 'typed: open issues; press search; type words'`. `LOOK_DEMO=crew` starts from other sample sessions. Without words it draws every page and scene, checks them, and prints the pictures that changed. |
| Desktop | `blood build --dev desktop.main -o dist/blud`; `BLUD_DEMO=1` opens made-up sessions |
| Phone | `sh android/build.sh --fast` |
| Release | From a clean commit, `tools/release.sh --prepare VERSION` builds both packages with Podman and the Android SDK. Then `tools/release.sh [--dry-run] VERSION NEWS [NOTES]` signs and publishes them. A dry run uses a debug key and stops before committing. |
| Dead code | `blood lint --dead --entry desktop.main --entry gauge.main --entry preview.main --entry preview.desk.main --entry drive.main` |
| Before a commit | `blood test app android line desktop pkg/moat pkg/vt pkg/tint pkg/vim & sh android/check.sh && wait $!` |
| Frame times | `blood --slot gauge build tools/gauge --symbols -o dist/gauge-sym`, `dist/gauge-sym replay DIR`; on a phone `adb logcat \| grep blud`, where `drawn for` must stop when nothing moves |

The desktop preview uses demo data and the Linux renderer. It checks focus, keyboard input and overlapping controls, saves PNGs in `dist/desk` and prints only changed paths. For a comparison, run `LOOK_DIR=dist/before tools/preview/desk.sh` before editing, then `LOOK_BASE=dist/before tools/preview/desk.sh`. Keep the same machine, fonts and `LOOK_SIZE` (default `'1440 900'`) for both runs. A failed check exits nonzero and keeps the picture for inspection.

- `BLOOD_CC="$PWD/vendor/wgpu/bin/clang"`, `BLOOD_CACHE_MAX_GB=40`, `BLOOD_JOBS=12 BLOOD_JOBSERVER_SLOTS=12`: set them once and leave them, a changed value throws results away.
- One `blood test` per checkout at a time, a second one cancels the first. A phone test takes about 5 GB of memory ([upstream](https://github.com/anomalyco/blood/issues/3265)).
- A new field or variant in `State` checks nearly everything again. Add all of a change in one go.
- A second checkout: `tools/tree.sh add NAME`, later `tools/tree.sh drop NAME`. `cannot read safe package tree`: `blood pkg fetch`.
- The compiler refuses most often: a borrowed view that is kept (`.clone()`), a parameter that is stored without `move`, `.None` and `[]` without a type, a name that exists in another file of the namespace.
- `Shell.java` and `shell.blood`, `Core.java` and `core.blood` share numbers. `android/orders_tests.blood` compares them.
- Measure text with `blud.type`, never by counting characters. After changing a font: `uv run --with fonttools python tools/letters.py assets/fonts app/look/letters.blood`.
- Scrolling is made in `pkg/ui/linux/flow.blood`: one step per shown frame. App code only gets small deltas.

`app/` holds the state and what happens to it, its folders the parts: `list` the list and search, `talk` a conversation, `write` the box and new sessions, `stage` panes, canvas and what else fills the room, `work` changes, files, git and terminals, `board` pull requests, issues and scheduled tasks, `usage`, `hub` the one window for everything that isn't a conversation, `look` type, colours and icons, `net` the way to T3 Code, `helm` the command `blud`. `pkg/tint` colours code: one table per language in `langs.blood`, one line at a time, nothing kept but where the line before ended.

A page of the window is a list of `blud.parts.Part`. A setting is one line in `blud.catalog.own`, or in `RULES` when T3 Code keeps it: the page, the search, the command list and `blud set` read it from there. The phone's own settings are in `Phone.settings_list`, and its search reads that list and `RULES`. A new page is a line in `DOORS`.

Short names: `line/` keeps the phone connected, `far` is another computer, `sides` the other computers on the phone, `lent` something from one, `tend` the regular tick, `peek` the first sentence of a result, `ask` a request from an agent, `hunt` and `palette` search everywhere, `seek` inside a session, `things` its links, pictures and files, `alive` and `light` what an agent does now, `camp` one agent's accounts, `Paper` a drawn page, `brow` the phone's top bar, `hold` its keyboard, `glass` a browser or device an agent shares. `NAME_paint` draws what `NAME` decides, `android/` draws the phone.
