# Reign of Chess — Developer Guide & Architecture

Welcome to **Reign of Chess** — the story of **shy King Chess** leading his white kingdom against the black army across a chessboard standing in the giant world of humans (*"De såkaldte guder"*).

---

## Project Map (Where Everything Lives)

```text
app/src/main/java/com/lucastestlab/reignofchess/
├── MainActivity.kt                  # Edge-to-edge activity entry point
├── engine/
│   ├── ChessModels.kt               # Pieces, squares, moves, game modes, AI difficulty, King Chess command formatting
│   ├── ChessEngine.kt               # Complete chess rules (legal moves, castling, en passant, promotion, check/checkmate/stalemate)
│   └── ChessAi.kt                   # Minimax + Alpha-Beta AI (Novice, Knight, Grandmaster)
├── gl3d/
│   ├── Math3D.kt                    # 3D vectors, raycast square picking, path sidestep math
│   ├── MeshBuilder.kt               # Procedural 3D chess pieces, articulated King Chess pointing arm, floating orbs & giant table props
│   ├── Chess3DState.kt              # Thread-safe snapshot & walk animation state for the GL render thread
│   ├── Chess3DRenderer.kt           # OpenGL ES 2.0 renderer (World of the Gods, living idle motion, parting pieces, follow-cam)
│   └── Chess3DView.kt               # Compose AndroidView wrapper with 360° orbit drag, pinch zoom & tap picking
├── audio/
│   └── EpicSoundEngine.kt           # Procedural royal D-minor soundtrack (strings, harp, brass & timpani swell during marches)
└── ui/
    ├── ChessGameController.kt       # Central game state, 2D/3D toggle, Confirm/Cancel move staging, AI & animation orchestration
    ├── Board2D.kt                   # Classic 2D chessboard, standard 2D Staunton pieces & shy King Chess speech bubble
    ├── ReignOfChessScreen.kt        # Top 3D/2D toggle bar, viewport switcher, Confirm/Cancel bottom deck & dialogs
    └── theme/
        ├── Color.kt                 # Royal obsidian, antique gold, parchment & emerald glow palette
        └── Theme.kt                 # Material 3 dark royal theme
```

---

## How the Key Features Work (Easy Tweaks Guide)

### 1. Switching Between 3D & 2D
- Controlled by `ChessGameController.viewMode` (`ViewMode.MODE_3D` / `ViewMode.MODE_2D`).
- Switching never resets your match, staged move, or turn — both views read from the same `ChessGameController`.

### 2. Confirm / Cancel Flow
- Tapping a piece selects it (`selectedSquare`) and calculates `legalMovesForSelected`.
- Tapping a legal destination sets `stagedMove` (lighting up the destination square and showing **Confirm** / **Cancel** in `BottomRoyalDeck`).
- **Cancel** clears `stagedMove` so you can pick a different square.
- **Confirm** triggers `executeAnimatedMove`, swelling the epic music and marching the piece across the board!

### 3. Living 3D Warriors & World (`Chess3DRenderer.kt` & `MeshBuilder.kt`)
- **Articulated 3D Characters (3D only; 2D stays classic)**:
  - **Pawn**: Kettle-helmed foot soldier with animated striding legs, tunic, kite shield, and spear/pike.
  - **Rook**: Fortress juggernaut in castle-battlement helmet & heavy plate armor wielding a massive siege battle-axe.
  - **Knight**: Armored knight with plumed helmet, kite shield & broadsword riding a 4-legged galloping warhorse.
  - **Bishop**: Robed battle-cleric in pointed mitre carrying a tall mystic crystal-topped staff.
  - **Queen**: Crowned warrior-queen in royal mantle with shield and gleaming longsword.
  - **King (Shy King Chess & Dark Monarch)**: Royal cape, cross-topped sovereign crown, defensive shortsword, and Royal Command Scepter (which King Chess raises to point at his chosen white subject!).
- **Walking, Galloping & Combat Strikes**: Legs and arms swing during marches, warhorses gallop when leaping, and capturing warriors swing/thrust their weapon on impact.
- **Floating directional spheres ("svævende kugler")**: Drawn in `drawFloatingDirectionSpheres()` above legal destinations and along the staged move's path.
- **Pieces making room ("give plads til hinanden")**: In `drawPieces()`, `Math3D.distanceAndPushAwayFromSegmentXZ()` smoothly pushes nearby pieces sideways with stepping legs while a moving piece walks past.
- **Cinematic Follow-Cam**: `updateCamera()` smoothly blends the camera behind/beside the walking piece as it heads to the illuminated square, then glides back to your orbit view.
- **Grand Medieval Chess City**: `drawMedievalChessCity()` surrounds the chessboard plaza with a chess-piece-scaled medieval city: King Chess's White Royal Castle (South), the Black Kingdom's Obsidian Citadel (North), half-timbered houses & tavern, striped market stalls, blacksmith forge, town fountain, trees, flickering street braziers, and fortified outer city walls. Zoom all the way in (`orbitDistance` down to `2.6f`, pitch down to `8°`) for a street-level view!

### 4. Classic 2D & King Chess Speech Bubble (`Board2D.kt`)
- Pieces are drawn as crisp classic Staunton silhouettes (`Classic2DChessPiece`).
- `KingChessSpeechBubble` displays shy King Chess's portrait alongside the formatted move command from `ChessMove.formatKingChessCommand()` (`"[PieceName] [from] to [to]"`).

### 5. Epic Music & Custom Crossing Track Hook (`EpicSoundEngine.kt`)
- Runs a lightweight procedural royal soundtrack & SFX out of the box.
- **Drop-in Custom Crossing Music**: Place your custom epic music file at `app/src/main/res/raw/crossing_march.mp3` (or `.wav` / `.ogg`), and `EpicSoundEngine` automatically loads and plays it via `MediaPlayer` whenever pieces cross the board!
- Automatically pauses when the app goes to background (`ON_PAUSE`) and resumes on `ON_RESUME`.

---

## Running Verification Tests

```powershell
.\gradlew.bat app:testDebugUnitTest app:assembleDebug
```
