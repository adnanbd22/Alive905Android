# Alive 90.5FM Android App — Complete Project Documentation (Version 1.0)

> **Official Technical Architecture, User & Operations Guide**\
> **Station / Organisation:** Alive 90.5FM — Cumberland Community Radio (Baulkham Hills / Hills District, NSW, Australia)\
> **Application ID:** `au.com.alive905.radio` • **Version:** `1.0`\
> **Website:** [www.alive905.com.au](https://www.alive905.com.au)\
> **Intended Audience:** Station Volunteers, Non-Technical Maintainers, IT Support, and Android Developers

---

## Table of Contents

1. [Project Overview](#1-project-overview)
2. [Complete Feature List](#2-complete-feature-list)
   * [2.1 Live Radio & Song Discovery](#21-live-radio--song-discovery)
   * [2.2 Program Guide & Show Directory](#22-program-guide--show-directory)
   * [2.3 On-Demand Podcasts & Private Offline Downloads](#23-on-demand-podcasts--private-offline-downloads)
   * [2.4 Alarms, Alerts & Personal Stats](#24-alarms-alerts--personal-stats)
   * [2.5 Ecosystem & Adaptive Design](#25-ecosystem--adaptive-design)
3. [App Showcase (With Screenshot Placeholders)](#3-app-showcase-with-screenshot-placeholders)
   * [3.1 Listen Tab — Idle Launch & Active Live Player](#31-listen-tab--idle-launch--active-live-player)
   * [3.2 Program Guide & Programs Directory](#32-program-guide--programs-directory)
   * [3.3 Show Detail, Presenter Gallery & On-Demand Episodes](#33-show-detail-presenter-gallery--on-demand-episodes)
   * [3.4 Settings, Private Download Manager & My Alive Stats](#34-settings-private-download-manager--my-alive-stats)
   * [3.5 Home Screen Widget, Quick Settings Tile & Station Info](#35-home-screen-widget-quick-settings-tile--station-info)
4. [System Architecture & Plain-English Mental Model](#4-system-architecture--plain-english-mental-model)
5. [Project Folder & File Map](#5-project-folder--file-map)
6. [How Everything Connects (Data & Control Flow)](#6-how-everything-connects-data--control-flow)
   * [6.1 Walkthrough 1: What Happens When a Listener Taps "Play"](#61-walkthrough-1-what-happens-when-a-listener-taps-play)
   * [6.2 Walkthrough 2: Cache-First Cold App Startup](#62-walkthrough-2-cache-first-cold-app-startup)
7. [Deep Dive: How Every Core System & Logic Works](#7-deep-dive-how-every-core-system--logic-works)
   * [7.1 Live Radio & On-Demand Audio Engine](#71-live-radio--on-demand-audio-engine)
   * [7.2 Smart Metadata Polling & Album Art Lookup Chain](#72-smart-metadata-polling--album-art-lookup-chain)
   * [7.3 Schedule Matching & Sydney Timezone Logic](#73-schedule-matching--sydney-timezone-logic)
   * [7.4 Caching Strategy & Website Server Protection](#74-caching-strategy--website-server-protection)
   * [7.5 Private Offline Podcast Vault (XOR Obfuscation)](#75-private-offline-podcast-vault-xor-obfuscation)
   * [7.6 My Queue, Resume Progress & Auto-Advance](#76-my-queue-resume-progress--auto-advance)
   * [7.7 Wake-Up Radio Alarm, Show Reminders & New Episode Alerts](#77-wake-up-radio-alarm-show-reminders--new-episode-alerts)
   * [7.8 Chromecast & Remote Queue Auto-Advance](#78-chromecast--remote-queue-auto-advance)
   * [7.9 Quick Settings Tile, Home Screen Widget & Android Auto](#79-quick-settings-tile-home-screen-widget--android-auto)
   * [7.10 Local Listening Stats ("My Alive")](#710-local-listening-stats-my-alive)
   * [7.11 Security, Privacy & Network Hardening](#711-security-privacy--network-hardening)
8. [Maintenance & Operations Playbook (Step-by-Step)](#8-maintenance--operations-playbook-step-by-step)
   * [8.1 Development Environment Setup](#81-development-environment-setup)
   * [8.2 Common Routine Updates](#82-common-routine-updates)
   * [8.3 Building, Testing & Verifying Changes](#83-building-testing--verifying-changes)
   * [8.4 Signing & Publishing a Release Bundle to Google Play](#84-signing--publishing-a-release-bundle-to-google-play)
   * [8.5 Configuring Android App Links (Deep Links)](#85-configuring-android-app-links-deep-links)
   * [8.6 Troubleshooting With Built-In Station Diagnostics](#86-troubleshooting-with-built-in-station-diagnostics)
9. [Quick Reference: External Endpoints & Storage Keys](#9-quick-reference-external-endpoints--storage-keys)
   * [9.1 External Endpoints (`RadioEndpoints`)](#91-external-endpoints-radioendpoints)
   * [9.2 On-Device Storage Locations](#92-on-device-storage-locations)

---

## 1. Project Overview

The **Alive 90.5FM Android App** is the official mobile companion for Alive 90.5FM (Cumberland Community Radio), serving the Hills District and Parramatta communities in Sydney, Australia. It brings together 24/7 live radio streaming, the weekly Sydney broadcast schedule, rich show and presenter profiles, Omny Studio On-Demand catch-up podcasts (including private offline downloads), Chromecast casting, Android Auto browsing, a Home Screen Widget, and a Quick Settings Tile—all inside a clean, iOS-inspired adaptive interface.

A core engineering goal of Version 1.0 is **zero custom backend maintenance** and **minimal load on the station's website (`alive905.com.au`)**. Live audio streams directly from StreamTheWorld, catch-up episodes stream directly from Omny Studio, and WordPress/MetaRadio metadata is cached aggressively on each listener's phone (48 hours for schedules, catalogs, and sponsors by default; 7 days for show, presenter, and sponsor images).

| Component | Version 1.0 Specification |
| :--- | :--- |
| **Application Name** | Alive 90.5FM |
| **Package / Application ID** | `au.com.alive905.radio` |
| **Release Version** | `1.0` |
| **Language & UI Toolkit** | Kotlin `2.5.0` + Jetpack Compose (Material 3 with custom Light/Dark `IosColors`) |
| **Media Playback Engine** | AndroidX Media3 `1.11.1` (`ExoPlayer` + `MediaLibraryService` + `MediaController`) |
| **Home Screen Widget** | AndroidX Jetpack Glance `1.1.1` (`AppWidget` with reactive `StateFlow` updates) |
| **Networking & Images** | OkHttp `5.5.1` (bounded, HTTPS-only) + Coil `2.7.0` (disk & memory image cache) |
| **Background Scheduling** | AndroidX WorkManager `2.12.0` (6-hour Wi-Fi episode checks) + `AlarmManager` |
| **Android Compatibility** | Minimum API 26 (Android 8.0 Oreo) • Target API 37 (Android 17) |

---

## 2. Complete Feature List

### 2.1 Live Radio & Song Discovery

* **One-Tap Live AAC Streaming:** Streams Alive 90.5FM from StreamTheWorld with automatic Wi-Fi ↔ 4G/5G handoff reconnection and live-edge snapping after phone calls or navigation prompts.
* **Real-Time Now Playing & Recently Played:** Shows the current show, presenter, live song title, artist, album, high-resolution artwork, **Up Next** show card, and the last 10 played tracks.
* **Track Actions:** Save songs to **Saved Songs**, copy `Artist — Title` to clipboard (with a 1.6-second `"Copied"` confirmation), share what's playing, or open the track directly in Spotify, YouTube Music, Apple Music, or web search.
* **Sleep Timer:** Automatically stops playback after `15m`, `30m`, `45m`, `60m`, `90m`, or **End of Current Show** (calculated in Sydney time) with a gentle volume fade-out, working on both phone audio and Chromecast.

### 2.2 Program Guide & Show Directory

* **7-Day Sydney Program Guide:** Displays every weekly show anchored to `Australia/Sydney` time, automatically highlights `ON AIR NOW`, and shows the listener's local timezone equivalent if they are outside NSW.
* **Searchable Programs Directory:** Filter shows by keyword (show title or presenter name), genre category, **Favourites**, or **In Progress** catch-up episodes.
* **Show & Presenter Detail Pages:** Displays full show descriptions, broadcast schedule pills, presenter bios, and swipeable/zoomable presenter photo galleries.
* **Favourites & On-Air Reminders:** Star favourite shows and schedule local alarm notifications before a show goes live on air.

### 2.3 On-Demand Podcasts & Private Offline Downloads

* **Omny Studio Catch-Up Integration:** Automatically matches Alive 90.5FM shows to their Omny Studio podcast feeds and loads recent episodes.
* **Podcast Controls:** Per-show remembered playback speed (`0.75×`, `1×`, `1.25×`, `1.5×`, `2×`), `-15s` / `+30s` skip buttons, scrub bar, remaining-time toggle, **Voice Boost** (speech clarity), and **Trim Silence**.
* **Resume & Continue Listening:** Saves playback timestamps automatically (including on Bluetooth/headset pause) and surfaces a **Continue Listening** card on the Programs tab.
* **My Queue:** Line up episodes across multiple shows, drag-and-drop to reorder, **Play Next**, **Download All Offline**, and seamless auto-advance.
* **Private Offline Download Vault:** Save individual episodes or tap **Download Unplayed**. Stored privately inside app storage with XOR obfuscation, Wi-Fi-only guard, low-storage warning, and optional auto-delete after playback.

### 2.4 Alarms, Alerts & Personal Stats

* **Wake-Up Radio Alarm:** Recurring alarm that wakes listeners to Alive 90.5FM with a gentle 12-second volume fade-in, customizable snooze (`5m` / `9m` / `15m`), alarm tone preview, and automatic local ringtone fallback if offline.
* **New Episode Alerts:** Checks favourited shows every 6 hours on unmetered Wi-Fi (when battery is not low) and notifies when a new Omny episode drops.
* **My Alive (Local Listening Stats):** 100% private, on-device summary showing total listening hours, Live vs. On-Demand split, completed episodes, saved songs, and top ranked shows—zero analytics or tracking.

### 2.5 Ecosystem & Adaptive Design

* **Home Screen Widget (Jetpack Glance):** Resizable `4×1` / `4×2` dark-surface home screen widget displaying live status, current show/track, and a one-tap Play/Stop button.
* **Quick Settings Tile:** Start or stop Alive 90.5FM directly from the Android notification shade without opening the app.
* **Chromecast & Remote Queue Auto-Advance:** Cast live radio or On-Demand episodes to Cast speakers/TVs with volume/seek controls and automatic progression to the next queued episode.
* **Android Auto & Adaptive Layouts:** Browse Live Radio, Favourite Shows, and Latest On-Demand in the car; phone portrait/landscape, foldable, tablet two-pane, split-screen, and Light / Dark / System themes.

---

## 3. App Showcase (With Screenshot Placeholders)

> **How to add your screenshots later:** Save your Android screenshots inside a `docs/screenshots/` folder in your repository and replace the placeholder image paths below.

### 3.1 Listen Tab — Idle Launch & Active Live Player

Before tapping Play, the Listen tab presents a clean Alive 90.5FM logo card. Once audio streams, it animates smoothly into the full Live Player with artwork, `ON AIR` pill, song actions, Sleep Timer, Up Next, and Recently Played.

| Listen Idle | Listen Live |
| :---: | :---: |
| ![01 — Listen Idle](docs/screenshots/01_listen_idle.png) | ![02 — Listen Live](docs/screenshots/02_listen_live.png) |
| *Clean Alive 90.5FM logo card & Play button before streaming starts.* | *Active Live Player with album art, ON AIR pill, Save/Copy/Music pills & Recently Played.* |

### 3.2 Program Guide & Programs Directory

The Program Guide displays all 7 days in Sydney time with an automatic `ON AIR NOW` highlight. The Programs tab provides search, genre filtering, In Progress filtering, Continue Listening, My Queue, and Downloaded Podcasts banners.

| Program Guide | Programs Directory |
| :---: | :---: |
| ![03 — Program Guide](docs/screenshots/03_program_guide.png) | ![04 — Programs Directory](docs/screenshots/04_programs_directory.png) |
| *7-day Sydney schedule with day selector pills and ON AIR NOW card.* | *Searchable show grid with Continue Listening, My Queue, and Downloads banners.* |

### 3.3 Show Detail, Presenter Gallery & On-Demand Episodes

Tapping any show opens its full profile: hero artwork, Sydney/local broadcast slots, Favourite & Reminder toggles, presenter bio cards with swipeable photo galleries, and Omny Studio On-Demand catch-up episodes.

| Show Detail | Presenter Profile |
| :---: | :---: |
| ![05 — Show Detail](docs/screenshots/05_show_detail.png) | ![06 — Presenter Profile](docs/screenshots/06_presenter_profile.png) |
| *Show hero card, broadcast times, presenter chips, and Omny On-Demand episodes.* | *Presenter bio, swipeable photo gallery, and hosted shows list.* |

### 3.4 Settings, Private Download Manager & My Alive Stats

Settings groups Appearance, Playback & Audio (Voice Boost, Trim Silence, My Queue, Saved Songs, My Alive), Alarms & Alerts, and Data/Downloads/Storage into clean iOS-style cards.

| Settings & Downloads | My Alive Listening Stats |
| :---: | :---: |
| ![07 — Settings & Downloads](docs/screenshots/07_settings_downloads.png) | ![08 — My Alive Stats](docs/screenshots/08_my_alive_stats.png) |
| *Settings screen or Private Download Manager with vault breakdown.* | *Private on-device listening summary showing hours, split, and Top Shows.* |

### 3.5 Home Screen Widget, Quick Settings Tile & Station Info

Listeners can control Alive 90.5FM directly from their home screen widget or Quick Settings shade, and contact the studio or browse sponsors from the Station Info tab.

| Home Widget & Quick Settings Tile | Station Info & Sponsors |
| :---: | :---: |
| ![09 — Home Widget & Tile](docs/screenshots/09_home_widget_tile.png) | ![10 — Station Info & Sponsors](docs/screenshots/10_station_info_sponsors.png) |
| *Jetpack Glance 4×1/4×2 home screen widget and Quick Settings tile.* | *Studio SMS/Phone/Email links, social links, and dynamic Sponsors grid.* |

---

## 4. System Architecture & Plain-English Mental Model

You do not need to be a programmer to understand how this app is organized. Imagine the app as a real community radio station building with **four clear floors**, where each floor has one specific job:

| Architectural Floor | Plain-English Responsibility |
| :--- | :--- |
| **Floor 1: The Front Desk**<br>*(UI Layer — `ui/screens/` & `MainActivity.kt`)* | Everything the listener sees and taps (buttons, cards, lists, dialogs). It never downloads files or decodes audio directly—it only displays the current state snapshot (`RadioUiState`) and reports button taps to Floor 2. |
| **Floor 2: Operations Manager**<br>*(ViewModel — `ui/`)* | The brain of the app (`RadioViewModel`, `PlaybackSessionController`, `CatalogSyncManager`). It decides what plays, runs the sleep timer and listening stats, coordinates cache refreshes, and updates `RadioUiState`. |
| **Floor 3: Broadcast Studio**<br>*(Background Service — `player/`, `cast/`, `tile/`, `widget/`)* | Runs in the background even when the screen is off. `RadioPlaybackService` decodes audio via ExoPlayer, shows the lock-screen player, talks to Android Auto, and syncs live status to the Quick Settings Tile and Home Widget. |
| **Floor 4: Library & Security**<br>*(Data & Safety — `data/`, `reminders/`, `security/`)* | Talks to `alive905.com.au` and `omny.fm`, saves caches on disk, obfuscates offline downloads, schedules alarms/reminders, and enforces strict HTTPS & SSRF security rules. |

### System Architecture Diagram (Unidirectional Data Flow)

```text
┌─────────────────────────────────────────────────────────────────────────┐
│                    FLOOR 1: UI LAYER (Jetpack Compose)                  │
│  MainActivity.kt  →  Listen | Guide | Programs | ShowDetail | Info      │
│                      Settings & Downloads | FeatureDialogs              │
└───────────────────────────────┬─────────────────────────────────────────┘
                                │ Observes StateFlow<RadioUiState>
                                │ Sends user actions (Play, Download, etc.)
                                ▼
┌─────────────────────────────────────────────────────────────────────────┐
│                FLOOR 2: STATE & COORDINATION (ViewModel)                │
│  RadioViewModel.kt                                                      │
│   ├── PlaybackSessionController.kt (Live/On-Demand, Sleep, Stats, Cast) │
│   ├── CatalogSyncManager.kt        (Guide, Catalog, Presenters, Omny)   │
│   └── RadioPreferencesStore.kt     (SharedPreferences persistence)      │
└──────────────┬───────────────────────────────────┬──────────────────────┘
               │ MediaController IPC               │ Suspend calls (IO)
               ▼                                   ▼
┌─────────────────────────────────┐  ┌────────────────────────────────────┐
│  FLOOR 3: AUDIO & ECOSYSTEM     │  │  FLOOR 4: DATA, CACHE & SECURITY   │
│  RadioPlaybackService (Media3)  │  │  MetaRadioRepository (OkHttp)      │
│  LiveStreamMetadataBus (Flows)  │  │  OmnyApiClient / ShowPageScraper   │
│  CastController (Chromecast)    │  │  SponsorScraper / HtmlParsingUtils │
│  Alive905TileService (QS Tile)  │  │  StationCacheStorage (Disk Cache)  │
│  Alive905GlanceWidget (Widget)  │  │  PrivateEpisodeDownloadManager     │
└─────────────────────────────────┘  │  SecurityPolicy / PermissionGuard  │
                                     │  WakeUpAlarm / ShowReminder / Work │
                                     └────────────────────────────────────┘
```

---

## 5. Project Folder & File Map

All Kotlin source code resides under `app/src/main/java/au/com/alive905/radio/`.

| File / Folder | Purpose & Responsibility |
| :--- | :--- |
| `Alive905Application.kt` | Configures Coil's global `ImageLoader` with HTTPS-only OkHttp interceptor at app startup. |
| `MainActivity.kt` | Root Compose host, edge-to-edge system bars, orientation/window-bounds tracker, deep links, launcher shortcuts, permission dialogs, and tab/sub-screen navigation. |
| `ui/RadioUiState.kt` | Single immutable state object holding every value displayed by the UI. |
| `ui/RadioViewModel.kt` | Public ViewModel facade connecting `PlaybackSessionController`, `CatalogSyncManager`, `PrivateEpisodeDownloadManager`, and `RadioPreferencesStore`. |
| `ui/PlaybackSessionController.kt` | Controls Live vs. On-Demand playback, 14s/30s Smart Polling, ICY triggers, Sleep Timer, Cast handoff/auto-advance, and My Alive listening stats. |
| `ui/CatalogSyncManager.kt` | Manages cache-first startup, 48-hour guide/catalog refresh, sponsor/social refresh, polite background scraping, Omny clips, and Android Auto catalog sync. |
| `ui/RadioPreferencesStore.kt` | Persists settings, favourites, saved songs, My Queue, resume positions, Wake-Up Alarm config, and `ListeningStats` in `SharedPreferences`. |
| `ui/screens/*.kt` (8 files) | Jetpack Compose UI: `ListenScreen`, `GuideScreen`, `ProgramsScreen`, `ShowDetailScreen`, `StationInfoScreen`, `SettingsAndDownloadsScreens`, `FeatureDialogs`, `CommonComponents`. |
| `ui/theme/Theme.kt` | Official Alive 90.5FM brand colors and Light/Dark `IosColors` definitions. |
| `player/RadioPlaybackService.kt` | Background `MediaLibraryService` wrapping ExoPlayer: lock screen, Android Auto, auto-reconnect, ICY/ID3 metadata, Voice Boost, Trim Silence, Wake-Up fade-in. |
| `player/LiveStreamMetadataBus.kt` | In-process `StateFlow` bridge connecting Service, ViewModel, Quick Settings Tile, and Glance Widget. |
| `cast/CastController.kt` | Google Cast SDK integration: MediaRouter discovery (battery-safe), Live/On-Demand casting, and remote episode-finished callback. |
| `tile/Alive905TileService.kt` | Android Quick Settings Tile for one-tap Live Radio control. |
| `widget/Alive905GlanceWidget.kt` | Jetpack Glance Home Screen Widget (`4×1` / `4×2`) and `ToggleLiveFromWidgetAction` callback. |
| `data/RadioModels.kt` | All data models, `RadioEndpoints` URLs, `ShowTypeResolver`, `OmnyClipTitleFormatter`, and `ScheduleMatcher` (Sydney timezone math). |
| `data/MetaRadioRepository.kt` | Shared `OkHttpClient` pools, `stationnow`/`stationguide` parsers, and 3-tier album art fallback (iTunes → Deezer → Audiometa). |
| `data/OmnyApiClient.kt` | Matches Alive 90.5FM shows to Omny Studio programs and fetches On-Demand clip lists. |
| `data/ShowPageScraper.kt` & `SponsorScraper.kt` | Polite WordPress REST + HTML scrapers for presenter bios, photos, social links, and sponsor logos. |
| `data/StationCacheStorage.kt` | Disk cache (JSON & image TTLs, 120 MB / 600 image ceiling, off-main-thread `warmIndexIfNeeded`). |
| `data/PrivateEpisodeDownloadManager.kt` | Private XOR-obfuscated offline podcast vault and sandboxed temp playback file preparation. |
| `reminders/*.kt` (5 files) | `WakeUpAlarmManager`, `ShowReminderManager`, `ShowReminderReceiver`, `BootReminderReceiver`, `NewEpisodeCheckWorker`. |
| `security/SecurityPolicy.kt` & `PermissionGuard.kt` | HTTPS-only enforcement, SSRF private-IP/IPv6 blocking, bounded HTTP reads, URI allow-listing, and Android 13+ notification permission checks. |

---

## 6. How Everything Connects (Data & Control Flow)

### 6.1 Walkthrough 1: What Happens When a Listener Taps "Play"

1. **Permission & Data Guard (`MainActivity.kt`):** Checks `PermissionGuard.hasNotificationPermission()` (required on Android 13+ for media notifications) and optionally warns if the user enabled *"Warn on Mobile Data"* while on cellular.
2. **Mutual Exclusion (`PlaybackSessionController.kt`):** If an On-Demand podcast is currently playing, its exact timestamp is saved to `SharedPreferences` and Continue Listening, On-Demand mode is cleared, and `activeAudioMode` switches to `LIVE_RADIO`.
3. **Service Playback (`RadioPlaybackService.kt`):** `MediaController` sends `RadioEndpoints.STREAM_URL` to the background service. `ForwardingPlayer` validates the URI via `SecurityPolicy.isAllowedMediaUri()`, resets playback speed to `1.0×`, disables Voice Boost / Trim Silence, and starts ExoPlayer.
4. **Real Audio Confirmation:** Once ExoPlayer advances real audio frames (`confirmRealAudioStreaming()`), `LiveStreamMetadataBus.isAudioActivelyStreaming` flips to `true`. This immediately updates the Listen UI, lights up the Quick Settings Tile, and refreshes the Home Screen Widget.
5. **Metadata & Stats Loops:** Smart Background Polling (`14s` FG / `30s` BG) and the 15-second **My Alive** listening stats tracker run automatically while audio plays, and stop cleanly the moment playback stops.

### 6.2 Walkthrough 2: Cache-First Cold App Startup

1. **Instant Preference Hydration:** `RadioViewModel` loads theme, favourites, saved songs, My Queue, Wake-Up Alarm, and `ListeningStats` synchronously from `RadioPreferencesStore` so the very first frame renders accurately.
2. **Off-Main-Thread Cache Indexing:** `CatalogSyncManager.initializeFromCacheAndSync()` runs on `Dispatchers.IO` and calls `StationCacheStorage.warmIndexIfNeeded()`, avoiding any main-thread disk lag.
3. **Freshness Check:** If cached Program Guide and Catalog JSON are under 48 hours old, they display immediately and no heavy network scrape is triggered. Sponsors & Socials are checked against `SPONSORS_TTL_MS`. Expired caches refresh politely in the background.
4. **Offline First-Install Safety Net:** If the phone has no internet on first install, `res/raw/fallback_programs_catalog.json` loads automatically so the Guide and Programs tabs are never empty.

---

## 7. Deep Dive: How Every Core System & Logic Works

### 7.1 Live Radio & On-Demand Audio Engine

`RadioPlaybackService` extends AndroidX Media3's `MediaLibraryService`. Every external or internal playback command passes through a custom `ForwardingPlayer` wrapper that enforces URI allow-listing, resets speed/volume for live streams, and saves resumption snapshots. If a phone call interrupts live radio long enough for the stream socket to time out, the service automatically reconnects when audio focus returns:

```kotlin
// RadioPlaybackService.kt — Auto-Reconnect After Long Phone Call Focus Loss
override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
    publishPlayerDiagnosticState()
    if (playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS) {
        reconnectJob?.cancel()
        LiveStreamMetadataBus.setReconnecting(false)
    } else if (playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE &&
        isLiveStreamDesired.get() && exoPlayer.playWhenReady
    ) {
        // Focus restored: reconnect if socket timed out during a long call, else snap to live edge
        LiveStreamMetadataBus.setReconnecting(false)
        if (exoPlayer.playbackState == Player.STATE_IDLE || exoPlayer.playerError != null) {
            reconnectAttempts.set(0)
            scheduleLiveReconnect(300L)
        } else if (exoPlayer.playbackState == Player.STATE_READY ||
                   exoPlayer.playbackState == Player.STATE_BUFFERING) {
            try { exoPlayer.seekToDefaultPosition() } catch (_: Throwable) {}
        }
    }
}
```

### 7.2 Smart Metadata Polling & Album Art Lookup Chain

To keep server load on `alive905.com.au` very low during peak broadcasts, foreground polling of `/wp-json/metaradio/v1/stationnow` runs every **14 seconds** (**30 seconds** in background), while in-band ICY/ID3 metadata frames inside the AAC stream trigger instant refreshes the moment a new song begins. When MetaRadio omits album art, `MetaRadioRepository` falls back through **iTunes → Deezer → Audiometa** and caches results in a bounded 400-entry map:

```kotlin
// PlaybackSessionController.kt — Server-Friendly Polling Constants & Loop
private const val FOREGROUND_POLL_MS = 14_000L
private const val BACKGROUND_PLAYING_POLL_MS = 30_000L
private const val POLL_JITTER_MAX_MS = 2_000L
private const val MAX_ERROR_BACKOFF_MS = 60_000L

// Inside ensureStationNowPollingStarted():
val ok = withTimeoutOrNull(POLL_REQUEST_TIMEOUT_MS.milliseconds) {
    fetchStationNowOnce()
} ?: false
consecutiveErrors = if (ok) 0 else (consecutiveErrors + 1).coerceAtMost(3)
val baseMs = if (isForeground.get()) FOREGROUND_POLL_MS else BACKGROUND_PLAYING_POLL_MS
val backedOffMs = if (consecutiveErrors == 0) baseMs
    else (baseMs * (1L shl consecutiveErrors)).coerceAtMost(MAX_ERROR_BACKOFF_MS)
delay((backedOffMs + Random.nextLong(0L, POLL_JITTER_MAX_MS)).milliseconds)
```

### 7.3 Schedule Matching & Sydney Timezone Logic

Alive 90.5FM broadcasts from Sydney (`Australia/Sydney`). `ScheduleMatcher` handles AEST/AEDT daylight saving automatically, matches live shows safely (requiring at least 5 characters for partial title matching to prevent short show names from falsely matching unrelated shows), supports midnight-wrapping shows (e.g. `22:00 – 01:00`), and displays local timezone equivalents for listeners outside NSW:

```kotlin
// RadioModels.kt — Safe On-Air Show Matching (ScheduleMatcher)
// 1. Exact programId match, 2. Exact normalized title, 3. Guarded partial title (>= 5 chars)
val exactName = shows.indexOfFirst { normalizeTitle(it.name) == liveNameNorm }
if (exactName >= 0) return exactName

val partialName = shows.indexOfFirst { show ->
    val showNorm = normalizeTitle(show.name)
    showNorm.isNotEmpty() &&
        minOf(showNorm.length, liveNameNorm.length) >= 5 &&
        (showNorm.contains(liveNameNorm) || liveNameNorm.contains(showNorm))
}
if (partialName >= 0) return partialName
```

### 7.4 Caching Strategy & Website Server Protection

`StationCacheStorage` stores all JSON metadata and cached images inside `cacheDir/alive905_cache/`. Startup cleanup and image indexing run asynchronously inside `warmIndexIfNeeded()` on `Dispatchers.IO` so app launch stays instant. Orphaned images are pruned whenever JSON caches update, and disk usage is hard-capped at **120 MB / 600 images**:

```kotlin
// StationCacheStorage.kt — Cache TTLs & Off-Main-Thread Index Warming
const val DEFAULT_TTL_MS: Long       = 24L * 60L * 60L * 1000L       // 24 hours
const val IMAGE_REFRESH_TTL_MS: Long = 7L * 24L * 60L * 60L * 1000L  // 7 days
const val PROGRAM_GUIDE_TTL_MS: Long = 2L * 24L * 60L * 60L * 1000L  // 48 hours
const val SPONSORS_TTL_MS: Long      = 2L * 24L * 60L * 60L * 1000L  // 48 hours

suspend fun warmIndexIfNeeded() = withContext(Dispatchers.IO) {
    if (!hasWarmedIndex.compareAndSet(false, true)) return@withContext
    synchronized(cacheWriteLock) {
        purgeStaleJsonFilesLocked(GUIDE_FILE_PREFIX, GUIDE_FILE_NAME)
        purgeStaleJsonFilesLocked(CATALOG_FILE_PREFIX, CATALOG_FILE_NAME)
        purgeStaleJsonFilesLocked(EXTRAS_FILE_PREFIX, EXTRAS_FILE_NAME)
    }
    refreshImageIndex()
}
```

### 7.5 Private Offline Podcast Vault (XOR Obfuscation)

Offline episodes are saved privately in `filesDir/private_omny_vault/` using SHA-256 filenames and XOR byte obfuscation derived from a thread-safe per-install `SecureRandom` seed. During playback, `preparePlaybackFile()` unscrambles the clip into a unique temporary file under `cacheDir/omny_play_tmp/` with locking and coroutine cancellation checks so rapid episode switching never collides:

```kotlin
// PrivateEpisodeDownloadManager.kt — Thread-Safe Vault Seed & Key Derivation
private fun getOrCreateVaultSeed(): ByteArray {
    cachedVaultSeed?.let { return it }
    return synchronized(keyLock) {
        cachedVaultSeed?.let { return@synchronized it }
        val existingHex = keyPrefs.getString(KEY_VAULT_SEED, null)
        val resolved = if (!existingHex.isNullOrBlank() && existingHex.length >= 32) {
            hexToBytes(existingHex)
        } else {
            val randomBytes = ByteArray(32)
            SecureRandom().nextBytes(randomBytes)
            keyPrefs.edit { putString(KEY_VAULT_SEED, bytesToHex(randomBytes)) }
            randomBytes
        }
        cachedVaultSeed = resolved
        resolved
    }
}

private fun streamKeyFor(localFileName: String): ByteArray {
    val digest = MessageDigest.getInstance("SHA-256")
    digest.update(getOrCreateVaultSeed())
    digest.update(localFileName.toByteArray(Charsets.UTF_8))
    return digest.digest()
}
```

### 7.6 My Queue, Resume Progress & Auto-Advance

Every 3 seconds during On-Demand playback (and immediately on pause, Bluetooth disconnect, or Live Radio switch), `PlaybackSessionController` saves the clip's progress. Positions under 3 seconds or within the final 15 seconds / 97% are treated as complete so finished episodes clear cleanly. When an episode finishes, the app advances to the next item in **My Queue** (skipping un-downloaded clips if offline):

```kotlin
// PlaybackSessionController.kt — Offline-Aware Auto-Advance on Episode End
val offlineNow = snap.isOffline
val nextQueued = snap.onDemandQueue.firstOrNull { item ->
    item.clip.id != finishedClip?.id &&
        (!offlineNow || episodeDownloadManager.isDownloaded(item.clip.id))
}
if (nextQueued != null) {
    val remainingQueue = snap.onDemandQueue.filterNot { it.clip.id == nextQueued.clip.id }
    prefsStore.saveOnDemandQueue(remainingQueue)
    _uiState.update { it.copy(onDemandQueue = remainingQueue) }
    playOrToggleOnDemandClip(nextQueued.clip, nextQueued.showId, nextQueued.showName)
}
```

### 7.7 Wake-Up Radio Alarm, Show Reminders & New Episode Alerts

`WakeUpAlarmManager` schedules alarms with `AlarmManager.setAlarmClock()` whenever `SCHEDULE_EXACT_ALARM` is permitted—providing exact Doze wake-up and the Android 12+ background foreground-service exemption—with an automatic fallback to `setAndAllowWhileIdle()`. `BootReminderReceiver` automatically reschedules all alarms and reminders after reboot, app updates, timezone changes, or exact-alarm permission changes:

```kotlin
// WakeUpAlarmManager.kt — Exact Alarm Clock With Safe Fallback
private fun scheduleWithBestAvailablePrecision(
    context: Context,
    alarmManager: AlarmManager,
    triggerAtMs: Long,
    operationPi: PendingIntent
): Boolean {
    val canUseAlarmClock = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        alarmManager.canScheduleExactAlarms()
    if (canUseAlarmClock) {
        try {
            val showIntent = Intent(context, MainActivity::class.java).apply {
                action = MainActivity.ACTION_SHORTCUT_LISTEN_LIVE
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val showPi = PendingIntent.getActivity(
                context, REQUEST_CODE + 10, showIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAtMs, showPi), operationPi)
            return true
        } catch (_: Throwable) { /* Fall through to inexact fallback */ }
    }
    return runCatching {
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, operationPi)
        true
    }.getOrDefault(false)
}
```

### 7.8 Chromecast & Remote Queue Auto-Advance

`CastController` manages Google Cast sessions and automatically pauses `MediaRouter` Wi-Fi discovery whenever the app is backgrounded to preserve battery. When casting On-Demand episodes, it monitors `MediaStatus` for `PLAYER_STATE_IDLE` + `IDLE_REASON_FINISHED` (guarded by `hasLoadedMediaInCurrentSession` and `hasDispatchedEndForCurrentMedia`) and fires `onRemoteMediaEnded()` so `PlaybackSessionController` automatically loads the next queued episode onto the speaker:

```kotlin
// CastController.kt — Guarded Remote Episode Completion Detection
if (hasLoadedMediaInCurrentSession.get() &&
    !_state.value.isCastingLive &&
    playerState == MediaStatus.PLAYER_STATE_IDLE &&
    idleReason == MediaStatus.IDLE_REASON_FINISHED &&
    hasDispatchedEndForCurrentMedia.compareAndSet(false, true)
) {
    onRemoteMediaEnded()
}
```

### 7.9 Quick Settings Tile, Home Screen Widget & Android Auto

Both `Alive905TileService` and `Alive905GlanceWidget` share `LiveStreamMetadataBus` and send `ACTION_TOGGLE_LIVE_FROM_TILE` to `RadioPlaybackService`. Inside `Alive905GlanceWidget`, `provideContent()` collects the `StateFlow`s reactively and uses public `androidx.glance.color.ColorProvider(day, night)` so Android Lint passes cleanly. ProGuard rules keep the widget package intact for R8 release builds:

```kotlin
// Alive905GlanceWidget.kt — Reactive Jetpack Glance Content
override suspend fun provideGlance(context: Context, id: GlanceId) {
    provideContent {
        val isPlaying by LiveStreamMetadataBus.isAudioActivelyStreaming.collectAsState()
        val displayMeta by LiveStreamMetadataBus.displayMetadata.collectAsState()
        val rawShow by LiveStreamMetadataBus.currentShowName.collectAsState()
        val currentShow = rawShow?.takeIf { it.isNotBlank() }

        val title = if (isPlaying) {
            displayMeta?.title?.toString()?.takeIf { it.isNotBlank() }
                ?: currentShow ?: "Alive 90.5FM Live"
        } else {
            currentShow ?: "Alive 90.5FM"
        }
        val subtitle = when {
            isPlaying -> displayMeta?.artist?.toString()?.takeIf { it.isNotBlank() }
                ?: currentShow ?: "Streaming Live • AAC"
            currentShow != null -> "Tap Play to Listen Live"
            else -> "Your Sound, Your Community"
        }
        Alive905WidgetContent(title = title, subtitle = subtitle, isPlaying = isPlaying)
    }
}
```

### 7.10 Local Listening Stats ("My Alive")

**My Alive** tracks listening time every 15 seconds while local or Chromecast audio is actively playing, storing totals and the top 50 shows privately in `SharedPreferences`. No data ever leaves the phone, and listeners can reset their stats with one tap:

```kotlin
// PlaybackSessionController.kt — Private 15-Second Listening Stats Ticker
val isLivePlaying = (activeAudioMode.get() == ActiveAudioMode.LIVE_RADIO && snap.isPlaying) ||
    (snap.castState.isConnected && snap.castState.isCastingLive && snap.castState.isRemotePlaying)
val isOnDemandPlaying = (activeAudioMode.get() == ActiveAudioMode.ON_DEMAND && snap.isOnDemandPlaying) ||
    (snap.castState.isConnected && !snap.castState.isCastingLive && snap.castState.isRemotePlaying)
if (!isLivePlaying && !isOnDemandPlaying) continue

val addLive = if (isLivePlaying) 15L else 0L
val addOnDemand = if (!isLivePlaying) 15L else 0L
val nextStats = prevStats.copy(
    totalListeningSeconds = prevStats.totalListeningSeconds + 15L,
    liveListeningSeconds = prevStats.liveListeningSeconds + addLive,
    onDemandListeningSeconds = prevStats.onDemandListeningSeconds + addOnDemand,
    showListeningSeconds = updatedShows
)
prefsStore.saveListeningStats(nextStats)
_uiState.update { it.copy(listeningStats = nextStats) }
```

### 7.11 Security, Privacy & Network Hardening

`SecurityPolicy` enforces HTTPS-only requests, rejects private/local/loopback IPv4 and IPv6 hosts (preventing SSRF), bounds every HTTP body read (preventing OOM/DoS), validates canonical file paths (preventing path traversal), and allow-lists media URIs before ExoPlayer loads them:

```kotlin
// SecurityPolicy.kt — Public Routable Host & SSRF Guard
// Reject localhost, .local/.internal, IPv6 loopback/ULA/link-local, and RFC1918/CGNAT IPv4
if (host == "localhost" || host.endsWith(".localhost") ||
    host.endsWith(".local") || host.endsWith(".internal")
) return false

if (host.contains(':')) {
    if (host == "::1" || host == "::" || host.startsWith("fe80:") ||
        host.startsWith("fc") || host.startsWith("fd")
    ) return false
    if (host.startsWith("::ffff:") && isPrivateOrInvalidIpv4(host.removePrefix("::ffff:"))) {
        return false
    }
}
return !(IPV4_REGEX.matches(host) && isPrivateOrInvalidIpv4(host))
```

---

## 8. Maintenance & Operations Playbook (Step-by-Step)

> **For Non-Technical Volunteers & Future Maintainers:** You do not need to understand the entire codebase to perform routine station updates. Follow the exact file paths and snippets in Section 8.2 below, then run the single verification command in Section 8.3.

### 8.1 Development Environment Setup

1. **Install Android Studio:** Install the latest stable Android Studio (supporting AGP `9.5.3`, Gradle `9.9.4`, and JDK 21).
2. **Open the Project:** Choose **File → Open** and select the `Alive905Radio_iOS_UI-v80` folder. Wait for Gradle Sync to finish.
3. **Configure `local.properties` (Optional):** Copy `local.properties.example` to `local.properties` and add `sdk.dir` plus optional `AUDIOMETA_API_KEY=...` for third-tier album art lookups.

### 8.2 Common Routine Updates

#### A. Changing Stream URLs, API Feeds & External Links

Open `app/src/main/java/au/com/alive905/radio/data/RadioModels.kt` (lines 18–40) and update any URL inside `object RadioEndpoints`. Changing these values automatically updates the live stream, program guide, Omny feeds, and Station Info buttons across the entire app:

```kotlin
object RadioEndpoints {
    const val STREAM_URL =
        "https://playerservices.streamtheworld.com/api/livestream-redirect/2CCRAAC.aac?dist=2ccrwebsite"
    const val STATION_NOW_URL =
        "https://www.alive905.com.au/wp-json/metaradio/v1/stationnow?station=alive-905"
    const val STATION_GUIDE_URL =
        "https://www.alive905.com.au/wp-json/metaradio/v1/stationguide?station=alive-905"
    const val SHOWS_DIRECTORY_URL   = "https://www.alive905.com.au/alive-905fm-shows/"
    const val SPONSORS_PAGE_URL     = "https://www.alive905.com.au/sponsor/"
    const val SOCIAL_MEDIA_URL      = "https://www.alive905.com.au/about/socialmedia/"
    const val VOLUNTEER_URL         = "https://www.alive905.com.au/get-involved/volunteer-with-alive905/"
    const val DONATE_URL            = "https://www.alive905.com.au/donate/donate-fallback/"
    const val PROCEDURE_POLICY_URL  = "https://www.alive905.com.au/about/policies-procedures/"
    const val PRIVACY_STATEMENT_URL = "https://www.alive905.com.au/about/privacy/"
    const val TERMS_OF_SERVICE_URL  = "https://www.alive905.com.au/about/terms-and-conditions/"
    const val OMNY_ORG_ID           = "915d7711-3423-491a-a27b-aced00878912"
}
```

#### B. Updating Station Info Page Text, Contact Details, Office Hours & Links

All text, phone numbers, SMS numbers, email addresses, studio address, office hours, legal links, and the Acknowledgement of Country shown on the Info tab live in a single file: `app/src/main/java/au/com/alive905/radio/ui/screens/StationInfoScreen.kt`.

1. **Station Name, Tagline & Bio (`StationProfileCard`, lines 562–615):** Edit the text inside `StationProfileCard()` to update `"Alive 90.5FM"`, `"Your Sound, Your Community"`, or the station description paragraph.
2. **Phone, SMS, Office Hours, Email, Address & Website (`StudioContactSection`, lines 618–685):** Edit `StudioContactSection()`. Remember to update **both** the displayed `subtitle` (what the user reads) **and** the `onClick` URI (`sms:`, `tel:`, `mailto:`, `geo:`, or `https://`) so tapping the row dials or opens the new destination.
3. **Volunteer, Donate, Policies, Privacy & Terms Rows (lines 687–724):** To change a row's title or subtitle, edit its `IosSettingsRow` in `StudioContactSection()`. *(Note: `subtitle` is optional in `CommonComponents.kt`—you can omit `subtitle = ...` on any row if you only want a title.)* To change where the button navigates, update `VOLUNTEER_URL`, `DONATE_URL`, `PROCEDURE_POLICY_URL`, `PRIVACY_STATEMENT_URL`, or `TERMS_OF_SERVICE_URL` in `RadioModels.kt` (Step A above).
4. **Acknowledgement of Country (`AcknowledgementCard`, lines 726–742):** Edit the text string inside `AcknowledgementCard()`.
5. **Social Media & Sponsors (Automatic — No App Rebuild Needed!):** The Social Media buttons and Our Sponsors grid are automatically synced from `alive905.com.au/about/socialmedia/` and `alive905.com.au/sponsor/`. Simply update those pages in WordPress and listeners' apps will refresh automatically.

```kotlin
// StationInfoScreen.kt (lines 588–612) — Editing Station Name, Tagline & Bio
Text(
    text = "Alive 90.5FM",
    fontSize = 20.sp,
    lineHeight = 26.sp,
    fontWeight = FontWeight.Bold,
    color = ios.labelPrimary
)
Spacer(Modifier.height(2.dp))
Text(
    text = "Your Sound, Your Community",
    fontSize = 14.sp,
    lineHeight = 19.sp,
    fontWeight = FontWeight.Medium,
    color = AliveMagenta
)
Spacer(Modifier.height(8.dp))
Text(
    text = "Operated by Cumberland Community Radio Inc. (2CCR), Alive 90.5FM " +
        "broadcasts community music, local news, multicultural programs, " +
        "youth voices, and local sport across The Hills, Parramatta, and " +
        "Cumberland regions.",
    fontSize = 14.sp,
    lineHeight = 20.sp,
    color = ios.labelSecondary
)
```

```kotlin
// StationInfoScreen.kt (lines 630–724) — Editing Studio Contact, Office Hours & Legal Links
IosSettingsRow(
    icon = Icons.Rounded.Sms,
    badgeColor = AliveMagenta,
    title = "Text the Studio (SMS)",
    subtitle = if (!currentShowName.isNullOrBlank()) "0405 905 905 • Message $currentShowName"
               else "0405 905 905",
    onClick = { openUrl(context, "sms:0405905905", smsBody = shoutOutBody) }
)
IosSettingsRow(
    icon = Icons.Rounded.Call,
    badgeColor = AliveLime,
    title = "Call the Studio",
    subtitle = "0405 905 905",
    onClick = { openUrl(context, "tel:0405905905") }
)
IosSettingsRow(
    icon = Icons.Rounded.Phone,
    badgeColor = AlivePurple,
    title = "Station Office",
    subtitle = "(02) 9686 3888 • Mon–Fri 9am–5pm, Sat–Sun 9am–12pm",
    onClick = { openUrl(context, "tel:0296863888") }
)
IosSettingsRow(
    icon = Icons.Rounded.Email,
    badgeColor = AliveCyan,
    title = "Email",
    subtitle = "mail@alive905.com.au",
    onClick = { openUrl(context, "mailto:mail@alive905.com.au") }
)
IosSettingsRow(
    icon = Icons.Rounded.LocationOn,
    badgeColor = AliveOrange,
    title = "Studio Address",
    subtitle = "Building 9/92 Seven Hills Rd, Balcombe Heights Estate, Baulkham Hills NSW 2153",
    onClick = { openUrl(context, "geo:0,0?q=Building+9+92+Seven+Hills+Road+Baulkham+Hills+NSW+2153") }
)
IosSettingsRow(
    icon = Icons.Rounded.Language,
    badgeColor = AliveMagenta,
    title = "Official Website",
    subtitle = "www.alive905.com.au",
    onClick = { openUrl(context, "https://www.alive905.com.au") }
)
IosSettingsRow(
    icon = Icons.Rounded.VolunteerActivism,
    badgeColor = AliveLime,
    title = "Volunteer with Alive 90.5FM",
    subtitle = "Join our presenters, tech & community team",
    onClick = { openUrl(context, RadioEndpoints.VOLUNTEER_URL) }
)
IosSettingsRow(
    icon = Icons.Rounded.Favorite,
    badgeColor = AlivePurple,
    title = "Support / Donate",
    subtitle = "Help keep community radio on air",
    onClick = { openUrl(context, RadioEndpoints.DONATE_URL) }
)
IosSettingsRow(
    icon = Icons.Rounded.PrivacyTip,
    badgeColor = AliveCyan,
    title = "Policies and Procedures",
    subtitle = "See how we operate",
    onClick = { openUrl(context, RadioEndpoints.PROCEDURE_POLICY_URL) }
)
IosSettingsRow(
    icon = Icons.Rounded.Lock,
    badgeColor = AliveOrange,
    title = "Privacy Statement",
    subtitle = "Have a look at our Privacy Statement",
    onClick = { openUrl(context, RadioEndpoints.PRIVACY_STATEMENT_URL) }
)
IosSettingsRow(
    icon = Icons.Rounded.Lock,
    badgeColor = AliveMagenta,
    title = "Terms and Conditions",
    subtitle = "Familiarise yourself with our Terms and Conditions",
    onClick = { openUrl(context, RadioEndpoints.TERMS_OF_SERVICE_URL) }
)
```

```kotlin
// StationInfoScreen.kt (lines 726–742) — Editing Acknowledgement of Country
@Composable
private fun AcknowledgementCard(modifier: Modifier = Modifier) {
    val ios = LocalIosColors.current
    Column(modifier = modifier.fillMaxWidth()) {
        IosSectionHeader("Acknowledgement of Country")
        IosGroupedCard {
            Text(
                text = "We acknowledge the Traditional Owners of country throughout " +
                    "Australia and recognise their continuing connection to land, " +
                    "waters and culture.",
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = ios.labelSecondary,
                modifier = Modifier.padding(18.dp)
            )
        }
    }
}
```

#### C. Changing 48-Hour Sponsor Scraping to 24 Hours

Sponsor list and Social Media scraping freshness is controlled by a single constant (`SPONSORS_TTL_MS`) in `app/src/main/java/au/com/alive905/radio/data/StationCacheStorage.kt` (line 60), which `CatalogSyncManager.kt` (line 116) reads automatically. To switch from 48 hours to 24 hours, simply remove the `2L *` multiplier:

```kotlin
// StationCacheStorage.kt (line 60)
// BEFORE (48 hours / 2 days):
const val SPONSORS_TTL_MS: Long = 2L * 24L * 60L * 60L * 1000L

// AFTER (24 hours / 1 day):
const val SPONSORS_TTL_MS: Long = 24L * 60L * 60L * 1000L // 24 hours (or = DEFAULT_TTL_MS)
```

> **Note on Sponsor Logo Image Caching (`IMAGE_REFRESH_TTL_MS`):** Changing `SPONSORS_TTL_MS` to 24 hours means newly added sponsors, removed sponsors, or sponsors uploaded with a new logo filename appear within 24 hours. Unchanged image URLs are re-verified weekly by `IMAGE_REFRESH_TTL_MS` (line 58, 7 days). If you ever replace a sponsor's logo image in WordPress, upload it with a new filename so apps pick it up immediately on the next 24-hour sync.

#### D. Adding a New Show's Genre Badge

Open `RadioModels.kt`, scroll to `object ShowTypeResolver`, and add one line inside `knownShowTypes` (always use lowercase letters without punctuation on the left):

```kotlin
private val knownShowTypes: Map<String, String> = mapOf(
    "monday breakfast show" to "Breakfast",
    "sunday sports roundup" to "Sports",
    "your new show name" to "Music • Rock" // <-- Add new shows here
)
```

#### E. Updating Station Brand Colors or Logo

* **Logo:** Replace `app/src/main/res/drawable-nodpi/alive_logo.png` with a new PNG using the exact same filename.
* **Colors:** Edit `app/src/main/java/au/com/alive905/radio/ui/theme/Theme.kt`:

```kotlin
val AlivePurple  = Color(0xFF4E2A84)
val AliveCyan    = Color(0xFF1CB5E0)
val AliveMagenta = Color(0xFFE81C7B)
val AliveOrange  = Color(0xFFF0722E)
val AliveLime    = Color(0xFF96C93D)
```

#### F. Bumping the App Version Before a Play Store Upload

Open `app/build.gradle.kts` and increment `versionCode` by 1 (Google Play requires a higher integer every upload) and update `versionName`:

```kotlin
defaultConfig {
    applicationId = "au.com.alive905.radio"
    minSdk = 26
    targetSdk = 37
    versionCode = 2       // Must increase for every Play Store release
    versionName = "1.1"   // User-visible version string
}
```

### 8.3 Building, Testing & Verifying Changes

Before releasing any edit, run the full build, unit test suite (7 test classes), and Android Lint check from the terminal:

```bash
./gradlew clean testDebugUnitTest lintDebug assembleDebug
```

### 8.4 Signing & Publishing a Release Bundle to Google Play

1. **Create `keystore.properties`:** Copy `keystore.properties.example` to `keystore.properties` in the project root (git-ignored so credentials never leak) and fill in `storeFile`, `storePassword`, `keyAlias`, and `keyPassword`.
2. **Build Signed `.aab`:** Run `./gradlew bundleRelease`. Your upload-ready file is generated at `app/build/outputs/bundle/release/app-release.aab`.
3. **Play Console Foreground Service Declaration:** When submitting in Google Play Console, go to **App Content → Foreground Service Permissions** and select **Media playback** (matching `FOREGROUND_SERVICE_MEDIA_PLAYBACK` in `AndroidManifest.xml`).

### 8.5 Configuring Android App Links (Deep Links)

So that tapping `https://www.alive905.com.au/alive-905fm-shows/<show-slug>` opens directly inside the app:

1. Copy your **SHA-256 certificate fingerprint** from Google Play Console (**Setup → App signing**).
2. Paste it into `docs/assetlinks.json` (replacing `REPLACE_WITH_PLAY_APP_SIGNING_SHA256_FINGERPRINT`).
3. Upload that file to `https://www.alive905.com.au/.well-known/assetlinks.json`.
4. Change `android:autoVerify="false"` to `android:autoVerify="true"` in `app/src/main/AndroidManifest.xml` and ship the next build.

### 8.6 Troubleshooting With Built-In Station Diagnostics

> **Hidden IT Diagnostics Screen (5-Tap Unlock):**\
> Open the app → tap the **Settings** gear icon → scroll to the bottom → tap **`Version 1.0`** **5 times** quickly.\
> The **Station Diagnostics** dialog tests `/stationnow` HTTP latency, Cloudflare WAF blocks, MetaRadio feed parsing, StreamTheWorld live audio reachability, ExoPlayer state/errors, buffer profile, and cache counts. Tap **Copy Diagnostics** or **Share** to send the full report to station IT.

---

## 9. Quick Reference: External Endpoints & Storage Keys

### 9.1 External Endpoints (`RadioEndpoints`)

| Endpoint | URL / Constant |
| :--- | :--- |
| **Live AAC Audio Stream** | `https://playerservices.streamtheworld.com/api/livestream-redirect/2CCRAAC.aac?dist=2ccrwebsite` |
| **Now Playing JSON** | `https://www.alive905.com.au/wp-json/metaradio/v1/stationnow?station=alive-905` |
| **Weekly Program Guide JSON** | `https://www.alive905.com.au/wp-json/metaradio/v1/stationguide?station=alive-905` |
| **WordPress REST API** | `https://www.alive905.com.au/wp-json/wp/v2` |
| **Omny Studio API Root** | `https://api.omny.fm/orgs/915d7711-3423-491a-a27b-aced00878912` |
| **Shows Directory** | `https://www.alive905.com.au/alive-905fm-shows/` |
| **Sponsors Page** | `https://www.alive905.com.au/sponsor/` |
| **Social Media Page** | `https://www.alive905.com.au/about/socialmedia/` |
| **Volunteer Page** | `https://www.alive905.com.au/get-involved/volunteer-with-alive905/` |
| **Donate / Support Page** | `https://www.alive905.com.au/donate/donate-fallback/` |
| **Policies & Procedures** | `https://www.alive905.com.au/about/policies-procedures/` |
| **Privacy Statement** | `https://www.alive905.com.au/about/privacy/` (`RadioEndpoints.PRIVACY_STATEMENT_URL`) |
| **Terms and Conditions** | `RadioEndpoints.TERMS_OF_SERVICE_URL` |

### 9.2 On-Device Storage Locations

| Storage Area | Path / Identifier | Purpose & Retention |
| :--- | :--- | :--- |
| **Metadata & Image Cache** | `cacheDir/alive905_cache/` | Guide/Catalog/Sponsors JSON + 7d cached images (max 120 MB / 600 images). |
| **Private Offline Vault** | `filesDir/private_omny_vault/` | XOR-obfuscated offline podcast `.bin` files + `vault_index.json` (excluded from cloud backup). |
| **Temp Playback Sandbox** | `cacheDir/omny_play_tmp/` | Temporary unscrambled audio file during offline playback (auto-cleaned on stop/destroy). |
| **User Preferences** | `SharedPreferences` (`alive905_radio_prefs`) | Theme, favourites, saved songs, My Queue, resume offsets, Wake-Up Alarm, and My Alive `ListeningStats`. |