# Philips TAH6519 Companion

Modern Android companion app for Philips TAH6519 over-ear ANC headphones.

## Features
- Live connection status & battery monitoring (reflection + HF indicators, prefers HF)
- Device MAC address display + preferred device MAC support
- Battery history + chart + improved drain rate (linear regression) + remaining time estimate
- Official playtime estimate: ~40h ANC / ~80h without
- Battery source indicator + tips + CSV export
- Persistent status notification + configurable low battery alert
- Auto-refresh on Bluetooth events + periodic (15s, toggleable)
- **Now Playing via Notification Listener** (Spotify, YouTube Music, etc.)
- Media controls: play/pause/next/prev, volume, mute
- System equalizer + BassBoost + Virtualizer + LoudnessEnhancer
- EQ 5-band with frequency labels (60Hz-14kHz) + presets (Flat, Bass, Vocal, Treble, Pop, Rock, Dynamic Bass)
- **Custom EQ presets**: save and load your own 5-band settings
- Settings: alert threshold, auto-refresh, preferred device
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

Version 2.9.0: Custom EQ presets opslaan/laden.
