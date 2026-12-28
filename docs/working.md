What the code cannot tell you. Everything else: `blood map 'app/usage.blood'`, `blood show blud.usage.page`.

| When | Command |
|---|---|
| After an edit | `blood check` |
| The part you change | `blood test app/usage_tests.blood`, for the phone `blood test android -k WORD` |
| See a phone screen | `tools/preview/look.sh SCRIPT OUTDIR` |
| Desktop | `blood build --dev desktop.main -o dist/blud`; `BLUD_DEMO=1` opens made-up sessions |
| Phone | `sh android/build.sh --fast` |
| Before a commit | `blood test app android line desktop pkg/vt & sh android/check.sh && wait $!` |
| Dead code | `blood lint --dead --entry desktop.main --entry gauge.main --entry preview.main --entry drive.main` |
| Frame times | `blood --slot gauge build tools/gauge --symbols -o dist/gauge-sym`, `dist/gauge-sym replay DIR`; on a phone `adb logcat \| grep blud`, where `drawn for` must stop when nothing moves |

- `BLOOD_CC="$PWD/vendor/wgpu/bin/clang"`, `BLOOD_CACHE_MAX_GB=40`, `BLOOD_JOBS=12 BLOOD_JOBSERVER_SLOTS=12`: set them once and leave them, a changed value throws results away.
- One `blood test` per checkout at a time, a second one cancels the first. A phone test takes about 5 GB of memory ([upstream](https://github.com/anomalyco/blood/issues/3265)).
- A new field or variant in `State` checks nearly everything again. Add all of a change in one go.
- A second checkout: `tools/tree.sh add NAME`, later `tools/tree.sh drop NAME`. `cannot read safe package tree`: `blood pkg fetch`.
- The compiler refuses most often: a borrowed view that is kept (`.clone()`), a parameter that is stored without `move`, `.None` and `[]` without a type, a name that exists in another file of the namespace.
- `Shell.java` and `shell.blood`, `Core.java` and `core.blood` share numbers. `android/orders_tests.blood` compares them.
- Measure text with `blud.type`, never by counting characters. After changing a font: `uv run --with fonttools python tools/letters.py assets/fonts app/letters.blood`.
- Scrolling is made in `pkg/ui/linux/scroll_flow.h`: one step per shown frame. App code only gets small deltas.

Short names: `line/` keeps the phone connected, `far` is another computer, `sides` the other computers on the phone, `lent` something from one, `tend` the regular tick, `peek` the first sentence of a result, `ask` a request from an agent, `hunt` and `palette` search everywhere, `seek` inside a session, `things` its links, pictures and files, `alive` and `light` what an agent does now, `camp` one agent's accounts, `Paper` a drawn page, `brow` the phone's top bar, `hold` its keyboard, `glass` a browser or device an agent shares. `NAME_paint` draws what `NAME` decides, `android/` draws the phone.
