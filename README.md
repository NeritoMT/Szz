# FretPulse

Juego rítmico de 5 carriles para Android construido de forma nativa en **Kotlin + Jetpack Compose** (sin backend), compatible con paquetes de canciones de Clone Hero.

> Nota: Este proyecto fue generado en un entorno nativo Android (Kotlin/Gradle/Compose) en lugar de React + Vite + Capacitor, por lo que no requiere Node.js ni `npx cap add android` para compilar el APK. El modo inmersivo horizontal y el soporte para recorte de pantalla (`shortEdges`) ya están configurados directamente en `AndroidManifest.xml`, `themes.xml` y `MainActivity.kt`.

## Características

- **Compatibilidad con Clone Hero**: importa archivos `.zip` o carpetas con `notes.chart` o `notes.mid`, `song.ini` y pistas de audio separadas (`.ogg`, `.mp3`, `.opus`, `.wav`).
- **Parsers propios**:
  - `.chart`: `[Song]` (`Resolution`, `Offset`), `[SyncTrack]` (`B = BPM x 1000`, `TS`), `[Events]`, `EasySingle`/`MediumSingle`/`HardSingle`/`ExpertSingle`, notas `0–4`, `N 5` (forzado), `N 6` (tap), `N 7` (abierta) y `S 2` (poder estrella).
  - `.mid`: pista `PART GUITAR`, bases Easy `60` / Medium `72` / Hard `84` / Expert `96`, `116` (poder estrella), forzado HOPO/rasgueo y SysEx abiertos/tap.
  - `song.ini`: `name`, `artist`, `charter` y `delay`.
- **Jugabilidad**: mástil en perspectiva a 60 FPS, acordes, sostenidas, HOPO, tap, abiertas, poder estrella, medidor de rock, combo, multiplicador `x4` (`x8` con estrellas), pausa automática al pasar a segundo plano y pantalla de resultados.
- **Controles y hitboxes**: modo **Táctil** y modo **Clásico** (trastes + zona de rasgueo), multitáctil con deslizamiento entre carriles, altura/tamaño/opacidad/bordes ajustables con vista previa y soporte de teclado físico configurable.
- **Audio y calibración**: mezcla de pistas en tiempo real con `AudioTrack` (`MODE_STREAM`) y soporte multipista (`MediaPlayer`), reloj guiado por audio (nunca por frames) y calibrador de offset interactivo.
- **3 canciones originales incluidas**: *Voltaje Nocturno*, *Sobrecarga* y *Brasas del Solo*.

## Compilar el APK en GitHub Actions

1. Sube este proyecto a un repositorio de GitHub.
2. El workflow `.github/workflows/android.yml` se ejecutará automáticamente al hacer `push` en `main` o `master`.
3. También puedes lanzarlo manualmente desde la pestaña **Actions → Build Android APK → Run workflow**.
4. Cuando termine, descarga el artifact **`FretPulse-debug-apk`** (`app-debug.apk`).

El workflow configura **JDK 21**, **Android SDK**, **Gradle wrapper**, prepara `debug.keystore` automáticamente (decodificando `debug.keystore.base64` si existe o generando uno con `keytool`), ejecuta las pruebas unitarias y compila `:app:assembleDebug`.

## Compilar en local

Requisitos: **JDK 21** y **Android SDK**.

```bash
chmod +x ./gradlew
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

El APK generado estará en:

```text
app/build/outputs/apk/debug/app-debug.apk
```
