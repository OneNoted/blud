<img src="docs/banner.webp" alt="blud, all your T3 Code sessions, side by side">

**All your coding agents, one calm place.** blud is a native desktop app for [T3 Code](https://t3.codes). A list on the left says which session needs you. The session you open fills the room, with up to three next to each other, or all of them lie freely on a canvas.

blud is an unofficial project. It is not affiliated with, endorsed by or maintained by T3 Tools, Inc. It connects to the T3 Code you already run.

<img src="docs/beside.webp" alt="The list, a finished session, and a second one beside it that asks before it runs a command">

## What it feels like

- **You know who needs you.** The list puts every request on top, and you can approve or answer it right there. Below are results you haven't read, with their first sentence, and what is being worked on right now.
- **You find it by typing.** `Ctrl K` opens the finder. Type `#` for projects or `>` for commands. Write a few letters, also with a typing slip, or combine filters: `project:web is:waiting`, `by:codex has:pr since:monday`. It suggests what may follow, `Tab` takes one, and a minus in front leaves something out. What you used lately comes first, branches, agents and messages are searched as well, and accents do not matter.
- **You tell things apart before you read.** Each row shows its project's icon, the kind of agent, the branch, the pull request with its checks, and the lines changed. Your own messages stand on the right in the project's colour. Group the list by project, and give a project an icon that T3 Code shows as well.
- **You can leave and come back.** Results are listed newest first, with a mark where you left. `Alt D` goes through the unread ones, oldest first.
- **All your computers are in one list.** Connect another machine that runs T3 Code with a pairing link, or with one press when the two are already linked there. Its sessions stand beside your own and do everything yours do: start, answer, terminal, files, changes, pictures. Put them side by side or on the same canvas. When a machine is off, its panes say so and your messages wait for it.
- **Work moves between them.** Link two computers and a session can go on on the other one, with its conversation and the code you haven't pushed or committed. Your phone then offers the new computer as well. A page on the other machine's localhost opens in your own browser, and its files open in blud.
- **You can follow the work.** A small living picture shows what the agent does right now, with words beside it: a moon while it thinks, a page while it reads, a flask while the tests run. The steps before it stand on the right as small signs, a failed one in red. Its thinking can be read in full, and nothing jumps while you read further up. When it's done, its steps fold into one line and the answer stays, with copy, fork and share under it.
- **A session keeps everything in its own pane.** Its conversation, terminal, files, changes, agents and pull request are tabs in it, and a picture grows out of its message over the view. Nothing you open moves or covers the session next to it.
- **A new session is ready before you are.** `Ctrl N` opens it where every session is, with the same reply box: write and press Enter. Above it are your projects. Type to find one, or type a new name and Enter creates it, with its folder and git. A path opens a folder, an address clones it. New projects go into T3 Code's projects folder, or any other you choose there.
- **You drag things where you want them.** Take a row from the list and drop it left, right or on top of a session: the place lights up and says what will happen. Move a session by its title, or drop it on the list to put it away while it keeps running.
- **Or you spread out.** `Alt V` turns the room into a free canvas. Sessions lie where you put them, framed by project, and stay whole at any zoom: you can read, press and type at 60%. From far away each shows its name and the answers it waits for. One press gives a session the whole view, another puts it back in its place.
- **It has a real terminal.** `Ctrl J` opens it in the session's folder, with every terminal T3 Code already has there, also the ones an agent or a project script started. fish, vim and top work as they should, and lines you select go into your reply.
- **You look through the project.** `Alt F` shows its files as a tree, finds them by name or by what is in them, and quotes the lines you choose.
- **Pull requests, issues and schedules share a page.** `Ctrl Shift P` opens it. Pull requests and issues of all your projects are listed with yours first. Read, comment, review and merge, or start a session on an issue, and the list says that one is on it.
- **You can say "later".** Write what an agent should do and when, as you would say it: tomorrow morning, friday at 9, every weekday, or when a web address is called. The list reads like a day plan. Right click the send button, or hold it on the phone, to schedule what you just typed.
- **You never need the mouse.** Turn on Vim keys in the settings and blud works like Neovim: `Esc` for normal mode, `Ctrl H J K L` between the list, the conversation, the reply box and the page beside it, `v` and `y` to take text along, a leader that shows what can follow, a status line, and `:` for everything else, from `:new` to `:theme`. The keys are LazyVim's where it has one.
- **You change any key, and so can an agent.** Keys and settings are lines in `~/.config/blud/config`, such as `bind <leader>gd tab.changes`. A change applies at once, a mistake is named with its line, and `blud config undo` takes it back.
- **You read what changed beside the conversation.** `Alt E` shows this session's changes, the last turn's, everything uncommitted, the whole branch or one commit, in one column or side by side. Click a line and what you say about it goes into your reply with its file and line. Commit, push, pull and open a pull request from the same place. A commit takes only what this session changed, unless you tick more, and says what it will do first.
- **You see the whole crew.** `Alt G` lists a session's sub-agents beside the conversation: the ones that need you, the ones at work with what they do right now, and the finished ones with what they said. Press one to read it, answer it and talk to it. `Esc` goes back to the list.
- **You see what a session used.** A small bar under each session shows how full its context is. Press it for the tokens and the cost so far, with the main agent and its helpers apart, and one more press shows which helper used what. While an agent writes you see how fast, and the usage page compares your models by it.
- **You know what you have left.** `Ctrl U` shows what your agents used and cost over a day, a week, a month or a quarter, by model, provider or day, sorted by any column, and the limits of every account, when they reset and whether they run out before that. Close to a limit, the reply box and the model list say so. The numbers are T3 Code's own.
- **Everything else is one window.** What needs you now, pull requests, issues, scheduled tasks, usage, computers, projects, agents and every setting are pages of the same window. Type, and it finds any of them on any page, and you change it right there. A computer has a page of its own, with its load, its address, its settings and every device that is signed in to it.
- **You set up your agents here too.** Sign in to Claude, Codex and the others, install and update them, turn them on or off, or add a second account. Next to it are T3 Code's own settings, in plain words: permissions, worktrees, branches, limits. For every computer you connected, on the desktop and on the phone.
- **You point at what you mean.** Open any picture and draw on it. There is one pen and nothing to pick: a loop becomes a ring around the thing you meant, a line an arrow that stops at the button, a zigzag crosses out, and what you type stands next to it. Close the picture and it lies in your reply, and the agent gets the marks as a picture and in words. Works on the phone, and on the desktop also on pages, films and the shared browser.
- **Agents can show you things.** Pictures, films, diagrams and maths sit in the message that brings them, and a page an agent publishes is live inside its session. The browser and the Android device it shares with you float in a small window, which you can move, enlarge, take over and give back.
- **Agents can use it too.** Anything you can do in blud, an agent can do from its shell with `blud`: see the screen, open and answer sessions, put a plan or a file beside the conversation, press any button. You see its hand move, with its name on it, and it waits while you type. [More below](#for-agents).
- **You choose the colours.** Dark, light, one of 34 themes you may know from your editor (Catppuccin, Gruvbox, GitHub, Tokyo Night, Nord, Dracula and more), or your own: a small file with a background, a foreground and a few colours, the rest is mixed from them and stays readable. On Omarchy blud follows the theme of your desktop, live. An agent can write you one in a minute.
- **You choose the letters.** Take a normal font such as Inter, Geist or Atkinson Hyperlegible for everything you read, and a monospaced one for code. Or one monospaced font for both, and on the desktop also any you have installed. The text size goes up and down in small steps. It all changes at once, on your phone as well.
- **It is made for bad connections.** On one bar of signal the phone shows everything it knows at once and fetches only what changed. A conversation it has never seen comes without what it can do without, and pictures out of sight wait until the line is good.
- **It keeps itself current.** When a new version is out, blud says so and tells you what changed. On the phone one press installs it.
- **It's a real desktop app.** One small program, drawn on your GPU. A browser runs only while a page is on screen, shut off from your files, cookies and home network.

<img src="docs/alive.webp" width="760" alt="An agent at work: it thinks, reads two files, searches, writes, changes two files and runs the tests, each with its own moving picture, and the test that failed turns red">

<img src="docs/agents.webp" alt="A session with its agents beside the conversation, one of them waiting for an approval, the others at work or finished, each with its time, model and result">

<img src="docs/canvas.webp" alt="The free canvas with two sessions of one project, one at work, one waiting for an answer">

<img src="docs/cost.webp" alt="A session with its context, tokens and cost, the main agent and seven helpers apart">

<img src="docs/plan.webp" alt="Scheduled tasks as a day plan, with what runs today, tomorrow, later, when called, and what is paused">

<img src="docs/usage.webp" alt="Usage over the last 30 days as a panel over the view, with a chart by provider and a table by model">

`Alt O` shows every project on one page, where you can answer, pin, settle and drag sessions between groups.

<img src="docs/projects.webp" alt="The overview, with what needs you, what is being worked on and what is done, beside the computers, the limits that are left and the next scheduled tasks">

T3 Code still runs the agents, so you can close blud whenever you like and nothing stops. A message you send while the connection is down waits above the reply box and goes when it is back, also after a restart.

## Get it

You need Linux on x86-64 with a Vulkan driver, and T3 Code running on the same machine. Pages, films, diagrams and typeset maths are drawn by the headless Chromium T3 Code downloads, or by an installed Chromium or Chrome. Without one you get a link, the source or plain symbols instead.

```sh
curl -fsSL https://raw.githubusercontent.com/OneNoted/blud/main/get.sh | sh
```

This puts blud in `~/.local`, without root, on Ubuntu 22.04, Debian 12, Fedora, openSUSE and anything newer. If a library is missing it names it and asks before it installs it. Later, blud updates itself with one press. The [latest release](https://github.com/OneNoted/blud/releases/latest) also has a `.deb`, an `.rpm` and a plain archive with an `install.sh`.

On Arch, take [`blud-bin`](https://aur.archlinux.org/packages/blud-bin) from the AUR:

```sh
yay -S blud-bin
```

Then connect it once, and open it:

```sh
blud pair
blud
```

To add another computer, click this computer's name at the bottom of the list. blud lists the ones it finds in your SSH config and Tailscale, and connects one with a press if T3 Code runs there. It contacts none of them before that. Or paste a pairing link. blud talks to the other computer directly over https, Tailscale or your own network, with a key that never leaves this machine. The same page links two computers. It says what a link allows before you make one, and nothing is linked until you choose.

Just looking? `BLUD_DEMO=1 blud` opens it with made-up sessions and doesn't need T3 Code.

## For agents

`blud help` explains itself. An agent, or you in a terminal, can open anything in the window that is on your screen, and see and press everything in it:

```sh
blud open "fix login"                  # a session: by its title, its id or a T3 Code link
blud open "fix login" changes right    # its changes, beside what is already there
blud open src/auth.ts:18               # a file, picture, film or web page
blud open settings                     # any page of blud
blud here                              # what you look at: session, file, selection
blud look                              # everything on screen, each thing with a ref
blud press @k3f                        # or by name: blud press "new session"
blud type "looks good" --enter
blud shot screen.png
blud do "see all projects"             # anything from the command list
blud keys files                        # which key does what, and what the action is called
blud bind "<leader>gd" tab.changes     # change a key. blud config undo takes it back
```

It starts, reads, answers and sorts sessions too (`new`, `read`, `say`, `answer`, `wait`), and `cat plan.md | blud show -` puts a page beside the conversation.

`--json` answers in JSON, `blud watch` prints a line for everything that happens, and `blud help api` describes the socket behind it. In Blood, the package [`steer`](pkg/steer/steer.blood) speaks it.

<img src="docs/hand.webp" alt="An agent from another session puts its plan beside the conversation, its pointer carries its icon and name">

To let your agents know, put a line in your `AGENTS.md`: "`blud help` shows how to see and steer the window I work in." An agent can't answer the requests of its own session or give itself more rights, and you can turn all of it off in the settings.

<details>
<summary>Build it yourself</summary>

You need the latest [Blood](https://blood-lang.org), Rust's Cargo, Clang 19 or newer, and the development packages for curl, Wayland, XCB, xkbcommon, FreeType, HarfBuzz and Fontconfig.

```sh
git clone https://github.com/OneNoted/blud
cd blud
sh tools/setup.sh
blood pkg fetch
BLOOD_CC="$PWD/vendor/wgpu/bin/clang" blood build --opt s desktop.main -o dist/blud
dist/blud
```

</details>

<details>
<summary>Try the Android app</summary>

The [Android app](android) has the same inbox, approvals, agents, changes and pictures in one hand. On an unfolded phone the conversation has one half and everything else the other, and a half-closed one can stand on the table. It needs Android 9 and an arm64 phone with Vulkan 1.1.

Download the `.apk` from the [latest release](https://github.com/OneNoted/blud/releases/latest), open it and allow your browser to install apps. Later versions come through the app itself. Choose "connect a phone" in blud's search (`Ctrl K`) and scan the code it shows. The code on T3 Code's own sharing page works too. It connects at home, over Tailscale or with T3 Connect, and several computers share one list.

</details>

## Keys

`Ctrl /` shows them all in blud. These are the ones to learn:

| | |
|---|---|
| `Ctrl K` | Open the finder. `Enter` opens a session or goes into a project. `Ctrl Enter` opens a session beside the one you read. `Ctrl O` starts a session in the selected project. `?` shows the keys |
| `Ctrl N` | Start a session |
| `Alt A`, `Alt D` | Go to the longest wait, or the oldest unread result |
| `Alt Y`, `Alt N` | Approve or decline, also from the changes beside the conversation. With agents open that is the one you read. `Alt 1` to `Alt 9` pick an answer, `Page Up` and `Page Down` read a long command. A question never takes the reply box while you write: `Enter` still sends your message, and `Alt Y` gives the box to the question |
| `Alt E` | What changed. `1` to `5` pick what is compared, `S` puts it side by side, `N` and `P` go through the files, `Ctrl Enter` commits from the commit card |
| `Alt G` | Sub-agents. `Down` and `Up` go through them while the reply box is empty. A click on an agent's name in the messages opens it as well |
| `Ctrl J` | Terminal. In it the keys belong to the program, except the ones that get you around. `Ctrl J` leaves it again |
| `Alt H` `J` `K` `L`, or `Alt` and an arrow | Go to the session on that side. With `Shift` it moves there. Hold `Alt` for a moment and blud shows where each key leads |
| `Ctrl Tab` | The next tab of a session: conversation, terminal, files, changes |
| `Alt F` | Files of the session's folder |
| `Ctrl Shift P` | Pull requests, issues and scheduled tasks |
| `Alt V` | One session, or the free canvas |
| `Alt O` | Every project on one page |
| `Escape` | Closes what is on top. It never stops an agent, `Ctrl .` does |

<details>
<summary>The rest</summary>

| | |
|---|---|
| `Ctrl Shift K` | Open the finder from anywhere |
| `Ctrl 1` to `Ctrl 3` | Go to a pane |
| `Alt Q` | Close the pane and leave the session running |
| `Alt S`, `Alt Shift S`, `Alt Z` | Settle the session, snooze it, or undo. A row in the list has the same buttons when you point at it |
| On the canvas | Drag the background to move around, a title to move a session, the name of a project to move all of its sessions, an edge to resize. `Ctrl` and the wheel, or a pinch, zooms. `Alt Enter` gives a session the whole view and takes it back, `Alt W` shows everything, `Alt 0` is 100% |
| `Alt B` | Back to where you were |
| `Alt M`, or right click | Everything you can do with a session, such as fork it or ask in a side chat |
| `Ctrl Shift N` | Start a session and pick the project first. In the new session box `Ctrl Shift` with `M` `O` `A` `W` picks the model, its options, the access and the folder |
| `Enter`, `Ctrl Enter` | Send now, or queue while an agent works. Settings swap the two. While an approval waits, `Enter` sends and leaves it open, `Ctrl Enter` declines it and says what you wrote. `Shift Enter` starts a new line |
| `Ctrl W`, `Ctrl A`, `Ctrl E`, `Ctrl Y` | Delete a word, go to the start or the end, bring back what you deleted, as in a terminal |
| `Ctrl U` | Limits, costs and tokens while the reply box is empty. `C` and `T` switch between cost and tokens, `1` to `4` pick the time |
| `Ctrl F` | Find in the session. `Enter` and `Shift Enter` go through what it found |
| `Page Up`, `Page Down`, `Ctrl Home`, `Ctrl End` | Move through the messages |
| `Ctrl C` | Copy what you selected. `Ctrl Shift C` copies the last answer |
| `Ctrl I` | Go to the list. Up and down choose, `Enter` opens, `Alt Y`, `Alt N` and `1` `2` `3` answer, typing filters. With a filter it's `Alt 1` to `Alt 9` |
| `@`, `/`, `$` | Files, commands and skills, while you write |
| `Up` in an empty box | What you sent before |
| `Ctrl S` | Put what you wrote aside, or bring it back |
| `Ctrl Shift S` | Save the picture, film, page or file that is open or under the pointer |
| In an open picture | Drag to draw, type to add words, click a number to change them. `Ctrl Z` gives your own line back, then takes the mark away. `Escape` puts the picture in your reply |
| `Ctrl Shift E` | Open the project in your editor |
| `Ctrl B` | Hide or show the list. In a narrow window, go between it and the session |
| `Ctrl V` | Paste text, a picture or files. A very long text becomes a file, `Ctrl Shift V` keeps it as text |
| `Ctrl Shift U`, or drop them | Attach files |
| `Ctrl R` | Reply to what you selected, or to the last answer |
| `Alt P`, `Ctrl Alt` with the arrows, `Ctrl Alt U`, `Ctrl Alt I` | On the page with every project: pin, move a session, or move it to the next or previous group |

</details>

## Not there yet

The desktop app is Linux only. The Android app is new and comes as a download, not through a store. Files are dropped on the window under Wayland only, and iOS simulators open in T3 Code. Pairing lasts 30 days, then you run `blud pair` again. It gives blud the rights of T3 Code's own window on this machine, such as changing settings and committing, but not the ones for remote access. Another computer stays connected as long as you use it once a month. Words you typed on the phone and didn't send stay on the phone.

## Reading the code

blud is written in [Blood](https://blood-lang.org). Start with [panes.blood](app/stage/panes.blood), which places the sessions and their tabs, then [app/parts](app/parts), the buttons, texts and signs everything is made of, and [net.blood](app/net/net.blood), which talks to T3 Code. The phone app is in [android](android), and [line](line) is how it stays connected, or finds its way back. `blood test app line android pkg/moat` runs the tests.
