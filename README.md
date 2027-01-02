<img src="docs/banner.webp" alt="blud, all your T3 Code sessions, side by side">

**All your coding agents, one calm place.** blud is a native desktop app for [T3 Code](https://t3.codes), with an Android app beside it. A list on the left says which session needs you. Everything else is a tab or a pane: sessions, files, changes, terminals, pages. You drag them where you want them.

blud is an unofficial project. It is not affiliated with, endorsed by or maintained by T3 Tools, Inc. It connects to the T3 Code you already run.

<img src="docs/beside.webp" alt="The list, a finished session, and a second one beside it that asks before it runs a command">

## What it feels like

- **You know who needs you.** Requests stand on top of the list, then what is being worked on right now with a live line of what it does, then results you haven't read with their first sentence. Approve or answer from the list, with the mouse or `Alt Y`.
- **You put things where you want them.** Drag a session, a file, a picture or a tab to a side and the room makes space. Drop it on a pane and it becomes a tab, drop it on a reply and it goes along. Each session remembers its own desk. Every move has a key.
- **You can follow the work.** Thoughts stand out, commands show their output while they run, a picture appears the moment an agent looks at it. When it's done, its steps fold into one line and the answer stays. Nothing jumps while you read further up.
- **Agents can show you anything.** Pictures, films, sound, PDFs, diagrams, maths and tables sit in the message that brings them. Pages an agent makes are live inside their session, locked away from your files and your network. One sign saves any of it.
- **You point at what you mean.** Open a picture, a page of a PDF or a frame of a film and draw on it. There is one pen: a loop becomes a ring around the thing you meant, a line an arrow, a zigzag crosses out, and what you type stands next to it. The agent gets the marks as a picture and in words.
- **You read what changed beside the conversation.** This turn, the session, what isn't committed, a branch or one commit, in one column or side by side. Press a line and say something about it. Commit, push and open the pull request from the same place, then review and merge it there too.
- **It has a real terminal.** `Ctrl J` opens it in the session's folder, with every terminal T3 Code already has there. fish, vim and top work as they should.
- **You find it by typing.** `Ctrl K` finds sessions, files, commands, settings and words in every message. Combine filters such as `project:web is:waiting`.
- **You never need the mouse.** Turn on Vim keys and blud works like Neovim, with modes, a leader that shows what can follow, text objects, macros, marks and a `:` line. The keys are LazyVim's where it has one.
- **All your computers are in one list.** Connect another machine with a pairing link. Its sessions do everything yours do. When it is off, your messages wait for it. Work can move between them, with its conversation and the code you haven't pushed.
- **You share a browser and a phone with your agents.** See what they see, take over with one press and give it back.
- **You can say "later".** Write what an agent should do and when, as you would say it: tomorrow morning, every weekday, or when a web address is called.
- **You see what it costs.** A quiet number under each answer, the whole session with its helpers, and a page with every model, project and day, and with how much is left of each limit.
- **You set up your agents here too.** Sign in, install, update, a second account, tool servers and skills, everywhere or for one project.
- **Agents can use it too.** Anything you can do in blud, an agent can do from its shell with `blud`. [More below](#for-agents).
- **It looks the way you like.** Dark, light, 34 themes you may know from your editor, or your own. On Omarchy it follows your desktop. Any font, any size, and a retro mode without a single animation.
- **It never loses a word.** What you write, attach or send is kept until T3 Code has it, through a broken line, a crash or a restart.
- **It's a real desktop app.** One small program, drawn on your GPU at your screen's full rate, and asleep when nothing moves.

<img src="docs/alive.webp" width="760" alt="An agent at work: a thought, files it read, a command with its output, and the picture it looks at">

<img src="docs/drag.webp" alt="A session being dragged to the right side of the room, which opens a place for it">

<img src="docs/draw.webp" alt="A picture with a ring around a button and an arrow, and what the person wrote beside them">

<img src="docs/usage.webp" alt="Usage over the last 14 days with a chart by agent, and what the last session cost">

T3 Code still runs the agents, so you can close blud whenever you like and nothing stops.

## Get it

You need Linux on x86-64 with a Vulkan driver, and T3 Code.

```sh
curl -fsSL https://raw.githubusercontent.com/OneNoted/blud/main/get.sh | sh
```

This puts blud in `~/.local`, without root, on Ubuntu 22.04, Debian 12, Fedora, openSUSE and anything newer. If a library is missing it names it and asks before it installs it. Later, blud updates itself with one press. The [latest release](https://github.com/OneNoted/blud/releases/latest) also has a `.deb`, an `.rpm` and a plain archive with an `install.sh`.

On Arch, take [`blud-bin`](https://aur.archlinux.org/packages/blud-bin) from the AUR:

```sh
yay -S blud-bin
```

On NixOS, or anywhere with Nix, the flake packages the same release:

```sh
nix run github:OneNoted/blud
```

To keep it installed, add `github:OneNoted/blud` to your flake inputs and put `inputs.blud.packages.x86_64-linux.default` in your packages, or use `inputs.blud.overlays.default` for `pkgs.blud`. Nix then decides the version, so blud doesn't offer to update itself.

Open it and press "Connect".

Some things are drawn by programs you may already have, and blud says so when one is missing: pages, diagrams of agents and live charts by Chromium (T3 Code brings one), films by `ffmpeg`, PDF pages by `pdftoppm`. With `bubblewrap` installed they run locked away from your files and your network.

To add another computer, click this computer's name at the bottom of the list, or paste a pairing link. blud talks to the other computer directly over https, Tailscale or your own network, with a key that never leaves this machine.

Just looking? `BLUD_DEMO=1 blud` opens it with made-up sessions and doesn't need T3 Code.

### On your phone

<img src="docs/phone.webp" alt="The Android app on an unfolded phone, the sessions on the left and a conversation on the right">

The Android app is made for one hand: your sessions, one press to the next thing and Back to the one before, menus that come up from below, and two halves on an unfolded phone. Conversations, questions, pictures and the pen are the same as on the desktop. It needs Android 9 and an arm64 phone with Vulkan 1.1. Download the `.apk` from the [latest release](https://github.com/OneNoted/blud/releases/latest), then choose "Connect a phone" in blud's search and scan the code. Later versions come through the app itself. It works at home, over Tailscale or with T3 Connect, and is made for bad connections.

## For agents

`blud help` explains itself. An agent, or you in a terminal, can open anything in the window that is on your screen, and see and press everything in it:

```sh
blud open "fix login"                  # a session: by its title, its id or a T3 Code link
blud open "fix login" changes right    # its changes, beside what is already there
blud open src/auth.ts:18               # a file, picture, film or web page
blud open settings                     # any page of blud
blud here                              # what you look at: session, file, selection
blud look                              # everything on screen, each thing with a ref
blud press @k3f                        # or by name: blud press settings
blud type "looks good" --enter
blud shot screen.png
blud keys files                        # which key does what, and what the action is called
blud bind "<leader>gd" changes         # change a key. blud config undo takes it back
```

It starts, reads, answers and sorts sessions too (`new`, `read`, `say`, `answer`, `wait`), and `cat plan.md | blud show -` puts a page beside the conversation.

`--json` answers in JSON, `blud watch` prints a line for everything that happens, and `blud help api` describes the socket behind it. In Blood, the package [`steer`](pkg/steer/steer.blood) speaks it.

To let your agents know, put a line in your `AGENTS.md`: "`blud help` shows how to see and steer the window I work in." An agent can't answer the requests of its own session or give itself more rights. Terminals, tool servers, git and requests of other sessions take a session with full access, and links, sign-ins, devices and other computers stay with you. You can turn all of it off in the settings.

## Keys

`F1` shows them all, and the settings change any of them. These are the ones to learn:

| | |
|---|---|
| `Ctrl K` | Find everything |
| `Ctrl N` | New session |
| `Alt A`, `Alt U` | The next that needs you, the next you haven't read |
| `Alt Y`, `Alt N`, `Alt 1` to `Alt 9` | Yes, no, or an answer, also while you write |
| `Alt` and an arrow | The pane on that side. With `Shift` the pane moves there, with `Ctrl` its edge |
| `Alt Enter` | Fill the window with a pane, and back |
| `Ctrl D` | What changed |
| `Alt G` | Commit, push and branches |
| `Alt F` | Files |
| `Ctrl J` | Terminal |
| `Alt M`, or right click | Everything you can do with a session |
| `Ctrl Enter` | Send when the agent is done |
| `Ctrl S` | Put what you wrote aside, or bring it back |
| `Ctrl .` | Stop the agent. `Escape` never does |

Keys and settings are lines in `~/.config/blud/config`, such as `bind <leader>gd changes`. A change applies at once, a mistake is named with its line.

## Not there yet

The desktop app is Linux only, and files can be dropped on it under Wayland only. The Android app comes as a download, not through a store.

## Build it yourself

You need the latest [Blood](https://blood-lang.org), Rust's Cargo, Clang 19 or newer, and the development packages for Wayland, XCB, xkbcommon, FreeType, HarfBuzz and Fontconfig.

```sh
git clone https://github.com/OneNoted/blud
cd blud
sh tools/setup.sh
blood pkg fetch
BLOOD_CC="$PWD/vendor/wgpu/bin/clang" blood build --opt s next.main -o dist/blud
BLUD_FONTS=assets/fonts dist/blud
```

blud is written in [Blood](https://blood-lang.org), and small packages do the work. [front](front) keeps the state and draws: start with [state.blood](front/state.blood) and [view.blood](front/view.blood). [t3](t3) says what T3 Code says, [line](line) stays connected or finds its way back and is shared with the [phone](phone), whose own interface is in [hand](hand), [works](works) turns files into pictures, and [pkg](pkg) holds the parts that know nothing of blud, such as the pen, the Vim engine and the page sandbox. [docs/working.md](docs/working.md) says how to work on it.
