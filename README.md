# ChessVision AI

**Intelligent Chess Analysis & AI Chess Coach for Android**

> *"Scan your chessboard. Discover the strongest moves. Understand the strategy behind every decision."*

ChessVision AI is an Android application built with **Kotlin**, **Jetpack Compose**, **Material 3**, **CameraX**, **OpenCV**, **TensorFlow Lite**, **Stockfish 17 (UCI)**, **Room**, and **DataStore** that turns your smartphone into an intelligent physical chessboard scanner, tactical/positional analysis engine, and interactive chess coach.

---

## Key Capabilities

1. **Physical Chessboard Camera Scanning (`vision/camera`, `vision/boarddetection`)**
   - Live rear-camera scanning with **CameraX** and real-time 4-corner quadrilateral detection overlay using **OpenCV** (`Canny`, `findContours`, `approxPolyDP`).
   - Automatic perspective distortion correction (`warpPerspective`) to a top-down `640×640` board and `8×8` square slicing.
   - Upload existing chessboard photos via Android Photo Picker or enter positions manually.

2. **Piece Detection & Interactive Board Reconstruction (`vision/piecedetection`, `recognition`)**
   - Supports all 12 chess piece classes (`white_pawn`..`white_king`, `black_pawn`..`black_king`) via a **YOLOv8 TensorFlow Lite** interface (`TFLiteYoloPieceDetector` + `YoloPostProcessor` NMS & square mapping).
   - Honest fallback behavior: when `app/src/main/assets/models/chess_yolov8n.tflite` is not present, `OccupancyHeuristicAnalyzer` estimates square occupancy/piece polarity and explicitly prompts the user to verify/correct on the interactive **Board Recognition & FEN** screen.
   - Full interactive piece editor (move pieces, place/remove from the 12-piece palette, flip White/Black orientation).

3. **Complete FEN Generator & Position Validator (`domain/chess`)**
   - Pure-Kotlin FIDE-compliant chess core (`ChessBoard`, `MoveGenerator`, `FenCodec`, `SanCodec`, `PgnCodec`).
   - Configures active color, castling availability (`KQkq`), en passant target square, halfmove clock, and fullmove number.
   - Rejects invalid positions (missing/adjacent kings, pawns on rank 1 or 8, inactive side in check) before invoking Stockfish.

4. **On-Device Stockfish 17 MultiPV Analysis (`engine/stockfish`, `engine/uci`)**
   - Real native **Stockfish 17** UCI engine bundled per ABI in `app/src/main/jniLibs/<abi>/libstockfish.so` (`arm64-v8a`, `armeabi-v7a`, `x86_64`).
   - Configurable **MultiPV line count (1–10+ moves)** so users can analyze any number of candidate moves—not limited to 2—with Gold (#1), Silver (#2), and Green/Blue (#3..#N) arrows and interactive engine lines.
   - **Left Vertical Engine Evaluation Bar** beside the chessboard (Chess.com-inspired layout) with animated advantage fill and score readout.
   - **Both-Sides Predictions**: Computes the active side's top candidate moves, the opponent's top 2 replies to every candidate move, and the opponent's immediate threats in the current position.
   - Configurable search depth presets: **Fast (10)**, **Balanced (15)**, **Deep (20)**.

5. **Explainable Chess Reasoning Engine & AI Coach (`domain/analysis`, `ai/`)**
   - Deterministic `ChessReasoningEngine` extracts grounded findings across four categories:
     - **A. Tactical**: Forks, pins, skewers, discovered attacks, checks/checkmates, hanging pieces, material captures, tactical sacrifices, forcing moves.
     - **B. Positional**: Center control, piece development, castling/king safety, open/semi-open files, outposts, piece mobility.
     - **C. Defensive**: Resolving check, escaping attacks, defending vulnerable pieces, active counterplay.
     - **D. Strategic**: Pawn breaks, passed pawns, simplification when ahead, endgame king centralization, king-zone pressure.
   - **AI Explanation Generator**: Integrates with any OpenAI-compatible LLM API (or the included optional FastAPI backend in `backend/`) to produce structured JSON explanations at **Beginner**, **Intermediate**, or **Advanced** levels—strictly grounded in Stockfish output. When no API key is configured, falls back transparently to `LocalExplanationComposer`.
   - **Interactive AI Chess Tutor**: Contextual chat assistant aware of the current FEN, Stockfish lines, threats, and reasoning findings, with suggested coaching questions.

6. **Live Automatic Move Tracking (`vision/tracking`)**
   - `TemporalMoveTracker` monitors consecutive warped camera frames, filters hand occlusion and global lighting drift, and matches observed square deltas against legal chess moves to automatically update FEN and re-run Stockfish.

7. **Local Persistence & Settings (`data/`)**
   - **Room Database** (`SavedAnalysisEntity`, `TutorMessageEntity`) for saving, reopening, replaying moves/PGN, and deleting analyses.
   - **Jetpack DataStore** (`SettingsRepository`) for board themes, difficulty level, engine depth, camera orientation, audio feedback, language, privacy mode, and API configuration.

---

## Architecture

```text
com.chessvision.ai
├── ai/             # LLM API client, prompt builder, JSON explanation generator, AI tutor
├── data/           # Room database, DataStore preferences, session & history repositories, models
├── domain/         # FIDE chess rules/FEN/SAN/PGN, ChessReasoningEngine, AnalyzePositionUseCase
├── engine/         # Stockfish UCI transport, parser, binary locator, lifecycle manager
├── presentation/   # Material 3 dark theme, Canvas vector chessboard + arrows, 10 Compose screens
├── utils/          # Image loading/EXIF rotation, sound feedback, AppResult
└── vision/         # CameraX utilities, OpenCV board detector & warp, TFLite YOLO, move tracker
```

---

## Screens

1. **Splash Screen**
2. **Onboarding Screen**
3. **Home Dashboard**
4. **Camera Scanning Screen** (with live corner overlay & Auto Move Tracking)
5. **Chessboard Recognition & FEN Screen**
6. **Chess Analysis Screen** (Gold/Silver cards, arrows, animated moves, opponent prediction)
7. **AI Move Explanation Screen** (Beginner/Intermediate/Advanced + JSON payload viewer)
8. **Interactive AI Tutor Screen**
9. **Game History Screen**
10. **Settings Screen**
