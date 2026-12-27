# AirControl — v2.0.0 Full Source Project

Native Kotlin + Jetpack Compose Android audio player with a real-time **10-band PCM DSP Audio Engine**, background `MediaSessionService`, live FFT spectrum visualizer, playlist queue, Bluetooth/output route monitoring, and full Android AudioEffect diagnostics.

## What's New / Fixed in v2.0.0
- **Fixed critical BassBoost & Virtualizer bug**: v1.0 multiplied `0f..1f` by `10` (capping effects at 1% strength). Now properly scaled to `0..1000` and re-applied on every audio session change.
- **Real 10-Band Biquad DSP Engine** (`AirControlAudioProcessor` + `DspEngine`):
  - Works identically on **every** Android phone regardless of OEM driver band limits.
  - 10 ISO peaking EQ bands (`31 Hz` to `16 kHz`) with interactive real-time frequency response curve.
  - Preamp gain (`-12 dB .. +12 dB`), Bass Low-Shelf (`85 Hz`), Treble High-Shelf (`10 kHz`), Soft Peak Limiter (anti-clipping), Mid/Side Stereo Width (`Mono` ↔ `Natural` ↔ `Wide`), L/R Balance, and smooth **8D Stereo Auto-Pan** LFO.
  - Master **DSP On / Bypass (A/B)** toggle.
  - 12 built-in presets (`Flat`, `Bass Boost`, `Deep Sub`, `Vocal`, `Pop`, `Rock`, `Electronic`, `Hip-Hop`, `Classical`, `Acoustic`, `Podcast`, `Night Mode`) + **Save / Delete custom presets**.
- **Real-Time FFT Spectrum Visualizer & Peak/RMS Meters**: Computed straight from processed PCM output (no `RECORD_AUDIO` permission needed).
- **Background Playback Service (`MediaSessionService`)**: Lock screen controls, media notification, Bluetooth AVRCP buttons, audio focus handling, auto-pause on headphone disconnect (`handleAudioBecomingNoisy`), and rotation survival.
- **Complete Player & Queue**: Multi-file picker, persistable URI permissions, ID3 metadata + scaled cached album art, seekbar, `-10s`/`+10s`, skip previous/next, shuffle, repeat (`Off` / `All` / `One`), speed (`0.5x–2.0x`), pitch, sleep timer (`15/30/45/60m` or `End of track`), and saved queue/settings persistence.
- **Live Output & Bluetooth Monitor (Device Tab)**: Real-time detection of Bluetooth A2DP/BLE Audio, wired headset, USB DAC, and speaker; synced `STREAM_MUSIC` volume slider & mute; safe Android 12+ `BLUETOOTH_CONNECT` paired device listing; shortcuts to Bluetooth, Sound, and System EQ panels; AudioEffect hardware diagnostics table.
- **Open-With Support**: Handles `ACTION_VIEW` for `audio/*` files directly from file managers.
- **App Polish**: Dark launch theme (zero white flash), adaptive vector launcher icon, edge-to-edge UI, Gradle 8.9 wrapper, JUnit DSP & formatter tests, and upgraded GitHub Actions workflow.

## Honest Platform Limitations
- AirControl's DSP processes audio played **inside AirControl**. Android restricts ordinary third-party apps from universally intercepting all other apps' audio streams.
- Software **8D Stereo Auto-Pan** and **Stereo Width** widen and rotate stereo channels; they are not hardware head-tracking or 360° object audio.
- True **Active Noise Cancellation (ANC)**, proprietary earbud battery levels, and firmware controls require supported earbud hardware and manufacturer APIs.
- Optional **System AudioEffects** (hardware EQ, BassBoost, Virtualizer, LoudnessEnhancer) depend on the phone's audio driver.

## Build APK Using GitHub Actions
1. Upload all project files (including `.github/workflows/android.yml` and `gradle/`) to a GitHub repository.
2. Open **Actions → Build AirControl APK → Run workflow**.
3. Download artifact `AirControl-debug-apk` and install `app-debug.apk`.

## Local Build & Tests
Requires JDK 17+ and Android SDK Platform 35 / Build Tools 35.0.0:
```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleDebug
```
Output APK: `app/build/outputs/apk/debug/app-debug.apk`
