# Contributing to ParaLives

How the team works on this codebase: where code goes, how it's named, and how changes get in.

## Team and ownership

| Member | Layer | Main packages |
|---|---|---|
| Hasan | UI, rendering, sound, GitHub workflow | `app.view.*`, `app.view.assets`, `engine.sound` |
| Saim | Backend, database, auth | `db.*`, `db.service`, `db.model` |
| Kabeer | Game engine and logic | `engine.*` (events, command, switching, coop, finale, codebreaker, input, network) |

Shared code (`GameScreen`, `RealmCatalog`) is edited by everyone. Keep changes there small and in
clearly named methods, so merges stay easy.

## Package structure

```
com.paralives.app            entry point (Main, MainFrame), MusicDirector
com.paralives.app.presenter  AppPresenter (navigation, sessions), AccountManager
com.paralives.app.events     event-bus subscribers (sound, leaderboard, achievements)
com.paralives.app.view.*     Swing screens, realm view, puzzle and finale windows, theme
com.paralives.engine.*       game rules, independent of Swing where possible
com.paralives.db.*           Hibernate entities and services
```

Rules of thumb:
- **Game rules go in `engine`, drawing goes in `app.view`.** A puzzle's logic (what counts as solved,
  undo, timing) should be unit-testable without opening a window.
- **Views talk to the engine, not the other way round.** The engine reports what happened by
  publishing on the `GameEventBus` (Observer). It never calls UI code directly.
- **Database calls never run on the Swing thread.** Use `app.view.Background.run(...)`, or a
  background thread for fire-and-forget saves, and handle a missing database gracefully.

## Naming conventions

- Classes `PascalCase`; methods and fields `camelCase`; constants `UPPER_SNAKE_CASE`.
- Puzzle numbers follow the design document everywhere (`engine.events.PuzzleNumbers`):
  1 Transmission, 2 Combination, 3 Codebreaker, 4 Twin Clockwork, 5 Paradox Engine, and on the
  leaderboard 6 = full run.
- Players are `PlayerId.PLAYER_A` (King 1, Realm 1, LAN host) and `PLAYER_B` (King 2, Realm 2).
- Events are past-tense records in `GameEvent` (`PuzzleSolved`, `DoorOpened`, ...).
- Tests mirror the main package and end in `Test`.

## Design patterns in use

- **Observer:** `engine.events.GameEventBus` and `GameEvent`. To react to something, subscribe to
  its event type; don't poll.
- **Command:** `engine.command` (`Command`, `CommandHistory`). Any undoable puzzle action should be a
  command.
- **Strategy:** `engine.switching.SwitchStrategy`. To add a single-player switch rule, implement the
  interface and register it in `SwitchStrategies`.

## Building and testing

```sh
docker compose up -d     # PostgreSQL for the database tests
mvn test                 # all tests; must pass before you open a PR
mvn compile exec:java    # run the game from the project folder
```

Add tests with your change. Engine rules need unit tests. Network features get a test over a
real localhost `CoopLink` pair (see `CoopLinkTest`). Tests that write to the database must delete
what they create (see `AccountManagerTest`), so the real leaderboard stays clean.

## Branches, commits and pull requests

- Never commit straight to `main`. Work on a branch named `feature/<topic>`, `fix/<topic>` or your
  own `dev-<name>` branch.
- Commit messages follow the format the repo already uses: `type(scope): summary`. For example
  `feat(puzzle3): ...`, `fix(realm): ...`, `docs: ...`. Common types: `feat`, `fix`, `refactor`,
  `test`, `docs`.
- Open a pull request into `main`. At least one other team member reviews and approves it before
  it's merged. Describe what changed and how you tested it.
- Write Javadoc for every public class and method in your own modules.
- Don't commit build output (`target/`), IDE files, or secrets beyond the shared local database
  password in `hibernate.cfg.xml`.
