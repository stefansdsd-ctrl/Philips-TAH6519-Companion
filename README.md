# Philips TAH6519 Companion

Modern Android companion app for Philips TAH6519 over-ear ANC headphones.

## Features (v3.0.0)
- **Dashboard**: live connection status, battery %, source (HFP / reflection), remaining time estimate
- Battery history chart + linear-regression drain rate
- CSV export of battery history (clipboard)
- Preferred device MAC + bonded device list
- Auto-refresh every 15s (toggleable) + Bluetooth event refresh
- Low-battery alert threshold (settings)
- **Now Playing** via Notification Listener (Spotify, YouTube Music, …)
- Media controls: play/pause/next/prev, volume, mute
- **Seek ±15s** (rewind / fast-forward)
- System equalizer + BassBoost + Virtualizer + LoudnessEnhancer
- 5-band EQ with frequency labels + presets (Flat, Bass, Vocal, Treble, Pop, Rock, Dynamic Bass)
- Custom EQ presets: save and load
- Dutch UI, Material 3, R8 minify

## Setup Notification Listener
1. Open Media screen → "Open instellingen"
2. Enable **TAH6519 Companion** under Notification access
3. Play music in Spotify / YouTube Music / etc.

## Notes
- Battery via HFP indicators / reflection API
- EQ applies to global audio session 0
- ANC via physical button only (official app has Adaptive ANC)

Built with Kotlin + Jetpack Compose.

Version 3.0.0: Full dashboard, battery history + CSV, media seek ±15s.
