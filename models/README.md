# Modelle

`aiy_food_v1.tflite`: Bildklassifikator für Gerichte (Google AIY Vision Classifier Food V1,
MobileNet V1, 192 × 192, 2023 Gerichte), Lizenz Apache 2.0. Die App lädt die Datei beim
ersten Einrichten der Offline-Fotoerkennung von hier (raw.githubusercontent.com), prüft die
SHA-256-Prüfsumme und führt sie mit ML Kit auf dem Gerät aus.

SHA-256: `03dd6d9129501f97be00775d9e17b5d9ad13be730149352adb8f4ca953b7a650`

Die Namen (`app/src/main/assets/vision/food_labels.txt`) stecken auch in den Metadaten des Modells.
Die Zuordnung zu deutschen Lebensmitteln steht in `data/FoodMap.kt`.
