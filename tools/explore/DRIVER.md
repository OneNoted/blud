# Driving blud

From the repository root, after the [usual setup](../../docs/working.md), run

```sh
tools/explore/build
python3 tools/explore/check.py --bench 240
```

This builds `dist/blud-explore` and puts the fonts beside it. Keep them together if you move it. The check starts two fresh processes per layout with seed 17. It compares every JSON line and PNG byte, checks each PNG and exercises the app through the same pipes as Bombadil. The optional benchmark pins both processes to one Linux CPU and times full replies, including the PNG, while searching, editing, going back and scrolling.

Append `-- dist/blud-explore phone 411x960 17` to a Bombadil external command. The three arguments are the layout, size and seed. They can also be given as `--layout`, `--size` and `--seed`. Defaults are `desktop`, the layout's usual size (1280×800 desktop, 411×960 phone, 884×960 phone-open) and seed 1.

The Blood entry point is [look.explore.main](../look/explore/main.blood). It runs [Look's headless desktop and phone layouts](../look/pocket.blood) on an Eye clock. Look scripts can use the same [invented sessions](../look/world.blood) with `world full`. The driver uses an in-memory filesystem and fabricated replies. Android requests such as Attach are recorded. There is no system keyboard, file picker, browser, media playback or live T3 connection.

## Reading a run

The driver speaks Bombadil's external protocol version 0. Read one line for the handshake and another for the initial state. After every state line, read exactly `blobs[0].bytes` binary bytes for the PNG. Send one JSON line per action, for example

```json
{"type":"apply_action","action":{"Press":{"x":120,"y":50}}}
{"type":"apply_action","action":{"Type":{"text":"login"}}}
{"type":"apply_action","action":{"Back":{}}}
{"type":"terminate"}
```

Use [the visible tree](../look/explore/screen.blood) to choose a target. Coordinates are logical pixels. `at` is the laid-out rectangle, `seen` the clipped portion, both in x, y, width, height order. Fully clipped nodes are omitted. The remaining nodes follow declaration order, so a moving row can cross a heading on screen without changing groups. `up` names the closest reported ancestor. Layers run from back to front. `under` estimates whether a later opaque background covers the centre. Text baselines use the typeface metrics. `cut` indicates clipping and `short` a trailing ellipsis. A side tip carries `tip` even when its words also appear elsewhere on the page.

[Input](../look/explore/input.blood) accepts Press, Hold, Hover and Scroll by id or by x and y. An id targets the centre of its visible part in the front layer. Press accepts left, middle or right as button. Positive Scroll dy moves down the document. Drag and Swipe use from and to coordinate pairs and a duration in ms. Type takes text, Key takes keys such as ctrl+k, Resize takes w and h and Wait advances the clock by ms. Restart exercises Look's in-process save and restore, including unsent drafts.

[World](../look/explore/news.blood) takes `what` and an optional `session` or `computer` id. The primary computer's id is the empty string. Use offline, online or slow for connections, and question, answer, finish, fail, new, gone or settle for sessions. A slow connection takes 30 seconds unless given `ms`.

The state echoes the action as `did` and any refusal as `refused`. The [world](../look/explore/world.blood) reflects the client's knowledge. Results are session ids. File hits appear as choices in the visible tree. `asked` lists outgoing requests since the previous state. `waits` tracks slow connections and chats waiting for their first contents. `said` lists recognised notices and tips. Other messages can be read in `texts`.

Each step allows up to three seconds of simulated time to settle. `why` lists what still needs work at the cap. A looping activity indicator can be `active` on a settled screen. `held` reports a list update held back after a touch. `drew` counts frames in this step and `picture` hashes the RGBA pixels.
