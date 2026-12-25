<p align="center">
  <img src="docs/banner.svg" alt="A chess board in the middle of a game" width="100%">
</p>

<p align="center">
  <a href="https://github.com/halilozel1903/lichess-kotlin/actions/workflows/ci.yml"><img src="https://github.com/halilozel1903/lichess-kotlin/actions/workflows/ci.yml/badge.svg" alt="CI"></a>
  <a href="https://jitpack.io/#halilozel1903/lichess-kotlin"><img src="https://jitpack.io/v/halilozel1903/lichess-kotlin.svg" alt="JitPack"></a>
  <img src="https://img.shields.io/badge/Kotlin-2.5-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin 2.5">
  <img src="https://img.shields.io/badge/Ktor-3.6-087CFA?logo=ktor&logoColor=white" alt="Ktor 3.6">
  <img src="https://img.shields.io/badge/minSdk-24-3DDC84?logo=android&logoColor=white" alt="minSdk 24">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-blue" alt="MIT License"></a>
</p>

**lichess-kotlin** brings the open parts of the [Lichess API](https://lichess.org/api) to Kotlin: games on Lichess TV move by move, the puzzle of the day, leaderboards, players and their games. It knows the rules of chess, and a second module draws the board in Jetpack Compose. No key, no account.

```kotlin
val lichess = LichessClient { userAgent = "My Chess App (https://example.com)" }

val game by lichess.watchTv().collectAsState(initial = null)

game?.let { ChessBoard(it.position, orientation = it.orientation, lastMove = it.lastMove) }
```

## Screenshots

CI captures these from the sample app on a Pixel Tablet and a phone emulator. Everything comes from the live API: the games were being played at that moment, and the puzzle is the one of that day.

| Lichess TV on a tablet |
| :---: |
| <img src="docs/screenshots/tablet-tv.png" alt="A live game with both clocks, and the list of TV channels" width="820"> |

| The leaderboards and a player |
| :---: |
| <img src="docs/screenshots/tablet-players.png" alt="The ten best players and the ratings and latest games of one of them" width="820"> |

| Puzzle of the day | TV | Players |
| :---: | :---: | :---: |
| <img src="docs/screenshots/phone-puzzle.png" alt="The puzzle of the day with hint and solution buttons" width="250"> | <img src="docs/screenshots/phone-tv.png" alt="A live game on a phone" width="250"> | <img src="docs/screenshots/phone-players.png" alt="The leaderboard on a phone" width="250"> |

## Features

- **Live TV.** `watchTv()` is a `Flow` with the position, the last move, the players and both clocks. It moves on to the next game and opens a lost connection again by itself. All 16 channels, from Bullet to Racing Kings.
- **Puzzles to solve.** The puzzle of the day, one by id or a random one by theme and difficulty, with a `PuzzleSession` that checks moves and plays the answers.
- **Players and games.** Profiles, ratings, rating history, who is online, the leaderboards, and games with every position.
- **The rules of chess.** `Position` reads and writes FEN, lists legal moves, and understands UCI and `Nf3`, check, mate, castling, en passant, promotion and Chess960. Its move generator is tested against the published move counts.
- **A board for Compose.** Tap or drag, legal moves only, a promotion picker, gliding pieces, marks for the last move, a hint and check. Every square can be read and used with a screen reader. The pieces were drawn for this library.
- **A polite guest.** One request at a time, as Lichess asks, with typed errors for a missing user and for the rate limit.

## Installation

Add JitPack to `settings.gradle.kts`:

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven("https://jitpack.io")
    }
}
```

Then add what you need:

```kotlin
dependencies {
    // The client and the rules of chess. Plain Kotlin, for Android and the JVM.
    implementation("com.github.halilozel1903.lichess-kotlin:lichess:1.0.0")
    // The board for Jetpack Compose. Brings the client with it.
    implementation("com.github.halilozel1903.lichess-kotlin:lichess-board:1.0.0")
}
```

The board needs `compileSdk` 37.2 or newer, like the Compose version it is built with. An Android app also needs the `INTERNET` permission.

## Usage

**Set your user agent.** Lichess wants to know which app is asking, with a website or a contact address, and may slow down requests that don't say.

**Solve the puzzle of the day**

```kotlin
val puzzle = lichess.dailyPuzzle()
var session = puzzle.start()

val next = session.play(move)            // null when that's not it
if (next != null) session = next
if (!session.isSolved) session = session.reply()
session.hint                             // the move to find
```

**A board to play on**

```kotlin
var position by remember { mutableStateOf(Position.Initial) }

ChessBoard(position, onMove = { move -> position = position.play(move) })
```

**What is on TV**

```kotlin
lichess.tvChannels().forEach { (channel, game) ->
    println("${channel.title}: ${game.user.name} (${game.rating})")
}

lichess.watchTv(TvChannel.Blitz).collect { state -> show(state) }
```

**Players and games**

```kotlin
val best = lichess.leaderboard(PerfType.Blitz, count = 50)
val user = lichess.user(best.first().id)
user.ratings[PerfType.Blitz]?.rating

val game = lichess.games(user.id, count = 1).first()
game.opening?.name
game.positions()                         // to step through it
```

**Chess without a network**

```kotlin
val position = Position.parse("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1")
position.legalMoves(from = Square.of("e1"))
position.san(Move.of("e1g1")!!)          // O-O
position.play("e1g1").fen
```

**When something fails**

```kotlin
try {
    lichess.user(name)
} catch (e: LichessException.NotFound) {
    show("There is no $name")
} catch (e: LichessException.RateLimited) {
    show("Lichess asks to wait a minute")
}
```

## API

| API | What it does |
| --- | --- |
| `watchTv(channel)`, `tvFeed(channel)`, `tvChannels()` | The game on a channel as state, its raw events, and what is on everywhere |
| `dailyPuzzle()`, `puzzle(id)`, `nextPuzzle(angle, difficulty, side)` | Puzzles |
| `user(name)`, `status(names)`, `ratingHistory(name)` | Players |
| `topPlayers()`, `leaderboard(type, count)` | Leaderboards |
| `game(id)`, `games(name, count, type)` | Games |
| `cloudEval(position, lines)` | What the engines of Lichess think of a position |
| `Position`, `Move`, `Square`, `Piece` | The rules of chess |
| `ChessBoard(position, …, onMove)`, `ChessPiece(piece)`, `ChessBoardColors` | The board |

Legal moves follow standard chess and Chess960. Boards of other variants can be shown, but not played by their own rules.

`ratingHistory` comes back empty for many users unless you set a `token`. That is how Lichess answers requests without one.

## Sample app

`./gradlew :sample:installDebug` installs Board Room: the puzzle of the day, live TV and the leaderboards, for phones and tablets.

## License

MIT, see [LICENSE](LICENSE). This is an unofficial library. It is not affiliated with Lichess, which is free, open source and [run on donations](https://lichess.org/patron).
