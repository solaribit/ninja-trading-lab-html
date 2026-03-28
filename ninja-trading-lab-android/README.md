# Ninja Trading Lab Android

A Jetpack Compose rewrite of the Trading Compounding Projection Lab. It mirrors the HTML form while using native Android UI and local caching for FX rates.

## Features
- Currency selector for USD/GBP/EUR/ZAR with live rate lookup via open.er-api.com (API key optional).
- Form inputs for starting balance, daily return, duration, top-ups, and frequency.
- Quick presets for 12/24 months and a reset action.
- Projection summaries for 12 months and custom durations with CAGR estimates.
- Inline line chart showing balance vs. contributions using Compose `Canvas`.

## Building
1. Install Android Studio or command-line Android SDK (compileSdk 34, minSdk 26).
2. From the project root, create a `local.properties` pointing to your SDK if needed.
3. Build or run the `app` module as usual (Compose compiler extension 1.5.8).

> Gradle wrapper files are not included; use your environment's Gradle 8.2+ to build.

## Repository layout

This folder is ready to be the root of a standalone repository named `ninja-trading-lab-android`. If you want to split it out, see `EXPORTING.md` for exact commands to initialize a repo and push to your GitHub remote.
