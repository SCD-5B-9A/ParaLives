# ParaLives

*Two lives. Two worlds. One mission.*

A two-player co-op puzzle adventure in Java Swing. Aliens have taken the princess. A magician's
spell splits the king into two versions of himself, one in each of two parallel realms. The two
kings can only get through by working together: each holds information or controls the other one
needs.

Play on **two laptops over LAN** (one king each, the intended way to play), **split screen on one
keyboard**, or **single player**: one person controls both kings and switches between them with
`Q`, using one of three switch rules (Instant, Cooldown, or Rift: only at glowing rifts).

---

## Quick start

**You need:** JDK 25 (a full JDK, not just a JRE, because the Codebreaker puzzle compiles Java) and
Maven 3.9+. Docker is optional; it runs the database used for accounts and the leaderboard.

```sh
docker compose up -d          # optional: start PostgreSQL (accounts + leaderboard)
mvn compile exec:java         # run the game
mvn test                      # run the tests (database tests need the container running)
```

Always run the game from the project folder: it loads images, videos and fonts from `resources/`.
Run it through Maven rather than `javac`, because Maven supplies JavaFX, Hibernate and the other
libraries.

No database? The game still runs: choose **Play as Guest**, and it plays offline (times are not
saved to the leaderboard).

---

## Playing over LAN (two laptops)

1. Both laptops must be on the **same Wi-Fi / network** and run the **same version** of the game.
2. On laptop 1 choose **Host LAN Game**. The pop-up shows its IP address. Pick a port
   (default `54545`). This laptop plays **King 1 in Realm 1**.
3. On laptop 2 choose **Join LAN Game** and enter laptop 1's IP and port. It plays **King 2 in
   Realm 2**.
4. Each screen shows its own realm, plus the partner's progress in the top-right panel.

If the joining laptop can't connect, the host's firewall is usually blocking it:

| Host OS | What to do |
|---|---|
| Windows | Click **Allow access** when Windows Firewall asks about Java (tick *Private networks*). |
| macOS | Click **Allow** when asked to accept incoming connections. |
| Linux (ufw) | `sudo ufw allow 54545/tcp` |

## Controls

| | King 1 | King 2 |
|---|---|---|
| Move | `A` / `D` | `←` / `→` |
| Interact (talk to guard, open puzzle) | `E` | `Enter` |
| Pause | `Esc` | `Esc` |
| Switch king (single player) | `Q` | `Q` |

On a LAN game you can use either set of keys. Keys can be changed in **Settings**.

---

## The journey

The game opens with a short story prologue: the invasion and the princess's capture. Each king
then walks through their realm. Guards block the way, and each guard is a co-op puzzle:

| # | Puzzle | King 1 (Realm 1) | King 2 (Realm 2) |
|---|---|---|---|
| 1 | **The Silent Transmission** | Receives Morse signals live and decodes the keyword | Holds the keyword and transmits it in dots and dashes |
| 2 | **The Divided Combination** | Archive: some clues, watches King 2's attempts | Vault: the other clues and the dials. Neither half alone gives the code |
| 3 | **The Twin Clockwork** | Works the Sun gear | Works the Moon gear. Shared beats must be pressed together within 1.2 s |
| 4 | **The Codebreaker** | Writes and runs **real Java** to brute-force code 982 | Writes and runs real Java to brute-force code 973. The gate opens once both codes are in |

Solving a puzzle opens that guard in **both** realms. The end-of-realm cutscene plays once **both**
kings reach their gate.

### Cross-realm levers

Between the guards, the two worlds affect each other directly. A **lever** King 1 pulls reveals a
hidden path in Realm 2. A **valve** King 2 turns drains a flood blocking Realm 1. A **crank** raises
a lift for King 2, and a **rune switch** lifts a portcullis for King 1. A blocked king sees a hint
that the answer lies in the other realm.

### The finale: the Paradox Engine

Beyond the gate, both kings reach a vault guarded by the Paradox Engine, in three phases:

1. **Alien Logic Grid:** place five symbol-and-energy pairs in order. King 1 places the symbols,
   King 2 the energies, and each king holds half of the clues (four notes each).
2. **Energy Calibration:** set five energy thresholds. Each king controls some of the dials and
   knows some of the equations; only together do they pin down the one solution.
3. **The Alien Commander:** both kings see the same number sequence and answer separately. The
   shield cracks only when both answers are right and arrive within 5 seconds of each other.
   Four hits free the princess.

The victory screen shows the total run time. The leaderboard tracks every puzzle, the Paradox
Engine and the full run. Achievements pop up as you play and are saved for signed-in players.

### The Codebreaker (real code execution)

Players type a Java program into a syntax-highlighted editor. It is compiled with the JDK's
built-in compiler (`javax.tools`), with real error messages and line numbers, and run in a
**separate JVM** with a 5-second timeout, a 64 MB memory limit and an output cap. The only API is
`SecuritySystem.check(int code)`. The program never sees the secret, only a salted hash.
Dangerous APIs (files, network, processes, reflection, threads, `System.exit`, ...) are rejected
before compiling. This is a classroom-level sandbox, not a hardened one.

---

## Design patterns (game engine layer)

| Pattern | Where | What it does |
|---|---|---|
| **Observer** | `engine/events/GameEventBus`, `GameEvent`; subscribers in `app/events/` | Puzzles, guards, gates, the timer and the switch system publish events (`PuzzleSolved`, `DoorOpened`, `DimensionSwitched`, `TimerTick`, ...). Sound effects, the leaderboard recorder and achievements subscribe, without the producers knowing about them. |
| **Command** | `engine/command/Command`, `CommandHistory`, `InteractCommand`, `MoveCommand` | Every puzzle action (Morse signal, dial turn, logic-grid placement, energy step) is a command with `execute()`/`undo()`. **Undo** reverts a king's last action; **Restart Puzzle** undoes everything. Undo stays in sync over LAN. |
| **Cross-dimension effects** | `engine/crosseffect/CrossEffect`: `OpenDoor`, `DrainWater`, `PowerLift`, `RevealPath`; `CrossDimensionWorld` | Using an object in one realm applies its effect to the *other* realm, publishes `CrossEffectFired`, and syncs over LAN. |
| **Strategy** | `engine/switching/SwitchStrategy`: `InstantSwitch`, `CostlySwitch`, `RiftSwitch`; used by `DimensionSwitcher` | Single player switches kings with `Q`; the rule for *when* that is allowed is a strategy picked from the menu: any time, after a 6 s recharge, or only at rifts. |

Other features of the engine layer:
- a pause-aware `PuzzleTimer`, which feeds the leaderboard and the HUD clock
- achievements: first solve, no-undo solve, speedrun, all four puzzles, the finale
- the Twin Clockwork resets only the current stage on a mistake
- the commander fight needs 10 synchronized hits within a 5-minute shield timer

---

## Project structure

```
src/main/java/com/paralives/
├── app/                 Main, MainFrame, MusicDirector
│   ├── presenter/       AppPresenter (navigation, sessions), AccountManager (login/guest)
│   ├── navigation/      ScreenNavigator
│   └── view/
│       ├── screens/     Login, Register, MainMenu, SaveSlots, Settings, Leaderboard, Game
│       ├── realm/       RealmScrollPanel (side-scrolling realm + HUD), RealmCatalog (realm setup)
│       ├── puzzles/     The puzzle rooms (Puzzle1–4 dialogs) and co-op dialog support
│       ├── finale/      Paradox Engine and victory screens
│       ├── checkpoint/  Guards that block the way until their puzzle is solved
│       ├── assets/      Kenney pixel UI theme, menu backdrop, sprites, pixel input fields
│       ├── media/       Cutscene player (JavaFX media)
│       └── overlay/     Pause menu, themed pop-ups, admin panel
├── engine/
│   ├── input/           KeyboardState (held keys) and PlayerControls (per-king bindings)
│   ├── switching/       Single-player switch rules (Strategy pattern): Instant, Cooldown, Rift
│   ├── events/          GameEventBus and GameEvent types (Observer pattern)
│   ├── network/         CoopLink (TCP link), CoopSession, CoopMessage, PeerState
│   ├── coop/            Co-op puzzle rules and the puzzle channel (LAN or split screen)
│   ├── command/         Command pattern: puzzle actions with undo/restart
│   ├── crosseffect/     Cross-realm effects (OpenDoor, DrainWater, PowerLift, RevealPath)
│   ├── save/            Save snapshots (toSnapshot / fromSnapshot as JSON)
│   ├── finale/          The Paradox Engine: logic grid, calibration, commander battle
│   ├── codebreaker/     Source validator, sandbox compiler and runner, secrets
│   ├── sound/           SoundManager, SoundPaths
│   ├── settings/        AppSettings (volume, key bindings)
│   └── world/           Earlier tile-grid prototype (not used by the current game)
└── db/                  Hibernate entities and services (players, leaderboard, saves, admins)
```

**How the LAN game works:** each laptop simulates only its own realm. Over one TCP connection
they exchange each king's position and progress about 20 times a second, plus co-op puzzle
events. A keep-alive detects a lost partner. Incoming data is filtered to the game's own message
types before it is deserialized.

---

## Saving, accounts and the admin panel

- **Save slots** (split screen and single player): three slots per player. **Continue** a saved
  game, start a **New Game** in a slot, or **Delete** a save. The game autosaves after every solved
  puzzle and at the gate, and **Save Game** is in the pause menu. Saving needs an account or a
  database guest.
- **Admin panel** (main menu): sign in as an admin. The first time, when no admin exists, you
  create the admin account. It covers managing players (block, unblock, delete), managing
  leaderboard entries, statistics (active players, average and best times, the hardest puzzle) and
  achievement counts.

## Developer notes

- **Jump to the finale chamber:** add `-Dparalives.devScene=finale` (on LAN, both laptops need it).
- **Skip the menus** (handy for testing LAN with two windows on one machine):
  `mvn exec:java -Dparalives.autostart=local`, or `solo:Rift` (also `solo:Instant`, `solo:Cooldown`),
  `host:54545`, or `join:127.0.0.1:54545`.
- **Database settings** are in `src/main/resources/hibernate.cfg.xml`. They match
  `docker-compose.yml` (PostgreSQL on `localhost:5432`, database `paralives_db`).
- **Settings file:** `~/.paralives/settings.properties` (`%USERPROFILE%\.paralives\` on Windows).
- **Cutscenes on Linux:** JavaFX video needs FFmpeg 7 or older. On distributions shipping a newer
  FFmpeg (e.g. Arch), install a compatible build such as `ffmpeg4.4`.

## Credits

Kenney's *UI Pack: Pixel Adventure* (CC0) for the interface tiles and font.
