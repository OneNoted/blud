<img src="docs/banner.webp" alt="blud, all your T3 Code sessions, side by side">

**All your coding agents, side by side.** blud is a native desktop app for [T3 Code](https://t3.codes). Every session is a tile, on a strip you slide along or a canvas you arrange, and one look tells you which of them needs you.

blud is an unofficial project. It is not affiliated with, endorsed by or maintained by T3 Tools, Inc. It connects to the T3 Code you already run.

blud is young. It works, and a new look, an inbox and more of T3 Code's own features are being built right now.

## What it feels like

- **You know who needs you.** Sessions waiting for an approval or an answer sit at the top with a red stamp, and `Alt A` takes you to whoever has waited longest. A red drop is a result you haven't read. Everything else is said in words.
- **You can leave and come back.** Results are listed in the order they finished, on a line of the last eight hours, with a mark where you left. `Alt D` goes through the unread ones, oldest first.
- **You arrange it by hand.** Drag tiles, stack them, pull their edges. Slide along full-height columns, as in [niri](https://github.com/niri-wm/niri), or press `Alt V` for a free canvas. `Alt F` gives one session the whole window.
- **You see the whole crew.** `Alt G` draws a session's sub-agents while they work: who started whom, who is done and who is holding things up.
- **Agents can show you things.** A page an agent publishes is live inside its session, and so is the browser it shares with you, which you can take over and give back.
- **It's a real desktop app.** One small program, drawn on your GPU. A browser runs only while a page is on screen, shut off from your files, cookies and home network.

T3 Code still runs the agents, so you can close blud whenever you like and nothing stops.

## Get it

You need Linux on x86-64 with a Vulkan driver, [Blood](https://blood-lang.org) 0.0.22, Clang 19 or newer, and the development packages for Wayland, XCB, xkbcommon, FreeType, HarfBuzz and Fontconfig. T3 Code has to be running on the same machine. Pages that agents publish are drawn by the headless Chromium T3 Code downloads, or by an installed Chromium or Chrome. Without one you get a link instead.

```sh
git clone https://github.com/OneNoted/blud
cd blud
sh tools/setup.sh
blood pkg fetch
BLOOD_CC="$PWD/vendor/wgpu/bin/clang" blood build app.main -o dist/blud
dist/blud pair
dist/blud
```

Just looking? `BLUD_DEMO=1 dist/blud` opens it with made-up sessions and doesn't need T3 Code.

## Keys

`Ctrl K` finds every session, project and action, so these are the only ones to learn:

| | |
|---|---|
| `Ctrl N` | Start a session |
| `Alt A`, `Alt D` | Go to the longest wait, or the oldest unread result |
| `Alt Y`, `Alt N` | Approve or decline |
| `Alt H J K L` | Move between tiles. Add `Ctrl` to move the tile itself |
| `Alt V`, `Alt O` | Strip or canvas, and every project |
| `Alt G` | Sub-agents |
| `Alt F` | One session fills the window |

<details>
<summary>The rest</summary>

| | |
|---|---|
| `Ctrl Shift N` | Start a session and pick the project first |
| `Enter`, `Ctrl Enter` | Send now, or queue while an agent works. `Ctrl K` swaps the two |
| `Ctrl .` | Stop the agent |
| `Alt U`, `Alt I` | Next and previous project |
| `Alt B` | Back to where you were |
| `Alt R` | Change the column width |
| `Alt ,` and `Alt .` | Stack a tile on the column to the left, or unstack it |
| `Alt 0` | Fit the canvas |
| `Alt S` | Settle the session and close its tile |
| `Alt Q` | Close the tile and leave the session running |
| `Alt Z` | Undo |
| `Alt M`, or right click | Everything you can do with a session |
| `Ctrl F` | Find in the session |
| `Ctrl B` | Hide or show the sidebar |
| `Ctrl V` | Paste text or a picture |

Swipe sideways to slide along the strip. On the canvas, `Ctrl` and scroll zooms.

</details>

## Not there yet

Linux only. Emoji and Chinese, Japanese and Korean text show up blank. You can attach pictures but not other files. Pairing lasts 30 days, then you run `blud pair` again. It gives blud the rights of T3 Code's own window on this machine, such as changing settings and committing, but not the ones for remote access.

## Reading the code

blud is written in [Blood](https://blood-lang.org). Start with [strip.blood](app/strip.blood) and [canvas.blood](app/canvas.blood), the two layouts as plain functions, then [halftone.blood](app/halftone.blood), which draws the drops, and [net.blood](app/net.blood), which talks to T3 Code. `blood test app` runs the tests.
