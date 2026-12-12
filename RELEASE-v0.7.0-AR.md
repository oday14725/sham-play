# Sham Play 0.7.0 — Android Native Preview

## What changed
- The application shell now uses Kotlin and Jetpack Compose.
- Native home screen, games catalog and bottom navigation.
- Native 15×15 Gomoku for local play, with win/draw detection and a simple CPU opponent.
- Native register/login connected to the existing Cloudflare Worker.
- Session tokens are encrypted at rest using Android Keystore.
- Native wallet screen connected to the existing wallet endpoints: Binance USDT TRC20 deposits, TXID verification, balance display, manual withdrawal requests and withdrawal history.
- Online and paid XO matches remain in the existing WebView layer temporarily so the current WebSocket matchmaking and Coins settlement are preserved.
- Chess is shown as a planned game only; no chess rules engine or online matchmaking is included yet.

## Deposit address
The Worker deposit receive address is configured as the supplied TRON address. It passed the TRON Base58Check checksum and the Worker deployment preflight. The application labels it as a Binance USDT TRC20 deposit address. Verify in the Binance app that this exact address is shown for USDT with the TRON (TRC20) network before sharing it with players.

## Build
In Termux, enter the project folder and switch to the development branch. Then set ANDROID_HOME and ANDROID_SDK_ROOT to your SDK path, install Android SDK Platform 35 and Build Tools 35.0.0, and run build-termux.sh.

## Important
This is a development preview branch. Do not replace the stable release until the latest build passes and login, wallet, free Gomoku, online matching and paid-match flows have been tested on a real device.
