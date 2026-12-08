ChessVision AI — YOLOv8 TensorFlow Lite Model

Bundled model:
  app/src/main/assets/models/chess_yolov8n.tflite
  Source: NAKSTStudio/yolov8m-chess-piece-detection (best_f16.tflite, AGPL-3.0)
  Input:  [1, 640, 640, 3] RGB float32 normalized to [0.0, 1.0]
  Output: [1, 17, 8400] (cx, cy, w, h + 13 class probabilities matching labels.txt)

Classes (labels.txt):
  0: board
  1..6:  white_king, white_queen, white_rook, white_bishop, white_knight, white_pawn
  7..12: black_king, black_queen, black_rook, black_bishop, black_knight, black_pawn
