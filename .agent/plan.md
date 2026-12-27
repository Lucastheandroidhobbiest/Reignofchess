# Reign of Chess — Development Plan

**Last Roadmap Check:** 2026-12-27
**Last Build & Device Verification:** 2026-12-27 (`SM_X130` / `R8YL917AASX`, 1340×800 landscape)
**Reference:** `roadmap.md` & `.android-studio/skills/lucas-guidelines/SKILL.md`

---

## Completed, Approved by Lucas & Pushed to GitHub (`origin/master`)
- [x] **2026-12-27 — Combat Mode Camera Overhaul (`Chess3DRenderer.kt`, `ChessGameController.kt`)**:
  - Added board-piece occlusion scoring (`computeOcclusionScore` + `pickClearCombatSide`) so Combat Mode, Spectator, King Command, and Walk Spawn shots pick unobstructed vantage points and never clip behind standing pieces.
  - Replaced frozen tripod cuts with smooth cinematic dolly/push-in motion across all 3 combat beats:
    1. Duel Opening (`0.00..0.36`): clear elevated side two-shot pushing in as weapons draw.
    2. Wooden-Eyes Spectator Reaction (`0.36..0.64`): unobstructed 3/4 reaction close-up with gentle slow drift.
    3. Decisive Blow Hero Angle (`0.64..1.00`): distinct angled reverse close-up on the attacker's winning strike with damped impact shake.
  - Smoothed Sideline Farewell pull-back tracking the defeated classic Staunton piece arcing to its East/West tray.
  - Tuned default combat (`3400ms`) & sideline (`1850ms`) durations so each cinematic beat breathes cleanly.
- [x] **2026-12-27 — Landscape Lock & Full 100% Brightness (`AndroidManifest.xml`, `MainActivity.kt`, `ReignOfChessScreen.kt`)**:
  - Locked activity to `sensorLandscape` + `android:appCategory="game"` + `BRIGHTNESS_OVERRIDE_FULL` + `FLAG_KEEP_SCREEN_ON` + immersive transient system bars.
  - Redesigned Game Screen into a sleek floating landscape HUD so 100% of the viewport showcases the 3D world (and crisp side-by-side layout in 2D mode).
- [x] **2026-12-27 — Home Screen & Smooth Play Camera Turn (`HomeAndCreditsScreens.kt`, `Chess3DRenderer.kt`, `Chess3DView.kt`)**:
  - Floating midair chess-themed logo (bobbing golden royal crown & checkerboard shield crest + metallic gold `REIGN OF CHESS` title) over the live orbiting 3D medieval world.
  - Common buttons: **PLAY** / **RESUME PLAY**, **OPTIONS**, **CREDITS**, and quick **Sound** pill.
  - Official copyright footer: `© 2026 Lucky Entertainment • All Rights Reserved`.
  - Clicking **PLAY** smoothly turns the 3D camera over 1.35s (`easeInOutCubic`) straight into the **Reset Cam** gameplay vantage.
- [x] **2026-12-27 — Credits Screen (`HomeAndCreditsScreens.kt`)**:
  - Dedicated cards & custom vector logos for **Antigravity (Gemini Neon / High)**, **Suno AI**, and **Android Studio**, plus mini-logos for **Kotlin**, **Jetpack Compose**, **OpenGL ES 2.0**, and **Gradle**.
  - Transitions into a warm **"THANKS FOR PLAYING!"** closing screen before automatically returning to the Home Screen.
- [x] **2026-12-27 — Roaming Town Peasants & Off-Duty Pieces (`Chess3DRenderer.kt`)**:
  - Added 10 free-walking villagers, off-duty pawn guards, village scholars, and a patrolling off-duty mounted rider strolling with natural pauses around the fountain plaza, market stalls, blacksmith forge, and castle gates.
- [x] **2026-12-27 — Sky-Floating Home Logo & Buttons + Tighter Straight-Forward Sky Descent (`HomeAndCreditsScreens.kt`, `Chess3DRenderer.kt`)** *(Lucas Feedback + Side-View Sketch)*:
  - Added `drawMedievalSky` (twilight sky, glowing harvest moon & halo, 16 drifting clouds, 44 twinkling stars).
  - Positioned `HOME_SHOWCASE` camera stationary in the sky directly behind White (`HOME_SKY_EYE = (0, 11.4, 11.0)`, `HOME_SKY_TARGET = (0, 11.4, -2.0)`) with **zero rotation** pointing **straight forward** horizontally at the centered floating logo & bobbing `PLAY`/`OPTIONS`/`CREDITS` buttons — tightened vertical drop & transition (`0.95s` `easeInOutCubic`) for a crisp sky-to-board glide.
- [x] **2026-12-27 — Chosen-Side (White/Black) Hand Placement Ceremony + Hard Non-Clipping Solver + Zero-Jumpcut Walk Settle (`Chess3DRenderer.kt`, `Chess3DView.kt`, `Chess3DState.kt`, `ChessGameController.kt`, `HomeAndCreditsScreens.kt`, `ReignOfChessScreen.kt`)** *(Lucas Feedback)*:
  - Added **White / Black side selection** right on the sky-floating Home Screen (`SIDE: White | Black`) and in **Options** (`Choose Your Side`), with full AI side support, camera facing behind your chosen side (`yaw = 0°` for White / `180°` for Black), and ceremony completion callback so AI waits until the game is ready to begin.
  - Upgraded the match-start floating hand ceremony: the opponent's 16 pieces already sit on the board as classic regular Staunton chess pieces while **only the floating human hand** places all 16 of your chosen side's pieces (White or Black) along the board in close-up (pawns -> back rank -> signature hero close-up holding & placing the King on `e1`/`e8`). Both opponent and player pieces stay regular Staunton pieces until the final piece is placed and the hand lifts away, then the camera sweeps smoothly behind your pieces and the golden awakening wave reveals all 32 living 3D entities (tap/drag anytime to skip).
  - **2026-12-27 — Tight Lane-Only Real-Time Piece Spacing & Zero Pushing (`Chess3DRenderer.kt`)** *(Lucas Feedback: "they still push against each other")*:
    - Replaced oversized physical radii (`0.39..0.48`) and oversized corridor (`1.58..1.85`, which triggered bystanders `1.0` square away into domino shoving) with mesh-accurate physical radii (`Pawn 0.30`, `Bishop 0.31`, `Queen/King 0.32`, `Rook 0.34`, `Knight 0.39`) and a strict `< 1.00f` lane-only trigger (`neededClearDist <= 0.88f`, `triggerDist <= 0.93f`) with a segment-projection filter (`projT in -0.06f..1.06f`) so adjacent-file bystanders and pieces behind the mover stay still.
    - Yielding pieces step only the exact deficit needed (`neededClearDist - segDist`), and the 6-pass non-penetration solver protects stationary bystanders (`85%` mover-side adjustment vs `15%` stationary bystander) so yielding never cascades into neighbors.
    - Replaced the Knight L-corner Bezier (which passed straight through pawn `g2` at `dist = 0.06`) with a direct diagonal centerline corridor `fromW -> toW` passing dead-center (`0.447f` from each flanking pawn, `>= 0.894f` from all others), so on `Nf3` only `f2` and `g2` part cleanly into open space without pushing `e2`, `h2`, or rank 1.
    - Added opposite non-clipping separation arcs for Castling (`+0.34f` King / `-0.36f` Rook).
  - **2026-12-27 — Full 3D ↔ 2D Parity (`Board2D.kt`, `ChessGameController.kt`, `ReignOfChessScreen.kt`)** *(Lucas Feedback: "make things the same for the 2D view of the game - where the piece, such as the knight, is given space to move, in the same speed as the 3D version")*:
    - Unified `ChessGameController.executeAnimatedMove` so 2D uses the **exact same timing & march speed** as 3D (King Command `1200ms`/`760ms` -> Bow `950ms` -> Walk `1220 + dist * 185ms` -> Arrival Settle `380ms` + `100ms` cushion -> Combat `3400ms` -> Sideline Farewell `1850ms`, plus identical march/combat music & clash triggers).
    - Built `Board2DSpacingEngine` in `Board2D.kt` using the exact same board-space physics as `Chess3DRenderer` (accurate radii `0.30..0.39`, `< 1.00f` lane-only trigger with projection filter, exact deficit yield, 6-pass non-penetration solver with `85%/15%` stationary-bystander protection, direct centerline Knight gallop, and opposite Castling separation arcs) rendered on a draw-phase 60 FPS overlay `Canvas` with zero Composable recomposition overhead.
    - Added 2D Chosen-Side orientation (White or Black at bottom), 2D Floating Hand Opening Ceremony + golden awakening wave (pieces remain regular classic Staunton silhouettes until awakened into living 2D pieces with unique idle animations & gaze tracking), Combat clash sparks, and left/right Captured Sideline Trays.
  - Eliminated destination-square jumpcuts via GL-thread / Compose frame-loop clock synchronization (`animFirstSeenStartMs`/`animLocalOriginMs`), smooth walk-end deceleration + dedicated `380ms` arrival settle phase (`settleDurationMs`) + `100ms` controller handoff cushion, persistent per-piece yaw smoothing (`pieceRenderYaw`), and smooth camera glide from King Command into behind the walking piece.

---

## Feedback Log
- **2026-12-27 (Lucas):** Loved the spinning board and town camera, requested that both the logo and buttons float up in the sky and smoothly descend behind the pieces when pressing Play, and requested improved real-time space-making when 3D pieces move past teammates.
- **2026-12-27 (Lucas — Side-View Sketch):** Clarified exact Home camera geometry: stationary **in the sky with no rotation**, pointing **straight forward** horizontally at the Menu & Logo, then descending smoothly into the ~45° view behind White's pieces on Play.
- **2026-12-27 (Lucas):** Requested a slightly smaller sky-to-board transition AND a match-start **God's Great Human Hand** scene picking up and placing classic regular chess pieces (showing the human hand holding the regular piece) before turning back to the board to reveal the living entities.
- **2026-12-27 (Lucas):** Refined the board-preparation ceremony so the floating hand (hand-only) places the player's chosen side (**White or Black**) in close-up along the board while both opponent and player pieces stay regular Staunton pieces until the game is ready to begin, and requested strict zero clipping/pushing between pieces plus zero destination jumpcuts when walking.
- **2026-12-27 (Lucas):** Reported *"they still push against each other 😊"* -> Diagnosed domino-shove root causes (oversized `1.58..1.85` corridor triggering bystanders `1.0` square away + Knight L-corner Bezier cutting straight through `g2`), fixed with mesh-accurate radii, `< 1.00f` lane-only trigger + projection filter, exact deficit yield, stationary-bystander protection, direct centerline Knight corridor, and Castling separation arcs -> **Verified live on `SM_X130` (`R8YL917AASX`) with `Nf3`.**
- **2026-12-27 (Lucas):** Requested making 2D view match 3D (giving pieces such as the Knight space to move at the exact same speed as 3D) -> **Implemented full 3D ↔ 2D parity (`Board2DSpacingEngine`, unified move speed/timing, chosen-side orientation, 2D Floating Hand Ceremony, combat clash & sideline trays) and verified live on `SM_X130` (`R8YL917AASX`).**

---

## Verification Log (2026-12-27)
- `app:testDebugUnitTest`: **11 passed, 0 failed**
- `app:assembleDebug`: **BUILD SUCCESSFUL**
- Deployed to `R8YL917AASX` (`SM_X130`, `1340×800` landscape)
- Verified via `ui_state`, `take_screenshot`, `adb_shell_input`, and `read_logcat`:
  - Verified sky-floating Home Screen with `SIDE: White | Black` selector, White/Black chosen-side hand ceremony + awakening wave, live 3D & 2D `Nf3` Knight walk through `f2`/`g2` at identical speed without domino pushing, live 2D Floating Hand Ceremony on `New Match`, and clean zero-error Logcat.
  - Reset cleanly to the fresh Home Screen for Lucas.

---

## Future Additions (Backlog from `roadmap.md`)
- [ ] Custom cinematic music composed on Lucas's Christmas keyboard (`res/raw/piece_track.mp3`, `res/raw/combat_track.mp3`).
- [ ] Custom foley & handheld instrument sound effects.
- [ ] Free-roam 3D King Chess kingdom hub (virtual touchpads to move King Chess around for upgrades, perks, and more).
