# Media widgets (Audiobooks, Music, Podcasts + Now Playing)

![Now Playing widget at 4×1: music, audiobook and podcast covers with play/pause, plus what's playing](docs/now-playing-4x1.png)

One app, home-screen widgets that look and behave the same at every size:
- **Audiobooks**: whatever **Libby** or **Audible** is playing. It follows whichever app is playing.
- **Music**: whatever **YouTube Music** is playing (merged in from jonomf/ytmusic-widget).
- **Podcasts**: whatever **Pocket Casts** is playing. Same model as audiobooks: the show plays the
  role of the book, the episode the chapter.
- **Now Playing**: your latest **music, audiobook and podcast**, each as its art with a big
  play/pause on it (tap to pause or resume right there; a closed app is asked to resume without
  opening). It adapts to any size:
  1×1 the latest item only · 2×1 latest item + its info · 3×1 the three buttons · **4×1** (default)
  the three buttons + what's playing (tap: open its app) · 2×2 buttons + info in a grid · 2×3+ adds a
  recent list · 1-wide tall: a
  column · bigger sizes add a tight grid of small covers, no words: recent albums and mixes, podcast
  shows (one per show) and books, newest first; tap one to play it. YouTube Music albums and mixes
  are left out by default (setting: **Recent grids**), because YouTube Music ignores background play
  requests from other apps, so their tiles could only open it.

They differ in content and in the controls of the bigger sizes / full panel:

| | Audiobooks | Music | Podcasts |
|---|---|---|---|
| Lines | title · chapter · time left · author | song · artist · time left · album | show/episode · time left |
| 3×1 grid / 4×1 covers | other recent books | recent albums and mixes | other recent shows |
| Recent list | books, with chapter and app | songs | shows, with latest episode |
| Controls | chapter back/next, skip back/forward, speed, bookmark | previous/next, YouTube Music's own buttons (like, dislike…) | skip back/forward, speed, Pocket Casts' own buttons |
| Extra in full panel | bookmarks (tap to jump back), Libby/Audible switcher | | |

**Tapping a recent book or podcast plays it** without opening its app (resumes or plays it in Libby,
Audible or Pocket Casts). YouTube Music is the exception: it ignores these requests from other apps,
so its album/song tiles (Music widget) open YouTube Music on that song instead. This uses the same requests Android Auto
and Assistant send; the app only opens if it turns the request down.

Both: up next, progress bar with times, live "time left", update symbol, and on every smaller size
**tap the art or text to open the full panel**: the biggest layout, floating over your home screen.

Sizes: **1×1** art · **2×1** art + text · **3×1** thirds: art | text | 2×2 recent grid ·
**4×1** + quick action, next, recent covers · **2×2** big art + text · **3×2/4×2** everything but
lists · **2×3+** + recent list · **4×3+** everything.

## Story Atlas
With the **Story Atlas app** (https://github.com/jonomf/story-atlas/releases/latest) installed, Story Atlas follows
the audiobook by itself: it asks this app which books are being read and how far in (`ReadingProvider.kt`).
That stays on the phone, and only apps signed with this app's key get an answer.

For audiobooks, the full panel has an **Open in Story Atlas** button, and the app icon's long-press menu
has **Story Atlas**. Both open the app, or without it the web page (jonomf/story-atlas, a spoiler-safe map of the book's people
and places) at the book and chapter you're on, a little behind your position so nothing is spoiled.
The app only opens a link; it sends nothing anywhere and still has no internet permission. See `StoryAtlas.kt`.

## Updating
Install **Widget Updater** (https://github.com/jonomf/widget-updater/releases/latest). It checks
GitHub for all widget apps, and when a newer build of this one is out the widget shows a small
**↑ symbol** (beside the title; top corner at 1×1). Tap it to install the update.

This app itself stays offline: an in-app updater (build 6) combined notification access with
internet + app-install permissions, which Play Protect blocks outright as a fraud/dropper pattern.
Without the Updater: long-press → settings entry → **Get the latest build in the browser**.

## Setup
1. Open **Audiobook** → **Allow notification access** → turn it on.
   - If the switch is greyed out ("Restricted setting"): in the app, tap **Open app info** →
     ⋮ (top right) → **Allow restricted settings**, then try again.
2. Tap **Add widget to home screen**, or long-press the home screen → Widgets → Audiobook.

Notification access is the Android permission that lets an app see and control
other apps' media sessions. This app only looks at Libby and Audible.

## How it works
- `MediaListener` is a notification-listener service. It watches Libby's and Audible's
  media sessions and redraws the widget when playback or metadata changes.
- `Profile` (Sources.kt): BOOKS and MUSIC, and which apps each follows.
- `Player` / `PlayActivity`: play a recent item in its app without opening it (live session, or via
  the app's media browser service); opens the app only as a fallback.
- `WidgetRenderer` draws both widgets with one code path: one layout per size (see `Kind`), and a
  per-profile model (`booksModel` / `musicModel`) supplies content and which controls apply.
- Layouts are generated by `tools/gen_layouts.py` (edit there, then run it), so every size and both
  widgets stay consistent.
- `MediaWidget` is the shared provider; `AudiobookWidget` and `MusicWidget` just pick a profile.
- `PanelActivity` is the expand panel; it draws the XL layout with the same code.
- `ArtProvider` serves the saved covers to the launcher by URI.
- `BookStore` keeps recent items per app: `Store` (books: Libby, Audible) and `PodcastStore`
  (Pocket Casts); `MusicStore` keeps recent songs and the albums/mixes they came from. Each has its
  own prefs and cover files ("cover_", "pcover_", "mcover_").
- `RecentFetcher` asks apps that aren't running for their last-played book (media browser "recent" root), best effort.
- To follow another app, add it to `Sources.kt` and to `<queries>` in the manifest.


Every push to `main` builds a new APK release tagged `build-N` (GitHub Actions); N is the versionCode.

## In Flick

Media hands Flick its zone: what's playing (with the cover), the latest music, podcast and audiobook as three tiles that play
and pause like the Now Playing widget's buttons, and a ring of controls and recent music, books and podcasts
(`FlickLink.kt`; the contract is `docs/ZONES.md` in flick-widget). Picks come back to `FlickPickActivity`.
