<img src="docs/banner.webp" alt="blud, all your T3 Code sessions, side by side">

**All your coding agents, side by side.** blud is a native desktop app for [T3 Code](https://t3.codes). Every session is a tile, on a strip you slide along or a canvas you arrange, and one look tells you which of them needs you.

blud is an unofficial project. It is not affiliated with, endorsed by or maintained by T3 Tools, Inc. It connects to the T3 Code you already run.

<img src="docs/agents.webp" alt="The inbox beside a session whose six agents each have a lane, one of them waiting for an approval">

## What it feels like

- **You know who needs you.** The inbox on the left puts every request on top with a red stamp, and you can approve or answer it right there. Below are results you haven't read, with their first sentence, and what is being worked on right now. `Ctrl I` takes the keyboard there.
- **You tell things apart before you read.** Each row shows its project's icon, the kind of agent, the branch, the pull request with its checks, and the lines changed. Group them by project, and give a project an icon that T3 Code shows as well. `Ctrl K` finds sessions, messages, projects and commands, also with a typing slip.
- **You can leave and come back.** Results are listed newest first, with a mark where you left. `Alt D` goes through the unread ones, oldest first.
- **You can follow the work.** A light shows what the agent does right now, in words: thinking, running a command, paused, waiting for a limit to end. Its thinking can be read in full, and nothing jumps while you read further up. When it's done, its steps fold into one line and the answer stays, with copy, fork and share under it.
- **You arrange it by hand.** Drag tiles, stack them, pull their edges. Slide along full-height columns, as in [niri](https://github.com/niri-wm/niri), or press `Alt V` for a free canvas. `Alt F` gives one session the whole window.
- **You read what changed beside the session.** `Alt E` shows this session's changes, the last turn's or everything uncommitted. Click a line and what you say about it goes into your reply with its file and line. Commit, push, pull and open a pull request from the same place. A commit takes only what this session changed, unless you tick more, and says what it will do first.
- **You see the whole crew.** `Alt G` opens a session's sub-agents inside it, one lane each over time. The one you pick is right below, to read, to answer and to talk to.
- **You know what you have left.** `Ctrl U` shows the limits of every account, when they reset and whether they run out before that, and what your agents used and cost by day, model and agent. Close to a limit, the reply box and the model list say so. The numbers are T3 Code's own.
- **Agents can show you things.** Pictures, films, diagrams and maths sit in the message that brings them. A page an agent publishes is live inside its session, and so are the browser and the Android device it shares with you, which you can take over and give back.
- **It's a real desktop app.** One small program, drawn on your GPU. A browser runs only while a page is on screen, shut off from your files, cookies and home network.

<img src="docs/projects.webp" alt="Every project on one page, with what needs you, what is done and what is being worked on">

<img src="docs/turn.webp" alt="A session while its agent runs the tests, with the newest output under the command">

T3 Code still runs the agents, so you can close blud whenever you like and nothing stops. A message you send while the connection is down waits above the reply box and goes when it is back, also after a restart.

## Get it

You need Linux on x86-64 with a Vulkan driver, and T3 Code running on the same machine. Pages, films, diagrams and typeset maths are drawn by the headless Chromium T3 Code downloads, or by an installed Chromium or Chrome. Without one you get a link, the source or plain symbols instead.

On Arch, install [`blud-bin`](https://aur.archlinux.org/packages/blud-bin):

```sh
yay -S blud-bin
```

Anywhere else, unpack the [latest release](https://github.com/OneNoted/blud/releases/latest) and run `./install.sh`, which puts blud in `~/.local`.

Then connect it once, and open it:

```sh
blud pair
blud
```

Just looking? `BLUD_DEMO=1 blud` opens it with made-up sessions and doesn't need T3 Code.

<details>
<summary>Build it yourself</summary>

You need [Blood](https://blood-lang.org) 0.0.23, Rust's Cargo, Clang 19 or newer, and the development packages for Wayland, XCB, xkbcommon, FreeType, HarfBuzz and Fontconfig.

```sh
git clone https://github.com/OneNoted/blud
cd blud
sh tools/setup.sh
blood pkg fetch
BLOOD_CC="$PWD/vendor/wgpu/bin/clang" blood build app.main -o dist/blud
dist/blud
```

</details>

<details>
<summary>Try the Android app</summary>

The [Android app](android) has the same inbox, approvals, agents, changes and pictures in one hand, or in two columns on an unfolded phone. It needs Android 9 and an arm64 phone, and it is new enough that you build it yourself. On top of the tools above you need a JDK, the Android SDK and NDK r30:

```sh
ANDROID_NDK_HOME=/path/to/android-ndk-r30 sh android/build.sh
adb install dist/android/blud.apk
```

Then choose "connect a phone" in blud's search (`Ctrl K`) and scan the code it shows. The code on T3 Code's own sharing page works too. It connects at home, over Tailscale or with T3 Connect, and several computers share one list.

</details>

## Keys

`Ctrl K` finds every session, project and action, so these are the only ones to learn:

| | |
|---|---|
| `Ctrl N` | Start a session |
| `Alt A`, `Alt D` | Go to the longest wait, or the oldest unread result |
| `Alt Y`, `Alt N` | Approve or decline, also from the changes beside the session. With agents open that is the one you read, or the one standing beside it when only that one asks. `Alt 1` to `Alt 9` pick an answer, `Page Up` and `Page Down` read a long command. A question never takes the reply box while you write: `Enter` still sends your message, and `Alt Y` gives the box to the question |
| `Alt H J K L` | Move between tiles. Add `Ctrl` to move the tile itself |
| `Alt V`, `Alt O` | Strip or canvas, and every project on one page, where you can answer too |
| `Alt G` | Sub-agents, inside their session. A click on an agent's name in the messages opens it as well |
| `Alt J`, `Alt K` | Next and previous agent, or `Down` and `Up` while the reply box is empty |
| `Alt E` | What changed. `1` `2` `3` pick the reach, `N` and `P` go through the files, `Ctrl Enter` commits from the commit card |
| `Alt F` | One session fills the window |

<details>
<summary>The rest</summary>

| | |
|---|---|
| `Ctrl Shift N` | Start a session and pick the project first. In the new session box `Ctrl Shift` with `M` `O` `A` `W` picks the model, its options, the access and the folder |
| `Enter`, `Ctrl Enter` | Send now, or queue while an agent works. `Ctrl K` swaps the two. While an approval waits, `Enter` sends and leaves it open, `Ctrl Enter` declines it and says what you wrote. `Shift Enter` starts a new line |
| `Ctrl .` | Stop the agent |
| `Ctrl U` | Limits, costs and tokens. `C` and `T` switch between cost and tokens, `1` to `4` pick the time |
| `Alt U`, `Alt I` | Next and previous project. With `Ctrl`, in the overview of every project, they carry the chosen session there |
| `Alt B` | Back to where you were |
| `Alt R`, `Alt C` | Change the column width, or bring the column to the middle |
| `Alt ,` and `Alt .` | Stack a tile on the column to the left, or unstack it |
| `Alt 0` | Fit the canvas |
| `Alt S` | Settle the session and close its tile |
| `Alt Q`, or a middle click on its title | Close the tile and leave the session running |
| `Alt Z` | Undo |
| `Alt M`, or right click | Everything you can do with a session, such as fork it or ask in a side chat |
| `Ctrl F` | Find in the session. `Enter` and `Shift Enter` go through what it found |
| `Page Up`, `Page Down`, `Ctrl Home`, `Ctrl End` | Move through the messages |
| `Ctrl C` | Copy what you selected |
| `Ctrl I` | Go to the inbox. Up and down choose, `Enter` opens, `Alt Y`, `Alt N` and `1` `2` `3` answer, typing filters. With a filter it's `Alt 1` to `Alt 9` |
| `@`, `/`, `$` | Files, commands and skills, while you write |
| `Up` in an empty box | What you sent before |
| `Ctrl S` | Put what you wrote aside, or bring it back |
| `Ctrl Shift E` | Open the project in your editor |
| `Ctrl B` | Hide or show the inbox. In a narrow window, go between it and the session |
| `Ctrl V` | Paste text, a picture or files. A very long text becomes a file, `Ctrl Shift V` keeps it as text |
| `Ctrl Shift U`, or drop them | Attach files |
| `Ctrl R` | Reply to what you selected, or to the last answer |

Swipe sideways to slide along the strip. A narrow window shows one session at a time, and swiping past the first one leads to the inbox. On the canvas, pinch or `Ctrl` and scroll to zoom. A click comes close to a session and `Escape` goes back out.

</details>

## Not there yet

The desktop app is Linux only. The Android app is still being tested and has no download yet. Files are dropped on the window under Wayland only, and iOS simulators open in T3 Code. Pairing lasts 30 days, then you run `blud pair` again. It gives blud the rights of T3 Code's own window on this machine, such as changing settings and committing, but not the ones for remote access.

## Reading the code

blud is written in [Blood](https://blood-lang.org). Start with [world.blood](app/world.blood), the one engine under strip and canvas, with its layouts as plain functions, then [ink.blood](app/ink.blood), which draws the stamps and comets, and [net.blood](app/net.blood), which talks to T3 Code. The phone app is in [android](android), and [line](line) is how it stays connected, or finds its way back. `blood test app line android` runs the tests.
