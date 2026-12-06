# Next release: requests kept

## Player switch buttons go straight to the player (requested 2026-11-20 18:06)
- "Songs" / "Radio" / "Video" in a player's header always change directly to that player — never another page.
- It plays what that player last played (kept across app restarts too), else the most recent song / video, else
  (radio) the first favourite station. If there's truly nothing (never played any), a short note says so and the
  current player stays.

## Radio player's "Find stations" (reported 2026-11-20 18:08)
- The ✕ only emptied the name (results stayed, so it seemed to do nothing). Now ✕ closes the search: name and
  results cleared, the find box shrinks back to its small size, the keyboard goes away.
- The ▲ ▼ arrows are removed from this box; the result counter stays (requested 2026-11-20 18:09).
- The results list is tighter: no extra gap between stations (only the thin grey line), slimmer rows with the
  name and its details close together (requested 2026-11-20 18:09).
- In front of each station in the results: its country's flag, or a globe picture when the country isn't known
  (requested 2026-11-20 18:11).
- Unknown country: instead of the plain 🌐, a globe turned to where the station's server is (requested 2026-11-20 18:13):
  Europe · Africa · North America · South America · Asia · Australia globes (Africa, Australia added 18:16;
  Americas split 18:17).
  - Where: the station directory's own coordinates when it has them; otherwise the server's address (its IP) looked up
    once with a free geolocation service (ipwho.is), kept so each server is asked only once.
  - 🌍 (Europe) by default: while it's being looked up and when nothing can be found — no plain 🌐 (requested 2026-11-20 18:14).
- Globes drawn from real coastlines (shaded, light from the upper left), not emoji: Europe-centred (Africa pushed to
  the bottom edge), Africa, North America, South America, Asia, Australia; shipped as small pictures in the app (shown 2026-11-20 18:15).

## Song / radio player header: no more colliding buttons (reported 2026-11-20 18:20)
- Upright: two rows. Row 1 — back, home, settings, find song, Shazam, background-work sign, screen-on sign, exit,
  spread evenly across the bar. Row 2 — the other two player buttons (Songs / Radio / Video) on the left and the
  output pill on the right, with room for its full name.
- Sideways: one row, everything spread evenly from edge to edge (same as the video bar).
- Player buttons slightly bigger (13 sp, more padding) with even spacing between them.

## Settings pages: back to the parent page, red ✕ back to the player (requested 2026-11-20 18:23)
- On every settings sub-page (each settings group, Sound settings, Find media folders, Export & import, Alarm clock
  settings, Clock aspect): swipe right anywhere on the page, or pull down further when already at the top, to go back
  to the parent page (the settings page it was opened from, else the main Settings page).
- Main Settings page and all sub-pages: a white ✕ on a red square in the top-right corner (where the gear was)
  goes straight back to the player that was open (songs / radio or video); when no player was open, to the app's
  main page.
- The home symbol stays as it is: it goes to the app's main page.

## Weather symbol missing on the clock (reported 2026-11-20 20:49)
- Since 1.48 (Now / At noon) the weather was fetched and kept, but the clock looked it up under the old name, so the
  icon never appeared (city and time zone still showed). The clock now finds it again; changing Now / At noon
  refreshes it at once.

## Small videos fill the screen; every format grows to the edges (requested 2026-11-20 20:55 / 20:56)
- A video smaller than the screen (low resolution) is no longer shown at its own small size in the middle: it's
  enlarged as much as possible, until it reaches the edges of the video area (full width upright, full height or
  width sideways).
- Whatever format is chosen with the format button, the picture grows until an edge of the screen is reached:
  Fit and 1:1 keep the video's own shape, 16:9 and 4:3 use that shape, Fill covers the whole area (stretched),
  Crop covers the whole area and cuts off what sticks out.
- Changing the format no longer restarts the video for a moment; it changes at once.

## Video player: buttons never overlap (requested 2026-11-20 21:05)
- The buttons over the video are stacked top bar → centre buttons (−10, play/pause, +10) → bottom row, each in its
  own space, so they can never cover each other, in any orientation or video size.
- Upright with the video on top (wide films, or tall videos on two thirds): only the symbols row stays over the
  picture. Output, Audio & subs, Hue & sat, speed, Songs and Radio move under the video, next to Pause (one wrapping
  row, no duplicates).

## Song / radio player: sine button to the tone sliders, slimmer Sleep (requested 2026-11-20 21:09)
- Right of the player buttons, mirroring the clock / visualisation buttons on the left (same round size, look and
  spacing): on top a new button with a sine wave, under it Sleep as a round button with the word "Sleep" inside,
  shrunk to fit with a clear margin inside the circle (never touching its edge), so the order, sizes and spacing never break (ringed in the accent colour while a sleep timer is set)
  — symmetry requested 2026-11-20 21:11, word kept and auto-sized 21:12.
- The sine button scrolls the page to the tone sliders: they end up in the middle of the free space (under the
  title block upright); when they're near the end of the page, it scrolls as far as the page goes.
- Shown only while the tone sliders are on (Settings) and their row is in the player.

## No cover → the visualisation in its place (requested 2026-11-20 21:16)
- In the song and radio players, when no picture is found (none in the file or folder, none online, no station
  logo), the visualisation plays in the picture's place, filling exactly the square a cover takes (square corners, no rounding), with the visualisation
  settings currently chosen (effect, colours, brightness, …), moving with the music.
- Only after the search for a picture has finished (no flash of it while still looking); between songs the place
  stays empty as before.
- It is the cover for every rule (requested 2026-11-20 21:19): it scrolls with the page, is taken away after
  scrolling out and comes back after the set seconds with the "Hide the album picture while scrolling" switch,
  stays when that switch is off, follows the player rows order, and shrinks to fit sideways — exactly like a cover.
- Long press on it: opens the Visualisation settings page (patterns, colours, frequencies); the red ✕ there goes
  straight back to the player (requested 2026-11-20 21:20).

## Setting: visualisation instead of album pictures (requested 2026-11-20 21:22)
- Settings → Visualisation, at the top: "Visualisation instead of album pictures" — Off / Songs / Radio / Both.
  Songs: the song player always shows the visualisation in the album picture's place; Radio: the radio player in
  the station logo's place; Both: the two. Off (default): pictures as usual (the visualisation still fills in when
  no picture is found).
- Same place, size and rules as the picture (scrolling, hiding, row order, sideways); long press opens the
  Visualisation settings; the clock, when on, still takes that place.
- Text helper (hold the setting; also pops up on a change when Helpers are on).
- Clock button has priority (confirmed 2026-11-20 21:24): clock on → the clock takes the place (instead of the
  visualisation or the picture); clock off with its button → what was there before comes back at once: the
  visualisation (setting on, or no picture found) or the album picture / station logo, shown from the top.

## Switches sized with the text (reported 2026-11-20 21:25)
- Every on/off switch (settings pages, wizard, alarm pages, the wide alarm switches) now grows and shrinks with the
  text next to it: settings "Text size" × the phone's font size (limited to 70 %–180 %), taking matching room on
  its row, so a switch is never tiny beside big text or oversized beside small text.
- All switches one third smaller than before (2/3 of the old size), then scaled with the text as above
  (requested 2026-11-20 21:26).

## Choices stay where they were left (requested 2026-11-20 21:28)
- Settings pages: the choice buttons of a page (Look: player rows Songs / Radio / Both, hiding Clock / Picture /
  Both, switch colour On / Off / Both, accent colour Files / Radio / Both; Export & import: the chosen categories)
  show the last choice when the page is opened again — also after restarting the app.
- Alarms: the last alarm set is the template for the next new one — everything (name, time, repetition and day
  disks, sound source, stations, volumes, fade-in, snoozes, ringing time, output) except the calendar choices: the
  start date and the specific dates start empty (a "specific dates" alarm gives a one-time template). The very
  first alarm uses the defaults (confirmed 2026-11-20 21:29).

## Video picture quality: decoding artifacts (checked 2026-11-20 21:31)
- Full deblocking: the engine skipped the de-blocking filter, which showed square blocks and smeared edges on
  every video decoded in software (codecs or files the phone's hardware decoder refuses, and after a hardware
  decoder error). Now always on.
- Full 32-bit colour for pictures shown through the app's own display path (software decoding, Hue & sat): no
  16-bit colour banding on skies, gradients and dark scenes.
- Small videos are enlarged to the screen edges and the format sizing no longer reloads the video (see above).
- New on Settings → Video, section "Picture" (requested 2026-11-20 21:33, text helpers):
  - Video decoding: Automatic (default) / Hardware / Software. Automatic is set by each video's encoding
    (requested 21:33): the phone's hardware decoder when it can decode that codec at that size (checked against the
    phone's decoders), otherwise software; if the hardware fails on a video it switches to software at once.
  - Deinterlacing: Automatic (default) / On / Off. Automatic by encoding: on for TV-style videos (MPEG-2, DV,
    .ts / .m2ts / .mts / .vob / .mpg at TV sizes), off for the rest so they keep the fastest hardware path.
  - What Automatic learns about a file is kept, so it opens the right way at once next time; a file is re-opened
    at most once per run (no loops).
  - Changing either reopens the playing video at the same spot.
- Image quality first (requested 2026-11-20 21:34): the decoder never skips frames or decoding steps to save time;
  the fast direct hardware path is kept whenever nothing needs the frames (no colour filter, no deinterlacing);
  deinterlacing uses yadif 2× (every field shown: full, smooth motion instead of half).
- Settings → Video shows what the playing video uses right now (requested 2026-11-20 21:36): under each choice a
  line "Now: Hardware / Software" and "Now: On / Off", with "(chosen automatically)" on Automatic and the video's
  encoding and size (e.g. H264 1920×1080); "Now: no video playing" otherwise. Updates while the page is open.

## Video details on a long press (requested 2026-11-20 21:38)
- Long press on a playing video: a pop-up over the video with all its details, in fixed sections and order, label
  on the left and value on the right (tap a line to copy it, "Copy all" for everything; refreshed every 2 s):
  - File: name, title, type (container), size, duration, folder, place on the phone.
  - Source: source name, kind (phone / SMB with its version / SFTP / web), address (no password), VPN, user.
  - Video: codec (name and code), resolution with its name (SD / HD 720p / Full HD / QHD / 4K / 8K), pixel aspect,
    picture format (16:9, 2.39:1 …; "shape" renamed "format" 21:42), original orientation (portrait / landscape as recorded and how it is stored:
    as recorded, turned 90° / 180° / 270°, mirrored — added 21:41), frame rate, bitrate, profile / level, decoder and deinterlacing
    (automatic or not), colour filter.
  - Audio (each track, the playing one marked): codec, language, name, channels (5.1 …), sample rate, bitrate.
  - Subtitles: each track (language, name, format, the shown one marked), added files, delay.
  - Tags: title, artist, album, date, genre, description, encoded by, copyright, language.
  - Playback: position, speed, sound output, audio delay, data rate now, data read, frames decoded / shown / lost,
    damaged data blocks.
- The long press no longer gives 2× speed (the speed button does that); "Hold for 2× speed" is removed from
  Settings → Playback & gestures.

## Everything per video file, forgotten when the file is gone (requested 2026-11-20 21:44 / 21:47)
- Settings → Video → Picture while a video is playing: Decoding and Deinterlacing choices are for that video file
  only ("For this video (kept with the file)"), with "Default for other videos: …" shown under them. With no video
  playing they set the default for all videos.
- Kept per video file: decoder and deinterlacing chosen by hand, what Automatic learnt (software needed,
  interlaced or not), the picture format (Fit / Fill / Crop / 16:9 / 4:3 / 1:1), the audio and subtitle track
  chosen (found again by name, else by number) — besides what was already per file: Hue & sat, resume position,
  audio / subtitle delays.
- Hardware or Software chosen by hand on more than 5 videos becomes the default for new videos (a short note says
  so); the videos with their own choice keep it.
- Video details show where each choice comes from: automatic / chosen for this video / default.
- When a video file disappears from the library, everything kept for it is deleted: phone videos are checked a few
  seconds after the app starts; network videos when their folder is listed in Libraries and the file isn't there.
- Its subtitles are deleted automatically only on the phone and only those the app downloaded (OpenSubtitles):
  the app's copy and its undo copy (21:48 / 21:51). Subtitle files on the NAS are never deleted (21:50); copies of
  subtitles found next to a video are left alone.

## Helper for the OpenSubtitles credentials (requested 2026-11-20 21:52)
- Settings → Video → Subtitles: a "How?" button next to the OpenSubtitles text (and a long press on the text) opens
  a helper: create the free account, make the API key (profile → API consumers → New consumer), what username and
  password are for, the site's daily download limit, how the key and password are kept, and auto-download.

## Video player: current format shown, format button names the next one (requested 2026-11-20 21:53)
- The format button shows what a press will set: "→ Fill", then "→ Crop", "→ 16:9", "→ 4:3", "→ 1:1", "→ Fit"
  (the button row otherwise unchanged).
- The format shown now is written on the picture (just the value, e.g. "Fit" — 21:56; white with a soft shadow, at the right under the
  top bar); it comes and goes with the other controls (hidden when left alone or after a tap on an empty part of
  the video) — 21:55.

# Next release (after 1.52.0)

## Alarm page: no Save button, saved when leaving (requested 2026-11-20 22:11)
- The Save button on the alarm page (new or existing alarm) is gone. Leaving the page — back, home, the red ✕,
  any other page — saves the alarm when something was set by hand. Left untouched, nothing is saved: a new alarm
  isn't created, an existing one isn't saved again. "Delete alarm" still deletes it (not saved back).

## Sine button didn't scroll to the tone sliders (reported 2026-11-20 22:14)
- Its scroll was cut short by the cover / clock hiding (which also scrolled the page back up later). Now the
  page glides straight to the sliders (centred in the free space, or as far as the page goes) with the hiding
  kept out of it; when they're already where they'd go, a short note says "Tone sliders are in view".

## Sine button said "in view" while the tone sliders weren't on screen (reported 2026-11-20 22:20)
- It used remembered screen positions, which could be old. Now it measures the sliders' place inside the page at the
  moment of the tap and scrolls there; if the sliders aren't on the page at all it says so (pointing to Look →
  player rows) instead of "in view".

## Visualisation follows the music's rhythm (reported 2026-11-20 22:27)
- It followed only how loud the music was, heavily smoothed (slow rise, slower fall, a reference that took ~7 s to
  adapt), so the movement hardly changed with the beat.
- Now each band detects beats: a jump of its level above its own short average (≈ 0.4 s). Every beat fires a
  pulse — the low band (kick / bass, up to ~5 per second) and the high band (hats, snares) — that drives the
  movement and gives it a step forward; the pulse rises at once and fades in a fraction of a second. Loudness
  still adds a little. The automatic level adapts within a few seconds. Still no flashing.
- Movement speed mostly from the music (22:28, dance music felt slow): a calm drift between beats, about 3× faster
  moves on the beats than before.

## Beat-synced visualisations (requested 2026-11-20 22:38; chosen: projectM, spectrum analyser, beat engine)
- Beat engine: onsets of the bass are found against their own recent statistics; the tempo (70–180 BPM) comes from
  the spacing of recent onsets; beats keep coming on time between clear onsets (phase-locked), so every pattern
  pulses on the beat and keeps time through quieter bars.
- Spectrum analyser: one pattern, "Spectrum (centred)" — bars growing up and down from the middle line with peak
  marks (22:44: only the centred one). 32 bands from ~40 Hz to 16 kHz, measured in the app's sound engine only while
  it's shown. Uses the colour combinations like every pattern (pattern colours or the chosen ones).
- Bar thickness (Settings → Visualisation, shown for the spectrum): 3–40 dp, default 10; the bars always fill the
  width, so thicker bars = fewer bars. Helper with a live preview on a still hold.
- projectM (MilkDrop presets): planned as the next step — libprojectM (LGPL 2.1, OpenGL ES 3) built into the app and
  fed with the app's own sound, with a preset pack; its own pattern group on the Visualisation page.
- "Four of each" (22:46): four analyser pictures in the style of hi-fi analysers like audioMotion (the app's own
  drawing, from the same 32 bands; AGPL code not used): "Analyser: LED bars" (LED segments, colour climbing with
  height, peak LEDs, reflection), "Analyser: light bars" (full-height bars whose glow follows the band),
  "Analyser: wave area" (smooth filled curve, edge thickens on the beat), "Analyser: radial" (bars round a circle
  that swells on the beat and turns). Bar thickness applies to all bar pictures; colour combinations to all.
- projectM: four MilkDrop presets bundled, in the projectM step.
- LED bars, light bars and radial centred on the middle and set on the vertical axis (22:51): LED segments grow up
  and down from the middle line (peak LEDs both ways, no reflection); light bars glow from the middle line, their
  light and reach following the band; radial is fixed (no turning) with bass at the top and treble at the bottom,
  the left half mirroring the right.
- Radial: the centre is the bass colour (same as the bass bars at the top), solid and glowing brighter with the bass
  and the beat (22:53).
- LED bars and light bars turned 90° (22:54): the origin is a vertical line in the middle; each band is a row growing
  left and right from it, bass at the top and treble at the bottom; bar thickness sets the row height (thicker →
  fewer rows).
- Sensitivity (22:55): new slider for all spectrum / analyser pictures, ×0.5 … ×3 (default ×1.3); higher makes the
  bars / rows / rays / wave reach the edges of the frame. Helper with a live preview on a still hold.
- Good resolution for the visualisations (22:56): the mathematical patterns (ink, reaction, phase, Chladni,
  Mandelbrot, epicycles) are computed on a finer grid — starting at 1.6× the old one and adjusting itself to the
  phone (finer while frames are cheap, up to 3×; coarser only if drawing gets slow) — and enlarged with high-quality
  smoothing instead of the plain one. Spectrum / analyser pictures are drawn at the screen's full resolution.
- Visualisations work only when they can be seen (22:57): nothing is computed while the screen is off or the app
  isn't in the foreground (also another app / window on top), nor while the player's picture place is hidden or
  scrolled out of view; the spectrum measuring in the sound engine is switched off at the same times. It all
  resumes at once when the visualisation is visible again.
- No restart when shown again (22:58): coming back on screen the visualisation carries on where it was (same
  picture, tempo, levels; nothing rebuilt); only the sound measured meanwhile is dropped so there's no jump to an old
  level. The slow first frames after waking up don't count toward the grid adjustment, and once the grid had to go
  coarser it stays settled — so patterns aren't restarted by resizing.
- When the player shows a cover or the clock (22:59), the visualisation isn't running at all: it's removed — its
  frame loop and the spectrum measuring stop and its picture memory is freed at once; it's started fresh only when
  the visualisation is shown again in that place.
- Full-screen visualisation (23:00): the same rules (it's the same drawing) — stops when the screen is locked / off
  or the app leaves the foreground, carries on without restarting when shown again, and is removed with its memory
  freed when the full-screen page is closed.
- Full-screen brightness (23:01): Settings → Visualisation → "Full-screen brightness": Phone's own (default) or a
  level 1–100 % used while the visualisation is full screen. The brightness swipe on the full screen (left / right
  upright, up / down sideways) changes it and is kept as the setting. Leaving full screen gives the phone its own
  brightness back. Text helper.
- Only the chosen visualisations are offered (23:06): Spectrum (centred) and the four analysers (LED bars, light
  bars, wave area, radial); projectM's four follow when its library is built. A previously chosen old pattern
  (clouds, plasma, …) becomes the centred spectrum.

# After 1.56.0

## projectM (requested 2026-11-20 23:06)
- libprojectM v4.1.8 compiled for Android arm64 (OpenGL ES 3, shared, LGPL 2.1) by the "Build libprojectM" workflow
  and committed into app/src/main/cpp/projectm (library + headers + licence). Done 23:11.
- Integrated (23:26 "start"):
  - Four bundled presets from projectM's "Cream of the Crop" pack (credits in assets/projectm/CREDITS.txt), as
    choices on the Visualisation page: "MilkDrop: Tunnel", "MilkDrop: Kaleidoscope", "MilkDrop: Rings",
    "MilkDrop: Starburst" (chosen for needing no extra texture files).
  - Fed with the music heard now: the sound engine keeps the song's samples (before the volume) with their play
    time; projectM gets exactly the part being heard (Bluetooth delay included). The tap runs only while a
    MilkDrop picture is drawing.
  - Drawn on its own OpenGL ES 3 surface in the cover place and full screen; draws only while visible with the
    screen on and the app in the foreground (picture and context kept meanwhile, carries on without restarting);
    freed when a cover / the clock replaces it or the page closes. Long press still opens the Visualisation page.
  - Presets keep their own colours (colour combinations, Sensitivity, Amplitude and Bar thickness are for the
    spectrum / analyser pictures). In the pattern list, MilkDrop choices show a name tile instead of a live preview.
  - APK: libprojectM (~15 MB before packaging) is added.

## Video "Rotate" button (requested 2026-11-20 23:14)
- New "Rotate" button in the video player's bottom row (next to the format button): turns only the film's picture
  90° clockwise per press (90° → 180° → 270° → back to normal) for a video filmed or recorded the wrong way, so it
  looks humanly normal. The phone's own orientation isn't touched (the 🔄 button still does that).
- The label shows the turn ("Rotate · 90°"); the picture format is worked out for the turned picture (a sideways
  film turned upright is sized as an upright one). Kept with the video file (and forgotten with it); reopens the
  video at the same spot to apply. Video details show "Turned with Rotate".

## Spectrum / analyser "Amplitude" (requested 2026-11-20 23:25)
- New slider on Settings → Visualisation for all spectrum / analyser pictures: how much the bars jump between quiet
  and loud — ×0.4 (steady height, small ripples) … ×2.5 (from almost nothing to the full frame), default ×1.
  Works with Sensitivity (which lifts the whole movement). Helper with a live preview on a still hold.

## Lava flow + spectrum (requested 2026-11-20 23:30)
- New visualisation "Lava flow + spectrum": a lava lamp — soft blobs rising and sinking, merging and splitting when
  they meet, swelling with the bass and moving faster on the beat, with a dark glowing background — and the
  centred spectrum drawn over it, see-through (≈ 55 %). Both use the same colour combination (pattern colours: the
  lava's reds and golds, or the chosen custom colours). Bar thickness, Sensitivity and Amplitude apply to its bars.
- Lava flow + spectrum (23:32): the spectrum over the lava is on the vertical axis — rows growing left and right from
  a vertical middle line, bass at the top (row height = bar thickness). Lava flow at a finer grid: starts at 1.5×
  (135 × 240) and adjusts itself to the phone up to 3× (270 × 480), smoothly enlarged; the lava has no history, so a
  grid change never restarts it.
- Lava flow + spectrum (23:34): the bars use the lava's colour range — like a blob: the edge colour (first) at the
  tips, hotter toward the middle line, reaching the core colour (last) when the band is loud; quiet rows stay in
  the edge colours; peak marks in the edge colour.
- Lava flow + spectrum (23:36): low frequencies at the bottom of the analyser, treble at the top; red tips (bar ends
  and peak marks) whatever the colours; the lava's own colours ordered from the cool edge (deep red) to the hot core
  (gold).
- Lava flow + spectrum (23:38): the Amplitude slider also drives the lava — how far the blobs wander (smaller
  steadier, larger reaching the edges) and how much they swell with the bass — one slider for bars and lava.
- Separate sliders (23:39): "Lava amplitude" (Lava flow only: blob wander and swell, ×0.4 … ×2.5, default ×1) and
  "Bars amplitude" (the bars, = Amplitude on the other pictures). Helper with live preview, like Amplitude.
- Settings kept per visualisation pattern (23:40): colours, brightness, movement, mixing, colour speed, definition,
  frequencies, bar thickness, sensitivity and the amplitudes are remembered for each pattern; choosing a pattern
  brings back its own settings (the first time it starts from the ones in use). Full-screen brightness stays one
  setting for all.

## Live preview on the Visualisation settings page (requested 2026-11-20 23:41)
- A live preview is always shown on Settings → Visualisation: a small floating window (at first beside the pattern
  buttons, on the right) showing the chosen pattern with every setting change at once, moving with the music. Drag
  it anywhere (its place is kept); tap it to switch small / large. Replaces the 3-second preview after picking a
  pattern.
- Export / import (23:44): the setup file now carries every visualisation pattern's own settings (not only the one
  in use); importing brings them back (the file's ones replace this phone's for the same patterns).
- Visualisation is its own export category (21 Nov 01:01): "Visualisation (all patterns' settings)" next to
  "Alarms and clock"; tick it to export / import every pattern's settings and the one in use. Setup files from
  before the split (visualisation inside the alarms section) still import it.

## Problem reports (2026-11-21 01:51)
- Settings → Logs → "Collect error logs": one zip (saved where you choose) with errors only (02:03): every log
  page's failures (app-errors.txt), the system log's error / fatal lines incl. crash stacks (system-errors.txt),
  why the app ended the last times with crash / not-responding traces (exits.txt), and the phone / app details and
  settings (info.txt, no passwords or keys) — to send for a problem. Saved straight to Download/vlc_interface
  (no file picker, 02:04).
- Crash entries now also say which page was on screen and list the app's own code lines first.

## Crash fixed: app closing at the end of a ReplayGain scan (reported 2026-11-21 01:53 / 01:55)
- "Vertically scrollable component was measured with an infinity maximum height": the ReplayGain report windows
  ("ReplayGain done" and "ReplayGain scan: N problems"), which pop up over any page (the player too) when a scan
  ends, scrolled their text inside a window that already scrolls it — Android doesn't allow that and closed the
  app. The inner scrolling is removed; the window's own scrolling stays.

## Video player fixes (reported 2026-11-21 01:57 / 02:01)
- Header upright: the title is no longer squeezed between the symbols (it's shown under the video); the symbols
  (back, home, lock, settings, Shazam, background work, screen-on, exit) are spread evenly over the bar.
- Orientation: phone videos recorded upright (e.g. WhatsApp VID-…mp4) were laid out as wide videos — a short wide
  box with the upright picture small inside. The recorded rotation is now read from the file with Android's own
  reader (phone files) and the picture is laid out by its real shape (upright → the tall layout, two thirds of the
  screen, or full screen); other files keep libVLC's rotation flag, and nothing is turned twice.
- Previous / next file buttons (02:01): ⏮ and ⏭ on both sides of −10 / play / +10 go to the previous / next file of
  the list the video was opened from (its folder).
- Error log export made crash-proof (02:05): it runs off the screen's thread and catches every failure (also
  running out of memory), so it can't take the app down; each part of the zip is collected on its own (a part that
  fails becomes a note, the rest is still saved); the system log is read as error lines only, the latest 20 000 at
  most; the zip is written as a hidden "pending" file and only appears when complete — if anything goes wrong
  (even the app closing mid-way) no broken zip is left. Crashes themselves are always kept (crash log and Android's
  exit records), so the next export still contains them.

## For 1.58.0 — from the 1.57.0 error log (uploaded 2026-11-21 02:11)
- The 3 crashes in the log (00:44, 01:16, 01:30) are the ReplayGain-report crash already fixed in 1.57.0.
- Video with sound but no picture: between 01:59 and 02:01 libVLC repeatedly logged "can't get Video Surface" /
  "video output creation failed" / "BufferQueue has been abandoned" (Samsung A56, WhatsApp videos, shuffle). The
  picture output is made once, when a video starts; when the video view was not ready yet (video player screen
  still opening, e.g. after a song in the same list) or its surface was taken away while playing, the video went on
  with sound only. Now: when the video starts, when its view is attached / back on screen, and when the picture
  output disappears while the video plays, the app checks that a picture exists; if not, the video is re-opened at
  the same spot (once per video) and a note is written to the Logs ("VOUT").
- That case no longer marks the file as "hardware can't decode it" (it was a missing picture, not a decoder fault),
  so such files aren't pushed to software decoding for good.

## Sound engine and pitch (requested 2026-11-21 02:22)
- False alarms of the app's own sound output fixed. The log had 33 "App output gave no sound → switched to libVLC
  output" entries; they were mostly wrong:
  - "the phone did not play the sound (state 4 …)": the sound stream had been opened anew during the 4-second check
    (new song format, output change, Bluetooth reconnect) — a new stream counts its played sound from 0 again, which
    looked like "nothing played". The engine now numbers its streams and the check only compares the same stream.
  - "libVLC delivered no sound (state -1)": libVLC was between two sound outputs (track change, end of a video) or
    the song itself wasn't moving (paused, seeking, network wait). These now just get looked at again.
  - Judged a failure only when the song really moved on ≥ 2 s on the same stream with no sound. Real failures (the
    phone refusing the stream, no sound while playing) still switch to libVLC's output as before.
  - Each false alarm had restarted the song and dropped the app's sound chain (tone, loudness, EQ, limiter) for
    libVLC's plain output — a sound that changed for no reason.
- Pitch / speed: libVLC keeps the player's speed from one item to the next, so after a video watched at another
  speed the next song played faster or slower (time-stretched, with its warble) while the button showed 1×. Every
  item now starts at normal speed (1×), as shown.
- Checked again, no other pitch difference: the app's own output tells libVLC the rate the phone really opened (libVLC
  converts to it); when the phone changes output mid-song, the app's converter goes from the song's rate to the new
  one exactly (no drift); the visualisation, EQ and meters use the song's rate.

# After 1.58.0

## Whole-code check (requested 2026-11-21 02:34)
- Checked: the release build's compiler warnings (only 3 deprecation notes), the C sound / projectM / MP3 code with
  the clang analyzer (no findings), and the whole Kotlin code for the kinds of mistakes that close an app
  (scrolling inside scrolling like the ReplayGain crash, limits that can turn upside down, empty lists, forced
  values, network on the screen's thread, background errors, pictures used after being freed, damaged saved data).
- Fixed:
  - Seek bubble on a narrow player bar (narrower than the bubble) and dragging the floating play button on a
    window smaller than it: a limit could turn upside down → the app closed.
  - A network song cached ahead: looked up twice; if the cache dropped it in between, the app closed when the song
    started. Now looked up once.
  - Very long, thin album pictures (a side shrinking to 0 px when resized) → the app closed. At least 1 px now.
  - Background work (cover search, ReplayGain scanning, radio recording, weather, VPN checks, saving settings,
    alarms, playback service…): an unexpected error in one task no longer closes the whole app; the task stops and
    the error is written to Settings → Logs → Crashes as "Background error (app kept running)" with its trace.
  - Visualisation pictures were freed by hand while the last frame could still be on its way to the screen (a
    "recycled bitmap" crash risk, when closing or when the lava grid changes size). Now simply let go and freed by
    Android.
  - MusicBrainz lookups (cover search) always run off the screen's thread.
  - Alarms: one damaged part of the saved alarms (or one damaged alarm) emptied the whole alarm list, and the next
    save wrote that empty list back. Each part and each alarm is now read on its own.
  - Settings file unreadable: before defaults are used (and saved over it), it is kept aside as
    state.json.bad-<time> so libraries, playlists and settings can be recovered; noted in the Logs.
  - projectM: out of memory when creating a picture is handled (no crash).

# After 1.59.0

## Video proportions in every format (reported 2026-11-21 02:56)
- Wrong width / height proportions: sideways only Crop was right, upright only Fit. The app shaped the video box
  itself (from the size and rotation it worked out) and had libVLC stretch the picture into it; whenever the app's
  idea of the shape differed from the picture libVLC really shows (its own rotation, pixel aspect, the box size at
  the moment it measured), the picture was squeezed.
- Now libVLC sizes the picture itself in every format, as it always did for Crop: the video view covers the whole
  area and the picture is fitted with its real proportions — Fit (whole picture, to the edges), Fill (whole area,
  stretched on purpose), Crop (whole area, edges cut), 16:9 and 4:3 (that shape), 1:1 (own shape, grown to the edges
  like Fit). Small videos still grow to the edges.

## Favourite stations: tight rows with flags (reported 2026-11-21 02:58)
- The favourites list now looks like the Find stations results: no extra gap between stations (the ⋮ button no
  longer adds height; the row spacing follows Look → vertical spacing), and in front of each station its country's
  flag — read from the country code kept with the favourite (e.g. "· ES") — or, when it has none, the globe turned to
  where the station's server is (looked up once per server, Europe while looking / when nothing is found).

## Video format analysis (requested 2026-11-21 03:02, procedure 03:05)
- Settings → Logs → "Video format analysis" → Start: analysis mode on. Every control of the video player stays on
  screen (no auto-hide, a tap doesn't hide them) so the photos show the whole screen as used, and an
  "Analyse 5 videos" button (with ✕ to leave the mode) sits in the middle of the video player.
- You open the right folder and start the first video yourself, then press "Analyse 5 videos". On that video and
  the next 4 of its list, one after the other: every format (Fit, Fill, Crop, 16:9, 4:3, 1:1) in the current
  orientation, then the phone turned the other way and every format again; each step photographed and measured.
  A small note on top says the step (kept out of the photos).
- Each photo: the screen with the real video picture in its place (ordinary screenshots leave the video black),
  outlined: red = the video view, green = the surface libVLC draws on, yellow = where the picture really is (the
  non-black part). Numbers per step: screen size, the three boxes and their shapes, the surface's buffer size,
  libVLC's track size, pixel aspect, orientation flag, the file's own rotation, the Rotate button, the app's picture
  size, the format chosen / given to libVLC, libVLC's aspect ratio and zoom, the decoder; and the shape seen against
  the expected one (≈ 0 % for Fit / 1:1).
- At the end everything is packed into one zip in Download/vlc_interface
  (vlc-interface-format-analysis_<date_time>.zip: report.txt + up to 60 photos) to upload, and the player is reset
  (03:05): back to the first video at the spot it was, playing or paused as it was, each video's own format and the
  phone's orientation setting as before; analysis mode turns itself off.

# After 1.60.0

## Picture size self-check (from the format analysis uploaded 2026-11-21 03:19)
- The analysis (5 WhatsApp videos, upright 1072×1920 / 720×1280 / 478×850, 60 photos) showed the 1.60 sizing is
  right: Fit, 1:1, Fill, Crop, 16:9 and 4:3 gave exactly the shape each format calls for in 52 of 60 photos, upright
  and sideways.
- The 8 others kept a previous size: the new size libVLC set was dropped because it came while Android was already
  laying the screen out (e.g. upright 4:3 still the Fit shape, sideways 1:1 still 16:9, sideways Fit 1.5 % too wide
  after the 4:3 before it).
- Now after every change (format, turning the phone, new video, size of the video area) the app measures the video
  surface against the size the format calls for and, while they differ by more than 1 %, applies the sizing again
  with a fresh layout (every 0.35 s, up to 6 times).
- Format analysis: each photo's report now says the surface size the format calls for and OK / WRONG (the yellow
  "picture seen" box is not reliable while the controls are on screen); 2.6 s per step so the self-check has run.

# After 1.61.0

## Notification bar: a sign whenever a player is working (requested 2026-11-21 11:17, Android 12)
- The player notification was on a low-importance ("silent") channel: Android 12 and newer (Samsung by default)
  show no status-bar icon for silent notifications, so nothing in the notification bar said a player was working.
- Now on its own channel "Player working" at normal importance, but fully silent (no sound, vibration, light or
  pop-up): the ▶ icon is in the status bar and the player notification (title, artist / station, controls) in the
  notification shade while songs, a radio station or a video play; ⏸ while paused. Lock screen shows it too.
- Shown at once (Android 12 otherwise waits up to 10 s for a foreground notification), and if Android refuses the
  foreground start while the app is in the background (e.g. playback resumed by Bluetooth), it's still shown as a
  plain notification instead of not at all.
- The old "Playback" channel is removed from the app's notification settings (replaced by "Player working").

## Settings lists: drag to reorder (requested 2026-11-21 11:28 / 11:29 "on all of it")
- Every ordered list in the settings — Look → "Order of the player rows" (Songs / Radio / Both) and Look → "Order of
  the Settings links" — no longer uses ▲ ▼: drag a row by its ≡ handle (or long-press anywhere on it) up or down,
  the other rows make room as it passes, let go to keep the new order.
- No ✕ on these lists (2026-11-21 11:30–11:32): a list that is only for putting items in order never has an ✕ —
  every player row and every settings link always stays; they can only be moved. "Reset order" puts back the
  original order. Helpers and the help guide updated.

## Long names scroll sideways, one way, with a speed per list (requested 2026-11-21 11:34 / 11:35, text helpers)
- Names too long for their row glide continuously right to left, starting over seamlessly (no back-and-forth);
  names that fit stay still. Each row starts at its own moment so a list doesn't move all at once.
- Where: radio station names in every list — favourite stations (radio player, Library → Radio), Find stations
  results (radio player, Library → Radio) and station lists from playlists; Library → Songs (was back-and-forth);
  the phone and network folder lists (folders and songs; were cut to two lines); video names in those lists; the
  players' titles — song, station name and what it plays, video title (under the video and in the sideways bar) —
  now on one line at full size, centred when they fit, gliding when too long (were shrunk onto two lines); Up next
  lists as before.
- A speed slider for each list on its own settings page (0 = still, cut with …; 100 % normal; up to 300 %; Reset):
  Radio → "Favourite stations autoscroll", "Find stations autoscroll"; Library & files → "Songs list autoscroll"
  (starts from the old Songs list setting), "Folder lists autoscroll"; Video → "Video lists autoscroll"; Look →
  "Up next autoscroll" (the old Look slider), "Player titles autoscroll". Text helper on a long press or a still
  hold on the slider.

## Slider helpers once per session (requested 2026-11-21 11:39)
- The helper pop-up that opens when a slider is held still now appears only the first time for each slider; after
  that, holding the slider still does nothing more until the app is restarted. A long press on the setting's text
  still opens its helper whenever wanted.

## Alarms without their permissions: red area and a pop-up (requested 2026-11-21 11:41)
- When Android hasn't given the alarms what they need (usual right after a new install): exact alarms, notifications,
  full-screen alarm (Android 14+), battery not "Restricted" — the alarm area under the clock is red (red tint and
  border, also the small sideways chips) with "⚠ Alarms may not ring: …" on top, whether or not an alarm is on.
- Any touch on the alarms there (an alarm, its switch, + Add alarm, ⚙, ⚠) first shows "Alarms need permissions":
  each missing permission with "Grant", which opens the Android page where exactly that permission is granted for
  the app (11:42): Exact alarms → "Alarms & reminders" for the app; Notifications → Android's own "Allow
  notifications?" request (13+), or the app's notification switch when Android won't ask again / on Android 12;
  Full-screen alarm → "Full-screen notifications" for the app; Battery: Restricted → the app's battery page (or the
  closest page the phone has, last the app's info page). Same "Grant" buttons in Alarm settings → alarm health; "Later" goes on with what was
  touched, Close cancels. Checked again each time you come back to the app: once everything is allowed the area is
  back to normal and touches act at once (a touch waiting behind the pop-up then just goes on).
- Notification symbol (11:44): the same orange rounded square in every state, only the symbol inside changes —
  ▶ playing, ⏸ paused, and ⏭ on the "Up next" notification (was Android's plain play / pause / next arrows). Orange
  in the shade and on the lock screen; in the status bar Android draws every app's symbol white, so there it's the
  same square shape with the symbol cut out.
- Header line of the player notification (11:47 / 11:48): next to the orange ▶ square, what plays and the time
  left — "Pink Floyd · 3 min left" (artist, else album), "RadioBlues-Flac · Live", "Video · 12 min left";
  refreshed once a minute. In the shade and on the lock screen (the status bar can only show the symbol).

## Station bitrate shown as "1500k" (requested 2026-11-21 11:50)
- Radio lists and the radio player show the bitrate as the value followed by k ("1500k", "128k") and no codec name
  any more (no OGG / MP3 / AAC / FLAC …): favourites, Find stations results, Library → Radio, the radio player's
  details line. Other parts of the details (style, country) stay. Station details pop-ups keep the full data.

## One style for every details pop-up (requested 2026-11-21 11:51)
- Songs, videos and stations, from every list and player, now open the same kind of details pop-up (the style of the
  video details): its title, "Tap a line to copy it.", sections in the accent colour, each line with the label on
  the left and the value on the right and thin dividers between lines, a tap on a line copies its value, "Copy all"
  copies everything, Close.
  - Song / video file (list and player menus, was "Tags & ReplayGain"): "Song details" / "File details" — File,
    Tag records, ReplayGain in the file, ReplayGain kept in the app, and which values the player uses.
  - Station (favourites, search results, radio player): "Station details · <name>" — In the app, Live stream (while
    it plays), Radio directory (was label above value, different sizes).
  - Playing video (long press): Video details, unchanged look, now the shared one.
- Share (11:53): every details pop-up also has "Share" — Android's share sheet with all the details as text (to a
  message, mail, notes, another app); next to "Copy all" and "Close".

## The same menu on every media item in Browse and the Libraries (requested 2026-11-21 11:56)
- Songs and videos (phone and network folders, Library → Songs, playlists, queue, Up next): ▶ Play now, Play next,
  Add to queue, Add to playlist…, Details… (was "Tags & ReplayGain…"), Share details…, ReplayGain scan… (songs), and
  what was already there (Select, Move up / down, Open song folder, Remove from lists, Delete file).
- Folders (phone folders in Library, folders in phone / network browsing): now also "▶ Play all now", "Details…"
  and "Share details…" next to Play all next, Add all to queue, Add all to playlist…, New playlist from this folder,
  ReplayGain scan (with subfolders, audio library), Select, Remove folder from lists.
- Folder details (shared style): Folder — name, place, source; Inside (with subfolders) — songs, videos, folders
  with files, total play time (counted when opened). Song / file details now also list artist, album, length and
  the file's place. "Share details…" opens Android's share sheet with the same text as the pop-up.

## Automatic ReplayGain for folders (requested 2026-11-21 12:01–12:03, text helper)
- Settings → Audio → ReplayGain: "Automatic ReplayGain for folders" (on by default).
- When a song without any ReplayGain starts playing from the phone or from the network at home, every song of its
  folder that has none is measured in the background — no question, no notification, no progress, no report.
  Each gets its track gain, kept in the app (files unchanged); the playing song uses its value as soon as it's
  measured. Songs that already have ReplayGain are left as they are. Once per folder while the app runs.
- When the whole folder is done, a short pop-up for 5 seconds: "✓ ReplayGain added — All N songs of "<folder>" were
  scanned", each song with its new gain (+2.31 dB / −4.10 dB, in the accent colour; "not measured" in red), up to
  10 lines then "… and N more". Tap outside to close it sooner.
- Kept as before (12:02 / 12:03): network songs reached through the VPN (away from home) — no automatic scan there
  (slow); setting off: the "No ReplayGain — scan?" question for every folder.

## ReplayGain not written to network files: found, logged, scanned again (requested 2026-11-21 12:06–12:09)
- Every ReplayGain measurement notes, per song, its date and where its values went (written to the file, cached
  until the song ends, kept in the app, not written …).
- Right after writing to a network file, the file is read back from the server; no ReplayGain there → the result
  says "not written: … has no ReplayGain when read back — kept in the app", an error in the ReplayGain log (part of
  "Collect error logs"), and the app keeps the value meanwhile.
- A scan that includes network songs measured less than 10 days ago reads their files first:
  - ReplayGain in the file → left out of this scan, nothing shown;
  - none although the values were meant for the file → it wasn't written: error in the ReplayGain log ("scanned
    for ReplayGain on <date> (<where>), but the file has no ReplayGain — it wasn't written; scanned again"), the
    song is scanned again, and a short pop-up (5 s, at most once an hour, 12:07 / 12:08 no spam) names one such
    song: "⚠ ReplayGain wasn't written — "<song>" — This item was previously scanned for ReplayGain on: <date>".
- Phone songs and the automatic folder scan aren't affected.

## Logs purged monthly (requested 2026-11-21 12:10)
- Every log (servers, ReplayGain, sound engine, player, deleted files, crashes …) drops its entries older than one
  month, oldest first; a log left empty is removed. Done at each app start and once a day while the app runs.
  (The 1000-entries-per-log limit stays.)

## Review of the requests since 1.61.0 (2026-11-21 12:13)
- Long names also glide in the queue (Up next autoscroll) and in playlists and the saved radio songs list (Songs list
  autoscroll) — these had been left cut with "…".

## Video player: "Audio sync" button for Bluetooth (requested 2026-11-21 12:17)
- New "Audio sync" button on the video player (top button row, sideways and upright, and under the video when it's
  on top); it shows the value when one is set ("Audio sync 0.25 s").
- It opens a slim bar at the bottom of the picture: "Audio sync · <sound device>" with the value in a small box
  ("0.00 s"), Reset, ✕, and under it a slider across the whole width for fine setting (12:19): from 0 to 2.00 s in
  0.01 s steps, pushing the sound forward (earlier) — over Bluetooth the sound only ever comes after the picture, so
  it starts at 0 and only goes that way. Applied while dragging; a tap on the picture closes the bar.
- Kept for that sound device and that video file together, and found again whenever that video plays on that
  device. Other videos played on the same device during the same session start from the last value set (a
  Bluetooth device's delay is usually the same), until one gets its own. Older offsets ("this file" / "this output"
  from Audio & subs → Sync sound) are used when there's nothing newer.
- Changing the sound device while a video plays (Bluetooth connects / disconnects) puts on that device's value at once.
- A video that started from the session's value and runs fine with it (12:21) — not changed after 30 s of playing,
  or played to its end before that — keeps that value as its own for that device, like one set by hand.

# After 1.62.0

## Alarm history (requested 2026-11-21 12:30)
- Past alarms are no longer shown in the alarm area in front of the player (12:30 / 12:31): one-time alarms that
  already rang — also those that rang with an older version — and switched-off one-time / "specific dates" alarms
  whose date (or every date) is over.
- They're listed in Alarm settings → new section "History" (under Alarm health), newest first: time, name and when it
  was set for, "Rang <day, time>"; a tap opens the alarm. Each has a switch — on sets it again for its next time
  (a passed date is dropped) and it goes back in front of the player, "06:30 will ring" — and a red ✕ that deletes it.
- Switch on in History (12:47): the alarm is set for the next time the clock shows its time — today if that time
  is still ahead, otherwise tomorrow — as a one-time alarm (its old date / dates are dropped); a short note says
  "06:30 will ring today" / "… tomorrow".
- Confirmation at the top of the page whenever an alarm is set (12:49): switched on in History, switched on in
  front of the player, or saved on leaving the alarm page (when on). A short pop-up (the short pop-up time, at least
  4 s; tap to close): "⏰ Alarm set · 06:30 · <name>", the day it rings next ("Today, Sat 21 Nov" / "Tomorrow, …" /
  the date; weekly alarms add their days, specific dates how many), and "Sound: Radio · <station>" / "Phone music" /
  "Alarm sound".
- Alarms switched off by hand before ringing stay in front of the player as before.

## Open SHOUTcast / Icecast links (requested 2026-11-21 12:34)
- The app is offered in Android's "Open with" for radio links from other apps (browser, mail, chat, file manager):
  - links marked as SHOUTcast / Icecast playlists by their type — audio/x-scpls (.pls), audio/x-mpegurl (.m3u),
    application/xspf+xml (.xspf) and the other names these go by;
  - links marked as live audio streams (audio/mpeg, aac/aacp, ogg, opus, flac) over http / https;
  - links whose name ends in .pls / .m3u / .xspf, even when the site doesn't mark them;
  - icy:// links, and .pls / .m3u / .xspf files opened from the phone.
- A playlist is read and its first stream is played in the radio player, named by the playlist's title
  (else the server name). A bare stream plays directly. Normal song / video files open as before.

## Visualisation button and double tap on the picture (requested 2026-11-21 12:39)
- The visualisation button (round, under the clock button, in the song / radio player) now puts the visualisation in
  the album picture's place (station logo for radio) instead of opening it full screen; ringed in the accent colour
  while on, like the clock button. Pressed again: the picture comes back. Kept while the app runs.
- The clock keeps its priority: pressing the visualisation button while the clock is shown puts the clock away and
  shows the visualisation.
- Double tap on the picture place — album picture, station logo or the visualisation there — opens the
  visualisation full screen. Long press keeps what it did (picture search / Visualisation settings).

## Full-screen visualisation: "Double tap to exit" (requested 2026-11-21 12:42)
- Opening the visualisation full screen shows a short pop-up in the middle, in big letters on two rows: "To exit back to application, / double tap anywhere." (12:44)
  (dark rounded box, fades away after about 2.5 s). A double tap anywhere closes the full screen, as before.

## Vibration and lights per alarm (requested 2026-11-21 12:50 / 12:51)
- Each alarm's page, under Volume: "Vibrate (this alarm)" (switch) and "Light blinking (this alarm)" (Off /
  Notification light / Flash light). Kept with the alarm and used instead of the alarm clock settings when it rings.
- Alarm clock settings → Ringing: renamed "Vibrate (default)" and "Light blinking (default)" — used only by alarms
  that have no choice of their own (alarms from before this version, until changed on their page). A new alarm
  starts from the last alarm set, these two included.
- Text helpers on both (hold the setting).

## Screen flash instead of the notification light; flashing stops when the phone moves (requested 2026-11-21 12:55 / 12:57)
- Light blinking choices (alarm clock settings default and each alarm's own): Off / Screen flash / Flash light —
  "Notification light" is replaced by "Screen flash" (alarms and settings that had it get Screen flash).
- Screen flash: while the alarm rings, half of the ringing screen flashes (on / off every 0.5 s, at full brightness)
  — the top half upright, the left half sideways — and the other half keeps the clock, the alarm's name and Snooze /
  Stop / the unlock pattern. Brightness goes back to the phone's own afterwards.
- Colour: a row of swatches under the choice (white, red, orange, yellow, green, cyan, blue, violet), white by
  default (12:57); per alarm like the rest, the settings' colour as default.
- Moving the phone stops the flashing — screen flash or the camera's flash light — at once; sound and vibration go
  on until Snooze / Stop. (The first 1.5 s after ringing starts are ignored so the vibration isn't taken for a move.)
  Rings again after a snooze → flashing again.

# After 1.63.0

## Alarm history moved to the alarm page (reported 2026-11-21 13:41 / 13:43)
- "History" is now at the bottom of the alarm page (new alarm and every existing alarm, under Delete alarm), no
  longer in the alarm clock settings. Always shown; empty, it says "No past alarms yet …". The alarm open on the
  page isn't listed under itself; a tap on a past alarm opens its page in place of the current one.

## Whole alarm system on / off (requested 2026-11-21 14:18; clock kept 14:32)
- Main Settings page, under the settings links: a big button "⏻ Turn off the alarm system" (red) / "⏻ Turn on the
  alarm system" (accent colour), with a line saying what it does.
- Only the alarms are switched off — the clock stays as it is (14:32): the ⏰ clock button, the clock in the players
  with its weather, the clock aspect, screen saver, city and weather settings.
- Turning off asks first, then: a ringing, snoozed or wake-checked alarm ends at once; no alarm is set with Android
  any more (nothing rings, also after a restart of the phone); the "Next alarm" notification and the alarms in the
  phone's calendar are removed. Hidden everywhere: the alarms under the clock (and their red permission warning),
  every alarm setting (Alarm health, Ringing, Waking up, Situations, Alarm page and calendar, System …), Look →
  "Alarm rows under the clock", the wizard's alarm permissions (exact alarms, full-screen notifications, calendar).
- Settings → "Alarm clock" ("Off — the alarm system is switched off") then shows the big "Turn on the alarm system"
  button and the clock's own settings (Display: clock aspect, screen saver; Location: city, weather) — also on the
  wizard's alarm page. The alarms and every alarm setting are kept.
- Turning on: everything comes back, every alarm that was on is set again, and if Android lacks something the alarms
  need (exact alarms, notifications, full-screen alarm, battery) the "Alarms need permissions" pop-up opens with a
  Grant button for each.

# After 1.65.0

## Video player: Browse and Queue buttons (reported 2026-11-21 14:47 / 14:48 "cannot see any playlist or access location to open file")
- New buttons on the video player, with the other chips (sideways and upright over the picture, and under the video
  when it's on top): "📂 Browse" and "☰ Queue N" (N = videos after this one).
- Browse opens the folder (or playlist) the video was played from in the Library, the video marked, with every file
  menu (Play now, Play next, Add to queue, Add to playlist, Details …); from there any other folder or source.
  Back returns to the video player.
- Queue opens a panel over the video (it keeps playing): where it was played from ("Folder: …" / "Playlist: …"),
  Now playing, Up next with each video's length — tap to play it, ✕ to take it out of the queue, long press for its
  menu (Play next, Move up / down, Details …) — "Clear the rest", and "📂 Browse files to add".

## Video player upright: header bar like the song player (requested 2026-11-21 15:30)
- Upright (phone held upright, also with a tall video full screen), a fixed black header bar above the picture, as on
  the song / radio player: first row back, home, lock, video settings, Shazam, background-work sign, screen-on sign,
  exit, spread evenly; second row the other two players (Songs, Radio) on the left and the output on the right.
  Always shown (doesn't hide with the controls); locked, it shows only the lock to unlock.
- These buttons are taken off the picture upright (top symbol row, output, Songs, Radio) and out of the button row
  under the video; the picture starts under the header. Sideways stays as it was (one row over the picture).

## Video player upright: only the position bar on the picture, everything else below it (requested 2026-11-21 15:32)
- Upright, the picture carries only the position bar (time, bar, time left — shows / hides with a tap); every other
  button is under the picture, in groups:
  1. the title;
  2. ⏮  −10  ▶ / ❚❚ (big, accent)  +10  ⏭, centred;
  3. Audio & subs · Audio sync · Hue & sat · speed;
  4. 📂 Browse · ☰ Queue N;
  5. Format: <now> → <next> · Rotate · Bigger / Smaller (tall videos) · 🔄 Turn · PiP;
  then Up next for wide videos. The area scrolls when it doesn't fit.
- Upright is always picture on top, controls below (header bar above): tall videos take about 60 % of the room,
  "Bigger" (or a double tap in the middle of the picture) about 80 %; wide videos keep their own shape. Sideways
  unchanged.

## Video player: Up next like the song player, no Queue button (requested 2026-11-21 15:36)
- Under the upright video's buttons, "Up next" exactly as on the song player: the title with "Queue › <time left>" on
  the right (opens the whole queue page: reorder, remove, save as playlist), then the next files — as many as Look →
  "Up next" count — numbered, names gliding when long, each one's length; tap plays it, long press opens its menu
  (Play next, Move up / down, Remove from queue, Details …). Shown for every video (wide and tall).
- The "☰ Queue" button is removed from the video player (upright and sideways); the files row keeps "📂 Browse".

## Video player rows in "Order of the player rows" (requested 2026-11-21 15:42)
- Settings → Look → "Order of the player rows": Songs / Radio / Video / Both. "Video" lists the rows under the upright
  video's picture — Title · Play buttons · Audio & subs / Audio sync / Hue & sat / speed · Browse · Format / Rotate /
  Turn / PiP · Up next — dragged by ≡ (or a long press) like the song rows, no ✕; "Reset order" puts back the
  original order. Kept in settings and export. "Both" stays songs + radio.
- The video player lays its rows out in that order; the helper's preview shows a Video column next to Songs and Radio.

## Video player button labels (requested 2026-11-21 15:47)
- "Audio & subs" → "Subs/Sync", "Audio sync" → "Audio/Sync" (no value on the button, 15:48 — it's in the bar it opens),
  "Hue & sat" → "Hue/Sat" (both words capitalised, 15:48) — on the video player upright and sideways, and in Look's Video row names.

## Video player: 🔄 turn button removed (requested 2026-11-21 15:49)
- The 🔄 button that turned the phone's screen between upright and sideways is gone (upright, sideways, and from the
  Format row): the phone's own auto-rotate does it. "Rotate" (turns only the film's picture) stays.

## Video player: PiP by double tap in the middle (requested 2026-11-21 15:50)
- The PiP button is removed (upright and sideways). A double tap in the middle third of the picture now opens
  picture-in-picture; double taps on the left / right thirds still seek back / forward. (For tall videos upright the
  middle double tap used to switch Bigger / Smaller — that's now only the "Bigger / Smaller" button.)

## Buttons: no spaces around "/" (requested 2026-11-21 15:53)
- Button labels written with a slash have no spaces around it: Subs/Sync, Audio/Sync, Hue/Sat (video player),
  "Import M3U/PLS" (playlists), "+ LAN/Internet" (Songs list).

## Horizontal rows always fit the screen (requested 2026-11-21 15:56)
- New fitting row: its items are laid out as designed when they fit; when they don't (narrow phone, big Button size or
  text size, long output name), the whole row shrinks evenly — buttons, symbols, text and tap areas together — to
  exactly the screen width, so nothing overlaps and nothing goes past the edge.
- Used for: the song / radio player header (both upright rows and the sideways row), the video player header (both
  rows), the video player's sideways top row (was scrolling sideways), the play row under the upright video. The song
  player's control buttons already shrank this way; the button groups under the video wrap onto more lines.

## Subtitle look: full settings (requested 2026-11-21 16:05)
- Video player → Subs/Sync → "Aa Style" now has, each with a live preview (a picture with the line drawn at its
  height, with border and shadow):
  - Font (as before) and Font size 50–200 % (+ Bold);
  - Font colour (white, yellow, light grey, cyan, green);
  - Font border: colour (black, dark grey, grey, white, dark blue, dark red) and width 0 (none) … 10;
  - Font shadow: colour (same choices), width 0 (none) … 10 (how far it falls), direction (8 arrows ↘ ↓ ↙ ← ↖ ↑ ↗ →)
    and transparency 0–100 %;
  - Dark box behind the text (switch);
  - Position on the picture in 10 steps, 1 = bottom … 10 = near the top.
- Long subtitle lines: libVLC already splits them to the picture's width and keeps every line of the block on the
  picture (the block grows upward from the chosen height).
- "Apply to video" as before (the video reopens at the same spot). Settings saved before keep their look (outline →
  border 4, shadow → shadow 3, dark box → box, old position → nearest step). Export / import carries them.

## Colour codes filtered out of subtitle files (requested 2026-11-21 16:09)
- Every subtitle file the player loads is given to it as a cleaned copy (the original file — on the phone or the
  NAS — is never changed): its colour codes are taken out, so the colours chosen in Subs/Sync → Aa Style apply.
  - SRT / VTT: <font color=…> tags and VTT colour classes; MicroDVD .sub: {c:$…} codes;
  - SSA / ASS: \c, \1c … \4c colour overrides in the lines; the file's styles get the chosen text and border colours
    (black shadow / box).
  - Italic, bold, positions and karaoke timing are kept.
- Covers: subtitles downloaded from OpenSubtitles, files added with "Add subtitle file", shifted / restored copies,
  and the same-name subtitle next to a network (SMB / web) video — now loaded by the app (instead of libVLC finding it
  itself) so it's cleaned too.
- Subtitle tracks inside the video file (MKV / MP4) too (16:12, turned on): libVLC drops their colour codes together
  with all their other formatting (italic, bold). This setting is the player's for every text subtitle (SRT-type), so
  added SRT files show without italic / bold as well; SSA / ASS tracks inside a video keep their own look.

## Choose the subtitles when a video opens (requested 2026-11-21 16:14)
- Opening a video that has subtitle tracks: a pop-up "Subtitles — This video has subtitles. Choose one:" lists Off and
  every track (the one in use marked ●). A tap on a choice sets it (and remembers it for that file) and closes the
  pop-up — no buttons; a tap outside keeps what's set.
- Once per video while the app runs: not again when the same video reopens at the same spot (format, decoder,
  subtitle style changes). Only for videos (not songs or radio).
- The choice is saved silently for that video (16:17): next time it opens — also after restarting the app — that
  subtitle (or Off) is put on by itself and the pop-up doesn't appear. Changing it later in Subs/Sync saves the new one.

## Subtitle format in Settings → Video, with a proportional preview (requested 2026-11-21 16:21)
- The subtitle look moved to Settings → Video → new section "Subtitle format" (above Subtitles): font, font size +
  Bold, font colour, border colour / width, shadow colour / width / direction / transparency, dark box, position in
  10 steps, Reset.
- Preview at the top of the section: a picture shaped like the video playing (16:9 when none; upright videos drawn
  upright), with a two-row sample subtitle drawn in proportion to it as the player draws it — font size, border,
  shadow distance and height on the picture all scaled to the preview.
- Video player: a "Subs/Format" button (with Subs/Sync, Audio/Sync, Hue/Sat — upright under the picture and
  sideways) and "Aa Style" inside Subs/Sync both open Settings → Video scrolled straight to Subtitle format; Back
  returns to the video.
- Saved at once. When you go back to the player, a playing video takes the new format on by itself (it reopens at the
  same spot for a moment) — no "Apply" button any more.

## Every video starts in Fit (requested 2026-11-21 16:25)
- Each video now always starts with the Fit format (whole picture, to the edges), whatever format it had last time.
  The format button changes it while watching; a reopen of the same video at the same spot (subtitle format,
  decoder, format check) keeps the format chosen meanwhile.

## Upright: picture at most 2/3 of the screen, never scrolling (answered 2026-11-21 16:26)
- Upright, the picture is as tall as its Fit shape needs across the full width, but never more than 2/3 of the screen
  height (tall videos: exactly 2/3); it stays in place. Everything else (title, play buttons, button groups, Up next)
  is ordered under it and scrolls in the remaining area.
- The "Bigger / Smaller" button is removed (no longer needed).

## Downloading subtitles: one tap does everything (requested 2026-11-21 16:33)
- Subs/Sync → Download subtitles: tapping a result (the row or its "Use") does the rest by itself — no questions:
  - downloads it and saves it next to the video under a free name: the video's name, else with the language
    ("Movie.es.srt"), else numbered ("Movie.es.2.srt") — an existing subtitle is never overwritten (the "Replace?"
    question is gone); kept in the app when the video's folder can't be written;
  - loads it into the player with the app's subtitle settings (Subtitle format, colour codes filtered), shows it
    and saves it silently as this video's subtitles (used again next time);
  - closes the panel back to the video, with a short note "Subtitles on (ES) · Saved next to the video as …".

## "Subs/Change" button: load / change the video's subtitles (requested 2026-11-21 16:36)
- New button "Subs/Change" on the video player (first in the Subs/Sync row upright, next to Subs/Sync sideways): opens
  the same subtitle pop-up as when a video opens — Off and every subtitle of the video (inside the file, plus any
  downloaded or added), the one in use highlighted (16:37: accent-tinted band with an accent edge, bold, ● and
  "in use"). A tap puts that one on, saves it silently for this video and closes the
  pop-up. With none: it says so and offers only Off.
- The "Subs/Change" button is highlighted in the accent colour (tinted, with an accent edge) while the playing video
  has subtitles of its own (16:38); plain when it has none.

## Buttons under the video: one size, centred rows (requested 2026-11-21 16:41)
- Every button under the upright video (Subs/Change, Subs/Sync, Audio/Sync, Hue/Sat, Subs/Format, speed, Browse,
  format, Rotate) has the same width and height — linked across their rows: the longest label sets the width for all.
- Each group wraps into rows centred across the page (as many per row as fit).
- Sizes follow the Button size setting; when the widest button wouldn't fit across the screen, all of them shrink
  together, text included. Highlighted buttons (Subs/Change with subtitles) keep the accent look.
- The format button now reads "Fit → Fill" (without "Format:") to keep the shared width small.

## Reordering: the button lines only (2026-11-21 16:44 / 16:46)
- Each line of buttons under the upright video is one item in Look → "Order of the player rows" → Video:
  Title · Play buttons · "Subs/Change, Subs/Sync, Audio/Sync" · "Hue/Sat, Subs/Format, speed" · Browse ·
  "Format, Rotate" · Queue box (Up next; named so 16:47) — dragged like the other rows. The buttons inside a line keep their fixed order (the
  per-button lists of 16:43 were taken back out).
- Lines are fixed (at most 3 buttons, never wrapping), centred; all buttons the same size, at most a third of the
  width each — they shrink together, text included, when that's needed. An order saved before keeps its place
  (the old single line becomes the two lines).

## Episodes: the whole series in the queue; save queues as playlists (requested 2026-11-21 16:48)
- Playing a video whose name looks like an episode from a folder (phone or network, subfolders included): the queue is
  the whole succession of that series — every file there with the same series name — in season / episode order
  (never shuffled), starting at the one tapped. Other files of the folder are left out.
  - Recognised: S01E05 / s1e5 / S01.E05, 1x05, Episode 5 / Ep 5 / E05, or a plain number after the name
    ("Show - 05"); the series name is what comes before it (separators, case and years ignored), e.g.
    "The.Office.S02E05.720p" and "the office s2e6" are the same series.
  - Videos that aren't episodes play the folder as before.
- "Save" next to "Up next" (video player and song player): saves the whole queue as a new playlist; the name proposed
  is the series ("The Office") or where it was played from, and can be changed. The Queue page keeps its
  "Save as playlist".

## Queue: drag to reorder (requested 2026-11-21 16:51)
- Queue page and the "Up next" boxes (song player and video player): each entry has a ≡ handle — hold it and drag up
  or down; every half row passed moves it one place in the queue, the row lifted and following the finger. Tap and
  long press (menu) work as before. In Up next an entry can't be moved above the one playing.

## "+ Folder" on a LAN location (requested 2026-11-21 16:57)
- Library → LAN (and Internet): next to a location's folders and "↻ Rescan", a "+ Folder" button. It opens a small
  folder browser of that location from its top: tap a folder to go in, ‹ to go up, "Add this folder" to add the one
  shown — it joins the location's folders (the same as ★ on a folder page) and is indexed for search in the
  background. A folder already added says so.
- For every network location (16:59): each saved LAN and Internet location (and every one added later) has "+ Folder";
  locations "Found on your LAN" have it too, next to "Save as preset" — adding a folder there saves that location
  with the folder (when it needs a user name, Save as preset first). Not for UPnP media servers (no folder paths).

## Video player sideways: top bar that hides itself, buttons in two side columns (requested 2026-11-21 17:03–17:07)
- System buttons on top: back, home, the title, lock, video settings, Shazam, background work, screen-on, exit — on a
  dark band that slides down over the picture when the top edge is touched or swiped down (or the controls are shown
  with a tap) and hides itself 3 s after the last touch; hidden, only a thin handle shows at the top edge. It fits the
  width (shrinks evenly when needed).
- Player buttons in two slim columns against the side edges, all one size, shrinking together when the screen is
  short: left — the output, 📂 Browse, Fit → Fill, Rotate, speed (moved left 17:10); right — Subs/Change (lit when
  the video has subtitles), Subs/Sync, Audio/Sync, Hue/Sat, Subs/Format. Both columns centred on the height.
- Songs and Radio are no longer on the sideways video screen (still in the upright header). The bottom button row is
  gone sideways (its ⏮ ⏭ are in the middle, format and Rotate in the right column): only the position bar at the
  bottom. The middle buttons and the position bar sit between the columns. Double tap in the middle: PiP.

## On screen buttons size; side columns against the edges, buttons one on another (requested 2026-11-21 17:13)
- Sideways: both columns sit against the side edges with the same small padding; separate rounded buttons with a small
  gap (the earlier look kept, 17:15), all the same size; the output is the first button of the left column (its name
  in the accent colour, a tap opens the output choice). Both centred on the height.
- Settings → Video → new section "On-screen buttons": "On screen buttons size" 60–160 % (default 100 %, Reset) — makes
  the video player's buttons bigger or smaller together: the side columns sideways and the buttons under the picture
  upright. Never larger than the screen allows: the columns' buttons share the height equally at most, so they never
  overlap or leave the screen (gaps counted); long labels are cut with "…" when a button gets narrow.
- Position bar sideways (17:18): under the side columns, from edge to edge with 20 dp to each edge (tap or drag
  anywhere on it to jump); the columns end above it and are compressed to the height left.

## Video position bar: time under the finger, double tap "Jump to time" (requested 2026-11-21 17:22)
- Sliding on the video's position bar shows the time at the finger in a small accent bubble above the knob (the time
  on the left follows too); letting go jumps there.
- Double tap on the bar: a "Jump to time" box like a cassette — hh : mm : ss in three boxes (numbers only, 2 digits
  each); a box left empty counts as 0 ("" : 12 : "" = 00:12:00). Jump (or Go on the keyboard) goes there (at most the
  video's end); the time entered is kept and shown again next time. The video's length is shown under it.
- Typed with the app's own small digit pad (17:26) — 1–9, ⌫, 0, → — inside the box; Android's keyboard never opens.
  Tap hh / mm / ss to choose the box (highlighted); two digits fill a box and the next one is chosen; the first digit
  typed in a box replaces what was there; → goes to the next box.
- Every number input in the app behaves the same (17:27): typed with the app's own small digit pad (1–9, ⌫, 0, ✓ or
  →), Android's keyboard never opens — Jump to time (video), Jump to (song player: min : sec), Sleep after N songs /
  minutes, the sleep timer's custom minutes, radio recording "Continue for … minutes", and Port on a network
  location. A tap on a number field opens its pad under it (one at a time), the first digit replaces what was there,
  ✓ closes it.

# After 1.66.0

## 1.66.0 closed at start — fixed (reported 2026-11-21 17:37)
- Cause: the option that was to drop colour codes from subtitle tracks inside videos ("--no-subsdec-formatting")
  doesn't exist in libVLC 3; libVLC refused to start with it, and the app closed as soon as it opened.
- Fixed: the option is removed. Subtitle tracks inside a video (MKV / MP4) keep their own colours and formatting —
  libVLC 3 has no way to drop them; subtitle files (downloaded, added, next to a network video) are still cleaned.
- Safety net: if libVLC ever refuses the engine options again, the app starts anyway with the subtitle look left
  out, and writes why to the Logs — it no longer closes.

## Jump to time cut off sideways (reported 2026-11-21 17:53, screenshot)
- Sideways the box was taller than the screen: the pad's last row (⌫ 0 →) and the Jump / Cancel buttons were cut off,
  and the time sat off-centre. Now its own pop-up laid out for the screen: sideways the title, the time, the length
  and Cancel / Jump on the left and the digit pad on the right; upright one under the other. Keys shrink with the
  room so everything is always on screen. The other digit pads (song Jump to, sleep, minutes, port) shrink their keys
  sideways too.
- Sizes worked out from the screen's size (17:55), upright and sideways, on any resolution: the room left for the pad
  is split into 3 × 4 keys (width 44–96 dp, height 28–64 dp), the keys' text is ~42 % of a key, and the time's digits
  scale with the width (18–34 sp). Sideways the time side takes ~45 % of the width and the pad the rest, full height;
  upright the pad gets the height left under the title, time, length line and buttons. The other digit pads keep
  ~220 dp for their pop-up's title, field and buttons and share the rest the same way.

## Page titles on their own row (requested 2026-11-21 17:57)
- Every page header: the symbols on the first row (back, home, … on the left; the page's own buttons and the gear /
  red ✕ on the right), the page title (and the line under it) on its own row below, full width, up to two lines —
  never squeezed between buttons. All pages with the common header (Settings and its pages, Library pages, folders,
  queue, playlists, alarm pages …), the setup wizard (buttons, then "Setup · N of M" and the page title), the Help
  guide and the Sound output sheet.
- Not changed: the video player full screen (and the players, whose title is in the page itself).
- Library and Playlists pages (17:59, screenshot: "Library" squeezed to one letter per line): their buttons on the
  first row (back, output, home, +, ▶ player, exit, ⋮, gear — fitting the width, shrunk evenly when they don't), the
  big title on its own row under them.
- Title on the first row (18:00), the whole app: every header shows the page title (and its line) on top, full width,
  and the buttons on the row under it — the common header, Library and Playlists, the wizard ("Setup · N of M" and the
  title, then ‹ Help Skip Next), the Help guide and the Sound output sheet.
- Only the title above the buttons (18:03): a page's small line (e.g. "Subtitles, decoding…", a folder's path,
  "Setup · N of M") moves under the button row.
- One fixed title size (18:04): every page title (common header, Library, Playlists, wizard, Help, Sound output) is
  the same size everywhere — 22 dp letters, bold — not changed by the Button size, the settings Text size or a page's
  own scaling (were 17–28 sp and scaled with those settings).
- "Page titles size" (18:05): main Settings page, under Text size — 60–180 % (default 100 % = 22 dp letters, Reset);
  every page title in the app follows it together (still the same size on every page).

## Upright video drawn small in its area (reported 2026-11-21 18:24, screenshot 1.67.0)
- The picture's place under the header was measured from the layout, so the video view started at 0 height; libVLC
  sized the picture for that first tiny view and didn't grow it after (a wide film showed at ~40 % width in the
  middle of a black area).
- Now the place is worked out directly (the video's Fit shape across the full width, at most 2/3 of the screen) so the
  view has its real size from the start, and libVLC is told again (twice, 0.1 s and 0.6 s after) whenever that size
  changes — when the video's shape becomes known or the phone turns.

# After 1.68.0
- **Video picture small at load (upright)**: the picture now gets the right size when a video opens. Before, it was only right after you cycled the format button. Once the picture and the video size are known, the player flips to another format and back, just like cycling the button. The size self-check does the same flip if the picture is still wrong after one re-apply.

## Sound check: two ways (requested 2026-11-21 20:34, "I don't like the music sound on the last 10 versions")
- **How it was checked**
  - Code review of the whole path: libVLC (16-bit) → tone → level → limiter → rate conversion → Android, plus ReplayGain, the scanner and the Loudness make-up gain. Every sound change since 1.55 was compared.
  - Measurement: the app's real sound engine was compiled on its own and fed test signals: a modern-master-like mix peaking at −0.3 dBFS, tones, and a 60 Hz + 7 kHz intermodulation test. Its exact output was analysed.
- **Fine as it was**
  - Neutral settings are bit-perfect: the output is exactly the input.
  - The ReplayGain scanner measures correctly (BS.1770: −20.00 LUFS for the −20.00 reference).
- **Fixed: rate conversion after an output switch**
  - When Bluetooth connects or the output changes mid-song, Android can reopen the output at another rate. The app's simple converter then added mirror tones only 12–21 dB under the treble at 12–16 kHz, a harsh, metallic top. It stayed that way for every following song of the same format.
  - Now there's a proper windowed-sinc converter: mirror tones are ≈ 100 dB under.
- **Fixed: limiter**
  - It lowered the level within a single sample right on each peak, a hard step at every kick drum. It now looks 1.4 ms ahead and glides down before the peak.
  - The harsh "crunch" it added is 14 dB lower.
  - Untouched sound still passes bit for bit.
- **Fixed: albums levelled song by song since 1.62**
  - The automatic folder ReplayGain stored track gain only. ReplayGain "Auto" plays a whole album in order with album gain, so it fell back to track gain: every song was pulled to the same loudness, quiet songs raised and loud ones lowered.
  - The folder scan now measures the folder as one album (track and album gain). Songs it measured before with track gain only are measured again, once, the next time their folder plays.
- **Fixed: libVLC's own ReplayGain switched off per song** whenever the app applies ReplayGain itself, so it can never be applied twice.

## Queue ≡ handles away from the edge, hold to drag (requested 2026-11-21 21:00 / 21:04, layout B)
- Queue page and the Up next boxes (song player and video player): the ≡ moved from the left edge to the right side of the row, just before the length. The order number is now first.
- The ≡ starts a drag only after the finger rests on it for 0.2 s. A swipe that moves before then scrolls the list, so scrolling over the handles no longer moves rows. Then drag as before: one place per half row.

## Search on YouTube for videos (requested 2026-11-21 21:04, old TV series)
- **Long-press menu of every video** ("Search on YouTube"): the video Up next box, the Queue page and the folder / library lists.
- **Long press on the playing video's title** (under the picture upright, in the top bar sideways) opens the Video details pop-up.
- **"YouTube" button in the details pop-ups of videos:** Video details and the file Details.
- **What is searched:** the video's name, tidied up. Dots and underscores become spaces; release tags (720p, x264, WEB-DL, DVDRip …) and [groups] are dropped; an episode code is kept as S02E05 (e.g. "The.Office.S02E05.720p.HDTV.x264-GRP" → "The Office S02E05"). It opens in the YouTube app when installed, else the browser.

## Subtitle / sound operations go straight back to the video (requested 2026-11-21 21:06)
- Done on subtitle Sync or Sync sound (sideways and upright) closes to the video; it used to stop on "Audio & subtitles" first.
- A subtitle file picked with "From file" (now the in-app folder browser, see below) is loaded, put on, and the panel closes.
- Picture colour's back arrow goes to the video (it's opened from Hue/Sat, there's no step before it).
- Kept as steps, for going back and forth (21:09):
  - The back arrow from Download subtitles still goes to Audio & subtitles, and from there to the video.
  - Choosing tracks in Audio & subtitles keeps the panel open, so tracks can be tried one after another. Subs/Change still closes on a pick.

## Settings pages opened from a player go back to the player (requested 2026-11-21 21:08)
- **Which pages:** a settings page opened straight from a player — the video ⚙, Subs/Format and Aa Style, the song / radio ⚙, a long press on the visualisation.
- **What changed:** swiping right or pulling down at the top now goes back to that player. It used to stop on the main Settings page first. Back and the red ✕ already went to the player.
- **Checked, already direct:** the song / radio player's menus and pop-ups (sleep timer, Jump to, speed, song menu, Play next pick) close straight to the player.
- **Left as it is:** the Sound output sheet stays open after a device is picked. It also holds that device's volume, preamp and balance.

## Subtitles found in subfolders and season archives (requested 2026-11-21 21:11 / 21:16)
- When a video opens, its folder and the folders one level under it are checked for subtitles (.srt, .ass, .ssa, .vtt, .sub). This covers subtitles in a subfolder that can't be browsed by hand.
- **Only files that clearly belong to the playing video are offered:**
  - a file named like the video (its name starts with the video's name);
  - a file with the same episode code (S02E05, 2x05), with the same series name or none ("S02E05.srt");
  - any subtitle file in a subfolder named after the video;
  - any subtitle file in a subtitle folder (Subs, Subtitles, Sub, Subtitulos, Sottotitoli, Untertitel, Legendas, Sous-titres, Subtitrari) — only when the video's folder holds just this one video (a film folder).
- **Left out:** in a folder with many videos (a season), bulk files like "2_English.srt" or another episode's file are not offered.
- **Season archives:** a .zip whose name has the video's season ("Show.S02.Subs.zip", "Show Season 2.zip") or this episode ("Show.S02E05.zip") is opened, in the video's folder or one level down. Only the entries for this episode are taken. (Only zip; .rar / .7z can't be opened.)
- **Limits:** at most 12 subfolders, 24 files of 500 KB each, archives up to 20 MB.
- **Where:** network videos (SMB / web) and phone videos.
  - On the phone, libVLC already loads files containing the video's name next to it and in Subs / Subtitles; those aren't added twice.
- **How they're used:**
  - They're copied into the app, colour codes taken out, and added as choices in the subtitle pop-up and Subs/Change.
  - They aren't switched on by themselves; the same-name file next to the video still is.
  - The pop-up waits up to 12 s for subtitles, and subtitles arriving later appear in it while it's open.

## Subtitle file from the movie's folder, browsed in the app (requested 2026-11-21 21:17)
- "From file" (Subs/Sync → Audio & subtitles) and a new "📂 Browse the video's folder…" at the bottom of the Subs/Change pop-up open the app's own browser. Android's file picker is no longer used there.
- **Where it starts:** the movie's own folder (network: SMB / web; phone: the file's folder).
- **Moving around:** a tap on a folder goes in. A clear "⬆ Up one level · <folder>" row at the top goes up from the movie's folder and further (21:20): on the network as far as the share itself (not only the location's saved path), on the phone as far as the top of its storage. Inside an archive the same row reads "⬆ Back to <folder>".
- **What it lists:** folders, subtitle files (.srt .ass .ssa .vtt .sub) and .zip archives. An archive opens to the subtitles inside it.
- **Matching first:** files that belong to the video (its name or episode code) come first after the folders, in the accent colour.
- **Picking a file:** it's loaded (colour codes taken out), put on, and saved silently as this video's subtitles. "Subtitles on: …" shows briefly, and it goes back to the video. Cancel goes back to where it was opened from.
- A phone video without a real file path says the folder can't be read from the app.

# After 1.69.0

## Upright video "dancing" between two formats; picture small upright (reported 2026-11-21 21:39)
- **1.69.0 dancing:** the size check flipped to another format and back while the picture was still wrong, with no limit, so the picture kept jumping between two sizes. That flipping is removed. The check is back to its plain re-apply (at most 6 tries).
- **Real cause of the small picture upright:** libVLC's own sizing assumes the video fills the screen. With the phone upright and the video area wider than tall (a wide film in the upper part), it swaps the area's width and height before fitting the picture. A 1080 × 600 area got a picture made for 600 × 1080, drawn small in the middle. Sideways nothing is swapped, which is why turning the phone fixed it.
- **Fixed:** the video view now tells libVLC an orientation that follows the view's own shape (wider than tall → landscape, taller → portrait). That's the case libVLC handles right, so the picture is sized right upright in every format, from the start.

## Treble: a real treble control (reported 2026-11-21 21:45 / 21:46: "too mild, almost none"; "raise sensibly at least until 12 kHz")
- **Why it was mild:** the old Treble only acted on the top bands, from 8 kHz up and at full strength only near 14–16 kHz, where music has little energy and hearing is least sensitive. The 2–8 kHz range, which is what sounds brighter, wasn't touched.
- **Now (app's own sound output):** Treble is one high-shelf filter in the sound engine, like an amplifier's treble knob, with its corner at 4 kHz.
  - The rise is smooth from about 2 kHz and keeps climbing to 12 kHz, then holds. Mids and bass are untouched.
  - At the slider's end (+5): 1 kHz +0.5 dB, 2 kHz +1.8, 4 kHz +5, 8 kHz +8.4, 12 kHz +9.5, 16 kHz +10 (measured on the engine). −5 is the exact mirror. Each step is 2 dB at the top.
  - It glides when moved, like the other tone controls. Loudness keeps its ten bands.
  - Treble no longer moves the Preamp, since the mids' level doesn't change.
- **libVLC's own output** (fallback) keeps the previous band treble.

## Treble band: parametric settings box (requested 2026-11-21 21:50 / 21:51, mock-up approved, helper yes)
- **Where:** Settings → Audio, new section "Treble band": the one filter the players' Treble slider drives.
  - Double tap the Treble slider in the song / radio player to open it, scrolled there. Back returns to the player. A double tap doesn't change the slider's value, and it also works while the sliders are locked.
- **The curve** is drawn from the values set: solid for Treble +5, dashed for −5, with a dot at the frequency. Dragging on the curve sets the frequency.
- **The settings:**
  - Shelf / Peak: Shelf raises or lowers everything above the frequency, like an amplifier's treble knob. Peak raises or lowers one bell band around it.
  - Frequency: 1000–16000 Hz. Type it with the app's digit pad, slide it (log scale), or drag on the curve.
  - Width: the shelf's slope (0.3–1.0, smaller = gentler) or the peak's Q (0.3–4, smaller = wider band).
  - At slider end (±5): ±4 to ±15 dB.
  - Reset: Shelf, 4000 Hz, slope 0.6, ±10 dB (the 21:45 treble).
- **Scope:** one setting for all songs and stations; each song's own Treble value works on top. It applies at once. Saved with the settings and in export / import.
- **Helper:** hold the section for its text.
- **Output:** app's own sound output only (libVLC's output keeps the plain treble).
- **Flatten at volume** (fourth value, requested 22:03): the treble correction shrinks in proportion to the volume — all of it at volume 0, none at the volume set.
  - Range Off (0) … 200 %, in 10 % steps. For example 150 %: two thirds left at 50 % volume, a third at 100 %.
  - "Volume" is the phone's media volume; on an output Android isn't routing to, it's times the app's own volume (which can go above 100 %).
  - It follows volume changes at once.
  - The box draws a third, white curve: Treble +5 as it is at the volume now. The line under the slider says how much is left ("Now at 60 %: 60 % of the correction").
  - Reset sets it Off.

## Hiss against foobar2000 on the same FLAC: rate conversion (reported 2026-11-21 22:10–22:12, same phone, all controls at 0)
- **Rechecked (22:19):** Android's AAudio opens a stream at exactly the rate asked for (the file's), or fails. So for a normal 44.1 kHz FLAC no conversion happens in libVLC or the app; Android converts, as it does for foobar2000. The case below applies only when the output refuses the file's rate (fallback to 48 kHz), in Bluetooth quality mode (output at the link's rate), or after an output change. It's probably not the cause of the hiss heard; a sound check on the phone is proposed.
- **What happened in those cases:** the app asked libVLC to convert. libVLC never picks its good converters (soxr, speex) by itself; their priority is 0, checked in VLC 3.0's source. On Android it used its old "bandlimited" or "ugly" converter, which adds aliasing in the highs, heard as a fine hiss and a less clear sound. foobar2000 converts with a proper resampler.
- **Fixed:**
  - libVLC now always sends the file's own rate, and the app converts it in its sound engine with the windowed-sinc converter. Measured with a 44.1 kHz file on a 48 kHz output, at 1, 10 and 16 kHz: aliasing and noise ≈ 90 dB under the music, which is the 16-bit floor of the file itself.
  - Anything libVLC still converts (its own output, the fallback) uses soxr, as VLC's own Android app does. The engine still starts if soxr were missing.
- **Applies to everything played (22:32):** songs, video sound and online radio all go through the same sound engine and the same rate setup; libVLC's own output (fallback) uses soxr.
- **Checked and fine:** time-stretch at normal speed passes the sound through untouched (VLC's source); the app's processing at neutral is bit-perfect; the visualisation never touches the sound.

## Sound check (requested 2026-11-21 22:28)
- **Where:** Settings → Logs → "Sound check" → Start, while a song, a video or a radio station plays (22:32). For live radio, decoding isn't compared, since a live stream can't be read twice; the engine and the output are measured. It takes about 15 s and shows a report in the shared details style (copy / share). Text helper on a hold.
- **What it does:** it measures, on the phone itself, what happens to the song playing.
  - It captures 10 s of what libVLC hands the app's sound engine, and of what the engine writes to Android (a capture tap in the engine; nothing is changed).
  - It decodes the same passage of the file a second, independent way, with Android's own decoder (phone, SMB and web files).
- **Decoding (libVLC vs Android):**
  - the file's rate, channels and format;
  - the passage lined up and compared sample by sample: identical, identical except ±1 rounding, or different (how much, how often, level under the music);
  - whether libVLC converted the rate before the engine;
  - whether the file has more than 16 bits (libVLC hands 16-bit to the app's output).
- **App's sound engine:**
  - the digital level left / right (ReplayGain, preamps, balance, app and libVLC volume);
  - whether tone and treble are on, and how often the limiter acted;
  - rate conversion (none, or in the app from → to);
  - out vs in: bit-identical (1.4 ms later), only a level change, or more.
- **Output:**
  - the output and the stream to Android (rate, 32-bit float, AAudio with no audio session);
  - the Bluetooth codec and link rate, Bluetooth quality mode on / off, whether Android converts to the link's rate;
  - the phone volume, and a note on per-app phone sound effects.

# After 1.70.0

## ReplayGain scan didn't write tags to an album (reported 2026-11-21 22:49)
- **Found:** a scan that writes to the files decided "already tagged" from values the app keeps itself, such as the automatic folder scan's (since 1.70 these include album gain). So an album played once, then scanned to write tags, could be passed over.
- **Fixed:** scans that write to the files now check only the files' own tags.
- **The real case (22:51, NAS album, the automatic scan):** the automatic folder ReplayGain kept its values in the app and never wrote the files (as built at 12:01).
- **Now (22:53 / 22:54):** the automatic scan writes ReplayGain per song (track gain) into the files' tags, on the NAS and on the phone.
  - Album gain is left to the manual "ReplayGain scan…" (the user saves album ReplayGain himself). The 1.70 change to album gain is reverted.
  - The song playing gets its tags 1.5 s after the player moves on or stops (a file can't be changed while it plays).
  - Phone files (22:55 / 22:57): written into the music folders the app has write access to, given per folder as a person understands it, not "all files".
    - The first time a phone folder gets ReplayGain, the app asks: "Write ReplayGain into \"Music\"?". It explains that the app gets that music folder and its subfolders only (not mails, photos, messages…).
    - "Choose folder" opens Android's own folder picker on it ("Use this folder" → "Allow"). From then on every song in it gets its tags with no further question.
    - "Not now" isn't asked again (a scan started from a menu asks once more). The automatic scan never waits for the answer; until access is given, those songs keep their values in the app.
    - Settings → Audio → ReplayGain → "Music folders with write access" lists the folders, each with Remove, plus "+ Add a music folder…". Helper text on a hold.
    - A read-only NAS share keeps the values in the app.
- **Used live on the song playing (22:59 / 23:00):**
  - **Why it stopped:** the value was handed to the player only after the whole folder had been measured. With 1.70's album gain, the automatic scan had to finish the whole album over the NAS first (minutes), so the change never showed while the song played.
  - **Now:** the song playing is measured first (and downloaded first from the NAS), and its track value is used the moment it's measured.
  - It doesn't depend on writing the file: written now, after the song, or not at all, the player uses the value at once.
  - Songs the automatic scan measured before, with values only in the app, are measured again once and written.
  - The setting's line and helper say so.

# After 1.71.0

## Treble band box fixes (screenshot 2026-11-21 23:31)
- **Frequency field:** the digit pad opened inside a narrow box beside "Frequency" and was cut off (only two of its three columns: 3, 6, 9 and → missing). The field is now under its label, across the full width, so the pad shows whole.
- **Typing a frequency:** only a value of 1000–16000 Hz was taken, so the first digit was refused and the next ones were added to the old 4000. What you type is now kept as typed and applied as soon as it is a frequency in range.
- **Curve labels:** 100 / 1k / 4k / 12k were cut off at the bottom of the curve. They're measured now and sit fully inside the box; the curves keep above them, and the box is a little taller.

## Log pages: every button checked (reported 2026-11-21 23:38, "share not working, I want a selection")
- **Share (each log page):**
  - It didn't work: the whole log went inside the share message, and a long log is over Android's size limit, so nothing happened. It also ignored "Errors only".
  - Now a selection opens first: "All entries (N)" or "Errors only (M)", with the page's current filter chosen. "Share…" then opens Android's app picker. The log goes as a .txt file ("generated by vlc interface …" first line, time in the file name); short logs also go as the message text.
- **All errors / Indexing pages:** they had no buttons. Now they have Share (Indexing with the same selection; All errors straight to the picker) and Save to NAS.
- **Save to NAS:** it saved, but the window closed at once and its "Saved" line with it, so it looked like nothing happened. Now a short note says "Saved to NAS: <file>". It saves what the page shows (Errors only followed).
- **Empty log:** worked. Its question said "Only this server's log is cleared" on every log; now "Only this log is cleared."
- **Errors only:** worked, unchanged.

## Upright video still drawn small (screenshot 2026-11-21 23:42, 1.71.0 — "fix it final")
- **Why 1.70's fix didn't take effect:** libVLC creates its video surfaces with the layout inflater, and the wrapper handed out the activity's own inflater. So the surfaces were made with the activity's context (portrait), and the shape-based orientation was never seen. The picture was still sized for a swapped area (608 × 342 in a 1080-wide place).
- **Fixed:** the wrapper now gives its own inflater, so every view libVLC makes inside the video view reads the orientation that follows the view's shape.
- **Backstop:** if the picture is still smaller than its format calls for in both directions after two re-applies, the app gives the surfaces that size itself, centred, and their frame the whole video view. Only that "drawn small" case is touched (Fill, Crop and the colour-filter display path are left alone). libVLC re-sizes only when its frame changes, so nothing jumps back and forth.

# After 1.72.0

## 1.72.0 crashed at start (reported 2026-11-21 23:48)
- **The two 1.72 changes that can run as the app opens are removed,** so the start is the same as 1.71's (which started fine):
  - The file-sharing component added to the manifest for log sharing. It checked out correct in the built APK, but it was the only new piece Android loads at start. Logs are now shared by saving the .txt into Download/vlc_interface (like "Collect error logs") and sharing that file; the selection and the app picker stay the same.
  - The layout inflater handed to libVLC's video view. The upright picture size is made right by the size check's backstop instead, which stays.

# After 1.73.0

## The real start-up crash (from the error pack of 2026-11-22 00:53)
- **Trace:** "Unable to create application … lateinit property output has not been initialized" in App.getOutput ← volumeNowPct ← trebleFlatten ← currentToneGains ← applySoundChain.
- **Cause:** "Flatten at volume" (Treble band, since 1.70). Once it was set, the treble calculation asked for the output volume while the app was still starting, before the output router existed, so every start crashed (1.72, 1.73, and 1.70 / 1.71 alike). Going back to 1.71 worked only because the downgrade needed an uninstall, which wiped the settings.
- **Fixed:** the volume is read safely at any point of the start (no output router yet → the phone volume alone), and the flattening can never take the app down (on any error: the whole correction).
- **The 1.73 guesses** (file-sharing component, video view inflater) were not the cause. The inflater for libVLC's video view is put back (upright picture size); logs stay shared from Download/vlc_interface.
- **"Not responding" at 00:46 (same pack), fixed (06:41):**
  - Letting go of the Hue/Sat slider reopens the video at the same spot to apply the colour. The old video was closed on the screen's thread: libVLC's setMedia waits for it, and a network video stuck mid-read kept that thread waiting over 10 s, so Android reported the app as not responding.
  - Now every reopen at the same spot (picture colour, decoder, subtitle format, picture check) first closes the old video on its own thread. The reopen follows when that's done, with nothing left to wait for, and the screen stays responsive meanwhile.
  - A newer reopen, or another video chosen meanwhile, drops the pending one. The stop isn't taken for the end of the video.

## Clock: time zone and temperature now > in 6 hours under the city (requested 2026-11-22 06:44 / 06:47)
- **On the clock face:** the line under the city's short name changes every 5 s between the time zone (UTC+1) and the temperature at the city now → 6 hours later, with the user's own ">" sign (15°>18°, no letters).
  - The block keeps the width of the longer text, so it doesn't move.
  - Until the temperatures are known, it shows the time zone.
- **Settings → Alarm clock → Location → "Under the city":** Both (default, alternating) / Time zone / Temperatures. Text helper.
- **Temperatures:** the current temperature and the hourly forecast 6 hours ahead (the city's own hours), from the same weather service as the icon, refreshed with it. Weather kept from before is fetched again once to get them.

# After 1.74.0

- **"Not responding" when picking a subtitle while the video was still opening (07:01):** the tap waited on libVLC, which was busy opening the file from the network. Subtitle and audio track picks, subtitle files added, the kept per-video tracks put back, and the subtitle/audio sync offsets now go to libVLC from their own thread. The choice shows at once; the screen never waits.

## Small notice when the app crashed (requested 2026-11-22 07:08)
- A one-line notification: "vlc interface crashed · check error log" (or "… stopped responding · check error log"). It's silent: no sound, vibration or pop-up, just the small icon and the line in the notification shade.
- **App crashes:** posted the moment the crash happens.
- **Crashes in the sound / video code and "not responding":** the app can't catch these, so the notice is posted at the next start, from Android's record of why the app ended.
- A tap opens Settings → Logs (where "Collect error logs" is). Always the same single notice, replaced, never piled up.
- Its own channel, "App problems", in the app's notification settings.

## Search in Settings (requested 2026-11-22 07:19, mock-up shown)
- **Where:** a "Search settings" bar at the top of the main Settings page (the app's usual search bar: count and ✕).
- **What it finds:** every settings page (the main page, Audio, Playback & gestures, Video, Radio, Look, Library & files, Network & NAS, VPN, Alarm clock, Clock aspect, Visualisation, Export / import, Logs, Find media folders), their sections and each setting by its name, its grey line, its page and section, or words of its explanation. Every typed word must match; accents and capitals don't matter.
- **Results:** the setting's name with the typed words in the accent colour, "Page › Section" under it, its grey line; "Found in its explanation" when only the explanation matched. Best matches first (name starts with the word, then name, then page / section, then explanation).
- **Every result is a link (07:20):** a tap opens its page scrolled to that setting, lit in the accent colour for 2 s. Settings that are only a title line open at their section, lit the same way.
  - Only what a page can scroll to is offered. Parts shown only at times are left out (Alarm health, found folders, dialogs). With the alarm system off, only the clock's settings of the Alarm clock page are offered.
  - Should a setting still not be on its page when opened (hidden by another setting), the page opens at its section, or says it isn't shown right now and drops it from the results for this session.
- **Back** from a result returns to the search with the same words and results. ✕ clears it.
- The players' shortcuts (Subs/Format → Subtitle format, double tap on Treble → Treble band) use the same way of opening a page at a place.
- **Kept up to date:** the list of settings is rebuilt from the settings pages at every build.
- **Search history (07:26):** under the search bar, the last 6 searches as small buttons, newest first, kept across app restarts. A search is added when one of its results is opened. A tap on a button searches it again (the button is lit while shown); its ✕ removes it from the history.

## Clock temperature "now" measured, not modelled (reported 2026-11-22 07:28, 2° off AccuWeather for Málaga)
- **Why it differed:** the temperature now came from Open-Meteo's forecast models, a calculated value for a grid square around the city. AccuWeather corrects its value with real station readings (for Málaga, the airport).
- **Now:** the temperature now is the one measured at the nearest airport weather station within 35 km (its official half-hourly report, METAR, from aviationweather.gov; free, no account), if reported in the last 2 hours. No station near the city: the forecast's value, as before.
- The temperature in 6 hours and the weather icon stay from Open-Meteo's forecast.
- Weather refreshed every 15 min (was 30) so the measured value stays current. Helpers updated.

## Interrupted indexing kept and resumed (requested 2026-11-22 07:36)
- **Before:** indexing a NAS folder that stopped part-way (background work paused, VPN on, battery 15 % or less, the NAS or network gone, the app closed) kept nothing of that run. It started again from the top, and after a stop for low battery or the app closing it didn't start again at all.
- **Now:** every folder read during a run is kept as it goes (saved every 10 s and when it stops), across app restarts.
  - The songs gathered so far are found by searches at once. A folder indexed before keeps its whole old index for searches until the new run ends.
  - A subfolder that can't be read while the server has stopped answering ends the run (kept, to resume). One that can't be read while the server answers is left out, as before.
- **Resumed by itself, no question:** at app start, when background work is resumed, when the VPN goes off, and every 5 minutes while one is waiting. That covers the battery back above 15 % and the NAS answering again. A server that doesn't answer is skipped quietly until the next check.
  - Only the folders not read yet are read; the Indexing log says "resumed at N songs (M folders already done)".
- **Started by hand** (🔍 Index on the folder, ↻ Rescan, + Folder, pinning a folder) on a folder whose indexing was interrupted: a question, "Resume indexing?", with when it stopped and how many songs are kept. **Resume** reads only what's left; **Start over** reads everything again (tags come from the cache). Tap outside: nothing is started. A folder being indexed right now isn't asked about.
- The folder's button shows "🔍 Resume" while an interrupted run is waiting.
- The Indexing log notes each stop with the songs kept ("stopped at N songs — kept, it resumes from there").

## ReplayGain: write access asked while playing (requested 2026-11-22 07:40)
- Besides the first scan (a scan from a menu waits for the answer; the automatic scan asks without waiting), the write-access question now also comes when a phone song starts playing and its music folder has no write access yet, so ReplayGain from that listening session can go into the files' tags.
- Once per music folder while the app runs; the song plays on meanwhile. "Not now" isn't asked again until the app restarts (a scan from a menu still asks once more). A folder already granted is never asked.
- Only while "Automatic ReplayGain for folders" is on (that's what writes ReplayGain during playback).
- **"No" is an answer (07:41):** the question's "Not now" is now "No", and it's kept for good: that folder is never asked again, by scans (also from a menu) or while playing, also after restarting the app. Access can still be given by hand under Settings → Audio → ReplayGain → "Music folders with write access" → "+ Add a music folder…", which clears the "No". Backing out of Android's folder picker without choosing only skips the folder until the app restarts. The question's text and the setting's helper say so.
- **Buttons: Yes · No · Choose location (07:43).** Yes: Android's folder picker opens on the suggested music folder. Choose location: the picker opens at the top of the phone's storage, to pick another folder (e.g. one holding all the music). No: kept for good, as above. On a narrow screen the buttons wrap onto two lines.
- **Choose location (07:44 / 07:45):** opens the app's own chooser instead of Android's picker at the storage top:
  - **The list:** the phone's music folders not yet approved for writing (07:45: approved ones and folders inside them are left out), with how many songs each holds (subfolders included). It shows the top folders (Music, Download/…, the SD card's) and the folders around the song asked about, the suggested one in the accent colour.
  - **Browse the phone's music folders…:** the app's own browser, only through folders that hold music, with song counts; "⬆ Up one level" / "Back to the list"; "✓ Use this folder (N songs)" on the folder shown.
  - Picking a folder opens Android's own picker right on it, where it's approved ("Use this folder", "Allow"); Android grants write access only through that step. Back returns to the question.
  - Storage roots and the Download folder itself aren't offered (Android's picker refuses them); folders inside them are.

## "Both" → "All" on every choice (requested 2026-11-22 07:46 / 07:47)
- **Found:** Look → "Order of the player rows" showed Songs / Radio / Video / Both, where "Both" still meant only songs + radio from before the Video choice was added.
- **Now "All" everywhere a choice covers every option, even with two (07:47):** Look → order of the player rows (Songs / Radio / Video / All), hiding while scrolling (Clock / Picture / All), switch colour (On / Off / All), accent colour (Files / Radio / All); Visualisation → instead of album pictures (Off / Songs / Radio / All); Alarm clock → Under the city (All / Time zone / Temperatures); the Songs list import question (All / Playlist / Add folders to library). Helpers and grey lines say "All".
- **Order of the player rows → All now includes Video:** the song order goes to the radio player as before, and the video player's matching rows (Title, Play buttons, Up next) take the same order among themselves; its other rows (Subs, Hue/Sat…, Browse, Format) keep their places. A line under the choice says so. Reset order resets all three.
- The saved choices keep working (only the names changed).

## Video player's Browse: every place, every level, subtitles too (requested 2026-11-22 08:02 / 08:03)
- **📂 Browse** (video player, upright and sideways, and "Browse files to add" in the queue) opens the playing video's own folder — on the phone, the NAS or an Internet location — showing videos and subtitle files (and its folders), whatever the Libraries' Audio / Video switch is on.
- **Up one level** at the top of every folder page: on the phone as far as the top of the storage (Phone / SD card), on a network location past its saved path up to the server itself (its shares) or the site's top.
- **Places** under it, a sideways row: 📱 Phone, 💾 SD card (when there is one) and every saved LAN 🏠 and Internet 🌐 location. Locations are checked when the page opens: dim while checking, hidden when they don't answer (VPN routing followed).
- **Phone folders now list their subfolders** (any folder holding songs or videos), so the phone can be walked down and up like the NAS.
- **Videos:** tap plays; a long press opens the usual file menu (Play now, Play next, Add to queue, Add to playlist, Details, Search on YouTube…). Folders: the folder menu (Play all, Add all to queue / playlist, Details…).
- **Subtitle files** (.srt .ass .ssa .vtt .sub, with a CC mark): a tap loads it into the video playing (colour codes taken out), saves it silently as this video's subtitles, and goes straight back to the video ("Subtitles on: …"). Phone folders list the subtitle files Android lets the app see.
- The same Up and Places rows are on every folder page of the Library (phone and network), without the subtitle files there.
- **Season archives (08:06):** zips named for a season (Show.S02.Subs.zip, "Season 2.zip", Temporada / Staffel / Saison / Stagione 2…) are listed too, marked ZIP with "Season N subtitles archive"; the playing video's season first. A tap opens it: its subtitles in a list, this episode's first in the accent colour; a tap on one puts it on the video, saves it for this video and goes back to the video. Archives up to 20 MB.

## Indexing automatic for the home network; ReplayGain goes first (requested 2026-11-22 08:09)
- **Automatic:** every pinned folder of a home-network (LAN) location that isn't indexed yet, or whose indexing was interrupted, is indexed by itself as soon as everything allows it: the server answers, background work isn't paused, the VPN is off, the battery is above 15 %, and no ReplayGain scan is running. Checked at app start, when background work is resumed, when the VPN goes off, when a ReplayGain scan ends, and every 5 minutes.
- **Phone songs** need no indexing: Android keeps their list, always searchable.
- **Internet locations** are indexed when asked (pin, 🔍 Index, ↻ Rescan), so mobile data isn't used by itself; their interrupted runs still resume by themselves.
- **ReplayGain has priority:** when a ReplayGain scan starts or is waiting (from a menu, the automatic folder scan, the player), the indexing running pauses at once — what it gathered is kept — and indexing asked meanwhile waits. 5 s after the last scan is done (nothing more queued), indexing resumes by itself from where it stopped. Both are noted in the Indexing log ("Indexing paused: ReplayGain scan running" / "Indexing resumed: ReplayGain scan done").
- **Index button label (08:11):** on the LAN (and Internet) locations' folder rows the button always reads "🔍 Index" (no more "Indexed" / "Resume"); its colour shows the state — accent: indexed (or an interrupted run kept), grey: not indexed yet; a spinner while indexing.

## Video files indexed too (requested 2026-11-22 08:13)
- Indexing of pinned network folders now also keeps the video files (.mkv, .mp4, .avi …), with the very same logic as the songs: same pins and 🔍 Index buttons, automatic for the home network, interrupted runs kept and resumed (asked when started by hand), paused for ReplayGain and resumed after. Videos need no tag reading, so they add little time.
- The song searches (Songs list, Jump to, Play next) stay songs only; the index keeps the videos apart for video searches. The Indexing log says "Indexed <folder>: N songs, M videos"; progress and the resume question count files.
- **Videos searchable, in two places (answered 08:13: Both):**
  - **Library → Videos:** with the Audio / Video switch on Video, the Songs tab becomes "Videos" (the switch now shows on that tab too): every video on the phone (the Library's places) and in the indexed network folders whose server answers now, A–Z, with a search (title, series or file name, 2 letters or more). Each row: name, its folder, Phone or the location's name, length. Tap plays it; long press opens the usual file menu (Play next, Add to queue, Add to playlist, Details, Search on YouTube…).
  - **Video player → "🔎 Find"** (next to 📂 Browse, upright and sideways): the "Find a video" search — the queue's videos and the same videos as above. A tap plays it (from its place when already in the queue, else right after the current video); long press: its menu.

## Indexing settings (requested 2026-11-22 08:19)
- **Settings → Library & files → new section "Indexing" → "Index again":** Never / Every N days (default 4; days typed with the app's digit pad, 1–365, Reset) / When a new file appears. A line under it says what the choice does. Saved with the settings and in export / import; found by the Settings search; long press for its helper.
  - **Never:** a pinned folder is indexed the first time, then only when you tap 🔍 Index or ↻ Rescan.
  - **Every N days:** each pinned home-network folder is indexed again by itself N days after its last indexing (checked with the other automatic indexing; folders indexed before this version count from now).
  - **When a new file appears:** when a network folder is opened in the app and holds a song or video that isn't in the index, that folder (with its subfolders) is indexed again and merged into its pin's index.
- **A file played that isn't indexed yet:** its folder (with subfolders) is indexed at once in the background, whatever the setting — merged into the pinned folder above it, or kept on its own when it isn't under a pin, so it's found by searches afterwards. Once per folder while the app runs.
- **Transparent:** indexing runs on its own pool of 6 background threads at low priority (below the player and the screen), several folders and files at once; it still waits for paused background work, the VPN, low battery and ReplayGain scans (the folder asked for is done right after).

## File associations (requested 2026-11-22 08:24 / 08:25, helpers yes)
- **Settings → new page "File associations"** (in the settings links, its order set in Look), in the app's usual format (sections, switches with the grey line, long-press explanations, helpers on a change when Helpers are on). Web links (http / https) aren't managed here and keep working as before.
- **Types, each with its own switch (registered = Android offers the app for it):**
  - Audio files: MP3 · FLAC · AAC / M4A / ALAC · Ogg / Opus · WAV / AIFF · WMA · APE / WavPack / DSD · Matroska audio · MIDI / AMR / other.
  - Video files: MP4 / MOV · MKV · AVI · WebM · TS / M2TS · MPEG / VOB · WMV / ASF · FLV · 3GP · Ogg video.
  - Radio playlists: PLS · M3U / M3U8 · XSPF (files opened from other apps).
  - Radio links: icy:// · mms:// / mmsh:// · rtsp:// · rtmp:// (new: mms / rtsp / rtmp links open in the radio player).
  - Each row's line says who opens the type now: "Main app ✓", "Android asks which app each time", "main app now: <app>", or "Not offered".
- **"Make it the main app for …"** under each registered type that isn't the main one: Android doesn't let apps make themselves the main app, so the steps it allows are shown and checked:
  - another app is the main one → "Open <app>'s settings" (→ Open by default → Clear defaults), then
  - "Open a … file / link": a real file of that type from the phone (or a test link) opens through Android's list — choose vlc interface → "Always". The app only confirms ("vlc interface opens MP3 now (main app ✓)"), plays nothing, and returns to the page, which shows the new state.
- **All types:** Register for every type · Deregister every type · Stop being the main app (every type opened by default goes back to Android's question; types stay registered).
- Technically: each type is its own entry of the app (an activity alias with that type's filter) switched on / off with Android's package manager; the old catch-all audio / video filter is replaced by these entries (all on by default, as before).
- Helpers: the page, every type, and each action (register / deregister one or all, stop being the main app).
- **Any audio / video kept for compatibility (08:28):** two more switches, "Any other audio" (last of Audio files) and "Any other video" (last of Video files), on by default — the app is still offered for every audio / video type, also rare ones not listed. While one is on, a listed type of its kind switched off says "Switched off, but still offered through \"Any other …\""; switch both off to take the app away from that type completely. Helpers for both.
- **On uninstall (08:30):** nothing is left behind — Android itself removes every association with the app's package (the per-type entries, their on / off state, and every "Always" choice for the app), and those types go back to the other apps or to Android's question. An update keeps them as set. Said in the page's helper.

## Export / import brought up to date (requested 2026-11-22 08:32)
- **Checked:** every setting (115) and every alarm / clock value was already in the setup file. What was missing were the things kept outside it.
- **Now exported and imported, each with its category:**
  - Settings: the choices left on the pages (Songs / Radio / All …), the Settings search history, the folders answered "No" for ReplayGain write access, the album pictures you rejected (plus every new setting: treble band, indexing, "Under the city", …).
  - VPN: the extra subnets and the servers ignored for the VPN.
  - Radio favourites: also the songs saved from the radio.
  - Resume positions: also what each player played last.
  - **New category "Per-video choices"**: per video file — format, decoder, deinterlacing, audio / subtitle tracks, colours, audio sync per sound device.
  - **New category "ReplayGain values kept in the app"**: the values measured but not written into files, and when each network song was measured.
  - **New category "File associations"**: which types are switched on (being the main app stays Android's choice on each phone).
- Replace: those parts are replaced; merge: mine kept, new entries added. An older setup file imports as before; whatever it doesn't have keeps this phone's current value (new settings stay at their current / default values).
- Parts the app reads when it starts: after the import a question offers "Restart now" (or Later: they apply next time).
- Setup files are now format 2.
- **Never forgotten again:** the build checks that every place the app stores data is classified (exported with a category, or this phone only: caches, logs, indexes, battery / crash notes, weather), and fails if something new isn't — so export / import always follows the app.

# After 1.78.0

## Indexing didn't start after the update (reported 2026-11-22 08:50)
- **Cause:** the folders indexed before 1.78 already had an index (songs only). 1.78 only started folders with no index or an interrupted one, and "Every 4 days" counted the old indexes from the update — so nothing ran, and their videos were never added.
- **Fixed:** each index now records what it holds (songs and videos). An index made by an older version is indexed again once by itself — whatever "Index again" is set to — and the Indexing log says "(videos added)".
- **Every automatic start is now in the Indexing log**, with each folder and why ("new", "resumed", "videos added", "every N days"); and when it can't start, why it waits, once per reason: the server doesn't answer, battery 15 % or less, background work paused, the VPN on, or a ReplayGain scan running. It starts by itself when that changes.

# After 1.79.0

## Another file's error shown under the playing song (screenshot 2026-11-22 08:57)
- "VLC is unable to open the MRL 'smb://…/BLACK SABBATH Discography (Rema…'" showed in red under "Waterfall" (ELO). That file wasn't being played: the automatic indexing (running after the 1.79 update) was reading it in the background, and libVLC reports every file it can't open through the same message, which the player showed as its own error.
- Now a libVLC message naming another file than the one playing goes to the Indexing log ("Could not open (background read): <file>", with its full path) instead of the player; messages about the song playing still show under it as before.

## "Jump to" on the song player's position bar (reported 2026-11-22 09:01)
- **Tap:** goes straight to that place in the song (09:02). **Slide:** the bubble shows the time, the song jumps there when the finger is lifted. **Long press (without sliding):** opens "Jump to" (minutes : seconds) — before, a long press was taken as a slide and the window never came.
- **Video player too (09:03):** on the video's position bar a tap goes straight to that place, a slide shows the time in the bubble and jumps on release, and a long press without sliding opens "Jump to time" (hh : mm : ss) — replacing the double tap. Long press = held about half a second, on both players.

## Places row: home-network symbol (screenshot 2026-11-22 09:09)
- The LAN locations' symbol (🖧) doesn't exist in the phone's font and showed as an empty box. Now 🏠 (home network); Internet locations keep 🌐.

## One spacing for every list and queue (requested 2026-11-22 09:12)
- **Settings → Look → "List row spacing"** (under Player rows spacing): 30 %–160 % in 5 % steps, default 70 % (the rows were at 100 %, too far apart), Reset. Text helper (hold the setting; pops up on a still hold of the slider when Helpers are on). Saved with the settings and in export / import; found by the Settings search.
- It sets the same row spacing everywhere: the Queue page, Up next on the song and video players, playlists, phone and network folder lists (folders, songs, videos, subtitle files), Library → Songs and Videos, the phone's folder list, radio favourites and Find stations results, the cue picker. Text sizes stay; at the low end the rows are as close as their text allows.

# After 1.81.0

## Automatic ReplayGain: the whole album (reported 2026-11-22 11:40)
- **Found:** the automatic scan took only the playing song's own folder. An album split in disc folders (CD1 / CD2, "Disc 1", …) got only the disc playing; and when the folder couldn't be read at that moment (NAS busy), only the playing song was scanned and the folder wasn't tried again until the app restarted.
- **Now:** the album: from a disc folder, the album folder above with every disc folder in it; from an album folder, its own disc subfolders too (CD / Disc / Disk / DVD / Side + number or letter). Other subfolders (another album) aren't taken. When the folder can't be read, it's tried again the next time a song of it plays. Phone and NAS alike.

## Library searches wait for the typing to stop (requested 2026-11-22 11:40)
- Every library search starts 2 s after the last letter typed; each new letter starts the 2 s again (emptying the box applies at once): Library → Songs, Library → Videos, the "Jump to…" box of long lists (folders, queue, playlists), Jump to / Play next / Find a video, and the song / folder search in file menus. The text shows at once; the list stops jumping and filtering on every key.

## The sound output picked stays picked (reported 2026-11-22 11:45)
- **Found, two ways the app dropped the output picked in the Sound output sheet** (phone speaker picked, Bluetooth device still connected → back to Bluetooth):
  - Android's report of where media goes flickers while the app moves its own sound to the picked device; a flicker was taken as "changed in Android's output switcher" and the pick was dropped.
  - a Bluetooth device re-announced by the phone (codec / profile change, short reconnect) comes back with a new number and was taken for a newly connected device, which took the sound.
- **Now the picked output stays until it is disconnected or you pick another one** — in the app, or in Android's output switcher opened from the app (within a minute). A device connecting doesn't take the sound away; a short drop of the picked device (up to 6 s, a Bluetooth reconnect) keeps it, and when it comes back with a new number the sound follows it.
- The pick is kept across app restarts (used again when that device is connected). Each release of the pick is written to the Player log with the reason ("disconnected", "changed in Android's output switcher").
- With libVLC's own output (fallback), Android decides the output as before.
- **When a new video episode starts (11:47):** the likely path — the app's sound check judged the episode's sound as "not heard" while it was still starting, fell back to libVLC's output for a moment (which plays where Android routes media: the connected Bluetooth device), and the old routing check then dropped the pick for good. Now the pick survives such a fallback (only a disconnect or a pick by hand releases it, and the app's output comes back on the picked device), and a video's first "no sound" verdict is checked once more before switching (written to the Sound engine log as "Video sound not heard yet … checked again").

## Helper texts checked against the app (requested 2026-11-22 11:49)
- Every setting helper (151), the alarm / clock helpers (51) and the Help guide (12 chapters) were read against what the app does now. Fixed:
  - **Removed:** "Hold for 2× speed" (the feature went at 21:38 on 20 Nov).
  - **Video:** double tap in the middle = picture-in-picture; the video player's buttons (Subs/Change, Subs/Sync, Audio/Sync, Hue/Sat, Subs/Format, Browse, Find, format, Rotate); the Video page's contents (decoding, deinterlacing, subtitle format, on-screen buttons); position bars: tap goes, slide jumps on release, long press asks the time.
  - **ReplayGain:** the automatic scan takes the whole album (disc folders); the write-access question is Yes / No / Choose location, asked also while playing, and No is kept.
  - **Sound output:** "Remember last output per device" now says a pick in the Sound output sheet stays until that device disconnects or another is picked.
  - **Logs:** Indexing (songs and videos, automatic starts and why they wait, ReplayGain pauses, resumes, background read errors), Player (output pick released, with the reason), Logs page summary (sound check, Collect error logs).
  - **Export:** "Everything" and the Help guide list every part now exported (saved radio songs, visualisation, per-video choices, ReplayGain values, file associations).
  - **Look / Library summaries:** list row spacing, page titles size, indexing; Up next also for videos (and the ≡ to move); the floating button's size helper no longer says it only shows when the buttons scroll away (default is Always).
  - **Clock:** weather refreshed every 15 min (not 30); "Weather on the clock" mentions the time zone / temperatures line and the airport station; a doubled "the" removed in "Under the city".
  - **Visualisation:** the patterns described are the current ones (spectrum, analysers, Lava flow, MilkDrop); the "Frequency range" helper now answers on its setting, "Frequencies followed".
  - **Help guide:** new pages "Indexing" and "Files from other apps".

## Player notification: one kind per phone, the same on every player (requested 2026-11-22 11:54)
- **Modern (Android 13 and newer):** only Android's media player card (notification shade and lock screen), drawn from the app's media session — title, artist / station / the video's folder, picture, position bar and the buttons. The separate "Up next" notification isn't shown with it any more (the two were showing at once).
- **Classic (Android 12, and whenever the modern one can't be used — the media session fails):** the app's own notification with its buttons, plus "Up next" under it, as before.
- Never both: the app picks one when it starts (and switches to the classic one by itself if the media session fails).
- **Same on every player (songs, videos, radio):** ⏮ ⏪ ⏯ ⏩ ⏭ — ⏪ ⏩ jump by the double-tap seek time; radio has no ⏪ ⏩ (a live stream has nothing to jump in) and its ⏮ ⏭ are the previous / next station; ⏮ ⏭ are now always there (also a single song or station). Videos show their folder (series / film) under the title instead of "Video", like the artist under a song.
- **Classic notification always up top (11:57):** on Android 12 (and the classic fallback) the player notification stays at the top of the notification bar, with its status-bar icon, whenever a player is on — playing or paused, the app in front or in the background — and can't be swiped away meanwhile (it goes when the player is stopped or the app exits). Paused, the app stays in the foreground for it, but lets the phone sleep (no wake or Wi-Fi lock). The modern media card (Android 13+) is unchanged.
- **Tighter still (12:01):** List row spacing now goes down to 5 % (was 30 %; 12:02). On playlists, the Queue page and Up next (songs and videos) the rows really get closer: besides the row height, the rows' small buttons (✕, ⋮, never under 22 dp) and the ≡ handles' padding shrink with it, and the line spacing of their text tightens below 100 % (down to the letters' own height) — before, the 48 dp ✕ / ⋮ buttons and the ≡ padding kept the rows tall whatever the slider said.

## Clock on the video (requested 2026-11-22 13:23, mock-up shown, answers: always · time only · setting + helper)
- The time (13:23, or 1:23 PM with 12-hour clocks — follows Clock aspect's 24-hour), small, white with a soft shadow, in the top-left corner of the video picture — always while a video plays, upright and sideways; not in picture-in-picture. Sideways, the top bar covers it while it's pulled down.
- **Settings → Video → On-screen buttons:** "Clock on the video" (switch), "Clock size" 50–250 % (default 100 %) and "Clock opacity" 20–100 % (default 80 %), with Reset. Helper on a hold, and on a change / still slider when Helpers are on. Saved with the settings and in export / import; found by the Settings search.
- **Clock on the video, more choices (13:25):** digital only; **Clock corner** — ↖ top left, ↗ top right, ↙ bottom left, ↘ bottom right (bottom corners stay above the position bar); **Digits colour** — any colour from the colour editor (+ Create), White puts back the default; **Clock shadow** (switch) — a grey shadow under the digits (grey only). Defaults: top left, white, shadow on. Helper updated.
- **Shadow settings (13:27):** under Clock shadow, "Shadow intensity" 10–100 % (default 70 %: from a faint haze to solid grey) and "Shadow width" 1–12 dp (default 3 dp: how far it falls and spreads), each with Reset; shown while the shadow is on. Helper updated.
- **Full screen (13:29):** sideways, the clock hides while the player's buttons are shown and comes back when they hide.
- **Locked controls (13:30):** with the controls locked (🔒), the clock stays on the picture, also full screen.
- **Subtitles next to NAS videos are found again.** libVLC was hiding .srt/.ssa/.sub/.idx/.cue files in every network folder listing, so the "Subtitles from a folder" browser said "No folders or subtitle files here" and nothing loaded automatically. Network listings now show them. Subtitles named like the video with a language tag (`Episode 15.en.srt`, `Episode 15.en.2.srt`, `Movie.English.srt`) are all picked up when the video starts: the one in your first preferred subtitle language is switched on and the others are offered under Subs/Change.

# After 1.85.0

## Automatic ReplayGain still took one song of an album (reported 2026-11-22 16:20)
- **Found:** the album was looked for where the song was *played from*, not where the file is. A song played from a pinned folder, a folder played with its subfolders, the Songs list / a search, the queue or a playlist carries that place, so the scan listed the wrong folder (often the artist / pin folder above, with no songs in it) and fell back to the playing song alone. The "already scanned this folder" note used the same place, so one album played from a pin also blocked every other album under that pin until the app restarted.
- **Now:** the album is always found from the file itself: on the network, the folder in the song's own address (its saved location found by the server when the song doesn't carry it); on the phone, its folder in the phone's song list. Disc folders (CD1 / CD2 …) are added from there as before, and the "already scanned" note is per real folder.

## Clock full screen (requested 2026-11-22 17:28)
- **Double tap on the clock** (17:37, was a long press) in the song / radio player (in the picture's place, pinned at the top, or on the left half sideways) opens it full screen, like the visualisation: black, bars hidden, the screen kept on, the clock as big as the screen allows, upright or sideways, ticking with its aspect, weather and alarms line as set.
- The same pop-up on opening: "To exit back to application, double tap anywhere." A **double tap** anywhere goes back to the player.
- Brightness as on the full-screen visualisation: the "Full-screen brightness" setting is used, and a swipe along the short side changes it (kept as that setting); leaving gives the phone its own brightness back.
- **Play / pause on the full screens (17:30):** the floating play / pause button is also on the full-screen clock and the full-screen visualisation — same size, colour and transparency as on the player, drag it anywhere (its place is kept), tap to pause / play. Not shown when the floating button is set Off (Look), or when nothing is loaded in the player. The button's helper says so.
- **Long press on the clock (17:38)** in the song / radio player opens its settings page, Clock aspect (look, colours, digits, screen saver …); Back returns to the player.
- **The small ⚙ beside the clock is removed (17:39).** Alarm clock settings stay reachable from Settings and the ⚙ on the alarms under the clock.

## Start volume fixed, and a reset after a quiet time (reported / requested 2026-11-22 18:37)
- **Why Start volume seemed not to work:** it was set only when Android started the app's process. The app keeps running in the background (player service), so opening it again usually wasn't a "start" at all; and when it was, the volume was set on the output routed at that moment — a Bluetooth device connecting afterwards came with its own volume.
- **Now, Settings → Audio → Sound, a third setting "Reset volume after":** minutes with nothing playing (typed with the digit pad, 3 digits, 0–999; default 30, Reset; 0 = never). After that quiet time, right before the next song, station or video starts, the volume goes back to the Start volume on the output in use then (and the app's own volume on a device it picked to 100 %). The Preamp (everything) is a setting and stays at its value (0 dB in your case). It's done at the next sound, not while the phone is quiet, so other apps' volume isn't touched; never by an alarm (it sets its own volume). Each reset is written to the Player log.
- The line under it says what happens ("After 30 min with nothing playing, the next … starts at 10 % (Preamp as set: +0.0 dB)."); Start volume's line now says it's also set after the quiet time. Helpers for both; found by the Settings search; saved with the settings and in export / import.
- **Restart the app kept the old volume (18:41):** a restart was noted like Exit ("keep the volume if opened again within 30 min"), so the Start volume was never set by it. Now Restart the app is a fresh start: the Start volume is set. After Exit, the volume is kept only if the app is opened again within the "Reset volume after" time (was a fixed 30 min; 0 = never kept). The minute "still running" note also stops at Exit / Restart, so a late note can't make the restart look like a short Bluetooth drop.

## Songs without ReplayGain: 3 dB lower, one change when measured (requested 2026-11-22 18:58)
- **A song with no ReplayGain** starts 3 dB under the current level — the preamps and the player's Preamp slider as they are (set by hand or not). The player line says "No RG · −3 dB until measured".
- **When its ReplayGain is measured** (the automatic scan does the playing song first), its value is put on at that moment, once, for the rest of the song — the scan's later reports for the same song (the same value again at the end, or an album value) don't move it again. The next time the song plays it starts at its written value.
- **No more up-and-down at the start of every song:** the level used to stay at the previous song's value until the new song's tags were read (and started at 0 dB before that). Now the level is set before the song is heard: its known ReplayGain (read before, or kept by a scan) or the −3 dB; reading the tags then confirms it, so a song whose ReplayGain is known changes nothing, and one that turns out to have tags not known before changes once.
- Songs only (radio and videos never have ReplayGain, so they're not lowered); over the VPN (no scan there) a song without ReplayGain stays 6 dB lower. libVLC's own output (fallback) plays songs without ReplayGain 3 dB lower too. ReplayGain helper updated.

## ⏭ greyed with a single item in the queue (requested 2026-11-22 19:06)
- When the queue holds only the item playing, every ⏭ on the song player and the video player (upright, sideways, under the picture) is greyed; a tap shows a short pop-up "Add more items to the queue" (an ℹ hint, not the green ✓ of a done action) and nothing else happens. With two or more items it works as before. Radio is untouched (⏭ / ⏮ go to the next / previous station).
- **⏮ too (19:09):** greyed the same way with a single item, the same pop-up on a tap (it no longer restarts the item there).

## The queue circles, always shown whole (requested 2026-11-22 19:13 / 19:15)
- **Never used up:** after the last item comes the first again — at the end of the last item and with ⏭ — and ⏮ on the first item goes to the last, so a listening session goes round the queue continuously. ⏮ always goes to the item before (it no longer restarts the item when it has played over 4 s; a tap on the position bar does that).
- **Random stays random (19:15):** with Random on, going past the last item starts a fresh random round (another order, not starting with the item just heard) instead of going back to the queue's first item; Sequential goes round in the queue's order.
- **Repeat** on the song player is now "Repeat: All" (the whole queue, round — the default) or "Repeat: One" (the item again); a saved "Off" counts as All. A queue of one item isn't looped (it ends; Repeat One loops it).
- **Up next boxes (song and video players):** the item playing first, lit in the accent colour (tinted band with an accent edge, its number, name and length in the accent colour), then the items after it, round past the end to the first ones — as many as Look → "Up next" count; each numbered with its place in the queue. Shown whenever the queue has more than one item (it no longer empties near the end). Tap another item to play it; ≡ moves any item (the playing one too); its menu can't remove the playing item.
- **Queue page:** every item as before, the playing one lit the same way (accent band and edge, bold accent title).
- **Never the same item twice in a row (19:15):** with two or more items, ⏭, ⏮ and the queue going round never land on the item playing — also when the same file is in the queue more than once (it moves on to the next other file), and a fresh random round never starts with the file just heard. Repeat One still repeats on purpose.
- **Playing item always in view (19:17):** the Up next boxes start with the playing item, so it's always shown however small the count; on the Queue page, when the next item starts (or the queue goes round to the start) and its row isn't on screen, the list glides to it, two rows above it shown — unless you're scrolling it at that moment.
- **Songs and radio (19:18):** the going round is for the song player (and radio, whose ⏭ / ⏮ already go round the favourites). Videos keep their old way: the queue (a series) ends with the last video, ⏮ goes back to the start after 4 s or on the first one, and their Up next ends with the last video (the playing one lit the same way, first). Repeat One still repeats a video.
- **Radio favourites** in the radio player: the playing station is lit like the queue's playing item (accent band and edge), and the list glides to it whenever the station changes and its row isn't on screen.
- **Random is for songs only (19:20 / 19:21):** videos and radio stations are always played in their order — a folder or series of videos, a playlist started on a video or a station, and the radio favourites never get a random order, even with Random chosen for songs (the choice is kept for songs). The Queue page's Random / Sequential switch shows only while songs play; files added to a playing video folder later are added in order.

## Radio: no sound for 5 s → next station (requested 2026-11-22 19:22)
- When the station playing has no sound for more than 5 s, for any reason — the stream stalls or keeps buffering, the server drops it, an error, the stream sending only silence (below −66 dBFS, measured in the sound engine), or nothing reaching the output — the player goes to the next station of the list (the favourites, in their order, round). A station played on its own (not a favourite) is stopped instead, with a short pop-up.
- A station gets 10 s to connect before the 5 s count starts (so a slow start isn't skipped). If every station of the list turns out silent one after another, it stops ("No station has sound — stopped") instead of going round for ever.
- Not while you paused it, while an alarm rings, or while the sleep timer fades out. Each skip / stop is written to the Player log with the reason ("buffering 40 %", "silence", "the stream stopped", "error: …").
- Songs and videos aren't affected.
- **Full-screen clock turns with the phone (19:26):** upright or sideways, either way round, following the phone's position whatever the auto-rotate setting; leaving it puts the app's usual orientation back. The clock is sized to the screen each time.
- **Full-screen clock: screen on, its own brightness (19:27):** the screen stays on for as long as the clock is full screen (also with the phone's screen timeout short). Settings → Alarm clock → Clock aspect → new section "Full screen" → "Full-screen brightness": Phone's own (default) or a level 1–100 % (slider), used while the clock is full screen; a swipe along the short side on the full screen changes it too and is kept there. Leaving gives the phone its own brightness back. The visualisation keeps its own full-screen brightness. Helper on a hold; found by the Settings search; exported with the clock settings.
- **Alarms and notifications over the full screen (19:30):** an alarm that starts ringing (or asks "Are you awake?") closes the full-screen clock — and the full-screen visualisation — at once: their own brightness and hidden bars go, and the alarm's screen is on top (Snooze / Stop). Snoozed, the clock can be put full screen again. Notifications from other apps still come down over the full screen as Android shows them (heads-up), and the app's own pop-ups (alarm banner, short notes) are drawn over it; a swipe from the top edge brings the status bar for a moment.

## Playlists: Play / Random play everything that can be played (reported 2026-11-22 19:33)
- **Found:** Random picked its first item at random among all the items; when that was a NAS item while the NAS can't be used (VPN off / waiting), it was taken as an item picked by hand and the whole list was refused with "NAS offline", although the list had phone songs.
- **Now:** a list's own buttons — Play and Random on the Playlists page, on a playlist's page and its menu ("Play in random order"), the Play / Random pop-up, and a folder's "Play in order / Play random" — play every item that can be played now: the NAS items are left out while the NAS can't be used (they come back in their places when it can, as before), and the list starts on a playable item (Random: a random one of them; in order: the first playable one). "NAS offline" only when nothing in the list can be played. A single NAS song tapped by hand still says "NAS offline".
- **NAS items ignored (19:34):** before a playlist starts (Play, Random, the menu and the Play / Random pop-up), its NAS items are checked: when their location can't be used right now — away from home without the VPN, the VPN ignored for this session, or the server not answering (checked at most every 20 s) — they're simply left out of this play, with no message; the list plays its phone (and reachable) items, round and round. Only when nothing can be played: "Nothing in \"<playlist>\" can be played now (NAS not reachable)".
- **Never a NAS item in the queue while the NAS can't be used (19:35):** everywhere items go into the queue — playing a list, a folder or a song, Play next, Add to queue, Load playlist, Jump to, Play next pick, and the queue kept from last time when the app starts — NAS items are left out while their NAS can't be used: away from home without the VPN, the VPN ignored for this session, or (new) the NAS found not answering in the last minute (checked in the background whenever a NAS item comes along, at most every 20 s). A single NAS item asked for by hand says "NAS offline"; lists just go on without them. When the NAS is usable again (VPN back on), the list gets its NAS items back as before.
- **Starts at once, the rest checked in the background (19:37):** a playlist (Play, Random, its menu, the Play / Random pop-up) no longer waits for the NAS check before it starts. The first items that can surely be played — phone items, and NAS items whose NAS answered in the last 20 s — enough to fill the visible queue (Up next count + the one playing), are loaded and the first one starts; the rest of the list is checked in the background (NAS answering, at home or over the VPN) and the playable ones are added after them, in order (Random: in the random order chosen at the start). A list with only NAS items waits for the check, once. Random / Sequential stays as you chose it. The rest is added only while that list is still the one playing.

## Searches: phone songs at once, never hanging on the NAS (reported 2026-11-22 19:37)
- **Found:** the server check before a search could hang far longer than its 1.5 s: the NAS's name is looked up before connecting, and that lookup has no time limit (slow when the NAS / network is unreachable). And the songs read from the network in the Songs list ("+ LAN/Internet") were offered whatever the NAS's state.
- **Now:** every server check gives up after its time (1.5 s) whatever the name lookup does. Jump to, Play next, the song / folder search in file menus and Library → Songs show the phone's songs at once; the NAS songs join only when their NAS can be used now (at home or over the VPN, answering) — otherwise searches show the phone's songs only, and a NAS song can't be picked while the NAS is off.
- **NAS on line: none of this (19:38):** the NAS state is now kept fresh in the background (every 20 s, a quick connection to each saved location that can be used from where you are, ~1.5 s at most). While the NAS is on line nothing is held back or split: a playlist loads whole at once exactly as before (in its order, or Random as chosen), searches show every song at once, Add / Play next take NAS items as usual. The phone-first loading, the background checks before adding and the leaving-out happen only while a NAS is in doubt (not answering, away from home without the VPN, or not checked yet). When the NAS goes off while playing, its items leave the queue (a NAS item playing → the next phone item); when it's back on line, the list gets them back.
- **Video queues are kept (19:40):** when the NAS becomes unreachable while a video queue exists (playing, paused, or kept from last time), the queue isn't cleared or changed — a short pop-up "ℹ NAS is inaccessible" says so, once per drop (again after the NAS was back and dropped again). Song queues still lose their NAS items while it's off (and get them back after).
- **Same pop-up on a tap (19:41):** in a video queue, ⏭ / ⏮ (any of the player's), and a tap on an item in Up next or the Queue page, going to a video whose NAS can't be reached now show "ℹ NAS is inaccessible" and stay on the video playing (the queue isn't changed). Songs keep their "NAS offline" note.
- **…and on to the next playable item (19:42):** when the video asked for (⏭ / ⏮, a tap in Up next or the Queue page, or the next one at the end of a video) is on a NAS that can't be reached, the pop-up shows and the player goes on to the next video of the queue that can be played (a phone video) in that direction (⏮: the previous one). None: the video playing stays (at the end of the last playable one, it ends as usual). The queue keeps its NAS videos.

## Volume after a notification (reported 2026-11-22 19:46)
- **Found:** a notification (its sound) can move the phone's sound to another output for a moment and back — e.g. the speaker while Bluetooth plays. The app then puts back the volume the output had before; but that volume was read just after the change, so it was the other output's volume, and the device came back at that wrong level.
- **Now:** the volume of the output in use is noted every second; after such a short change the output gets back exactly the volume it had just before (only if it differs), written to the Player log ("… back after a short change: volume put back to N %"). A notification still never lowers the music (the app doesn't let Android duck it).
- **What's playing on the full-screen clock (19:49):** a band along the bottom with the playing item's name in big white letters (about half the band's height; the band is ~13 % of the screen), gliding continuously right to left — always moving, also when the name is short (it's repeated with a ● between) — with no buttons and no words around it: "Artist – Title" for a song, "Station · what it plays" for radio, the title for a video. The clock is sized to the room above it. Nothing playing: no band, the clock uses the whole screen. Upright and sideways.
- **Sideways (19:51):** the clock keeps its full size — the whole height, on the left — and the name glides in the room beside it, along the bottom of that side (the band is as wide as the free space, about 16 % of the height tall). Upright stays as shown: the band across the bottom, the clock above it.
- **Scrolling name: one size, no frame, your colour (19:52):** the name has the same letter size upright and sideways (no longer worked out from the screen), with no frame and no background (only the band of room it needs). Settings → Alarm clock → Clock aspect → Full screen: "Scrolling name size" (16–96 sp, default 36) and "Scrolling name colour" (any colour from the colour editor; default white), with a preview of the name and Reset (white, 36 sp). Helper on a hold; found by the Settings search; exported with the clock settings.
- **One brightness for the whole full-screen clock (20:05):** the clock's night dimming (Clock aspect → Night, 22:00–07:00) now dims everything on that screen with it — the scrolling name and the play / pause button too — so nothing is brighter than the clock. The full-screen brightness (the screen's own brightness) already acts on all of it.

# After 1.87.0

## Digit pad squeezed into one column (screenshot 2026-11-22 20:38)
- "Reset volume after" had its minutes field in a narrow box beside the text, so its digit pad opened squeezed into one column (only 1, 4, 7, ⌫). The field is now on its own line across the full width (the text and Reset above it), so the pad opens whole. Fixed the same way: Library & files → Indexing → "Every N days", and the radio recording's "Continue for … minutes".

## Reset volume after: worked once, then not (reported 2026-11-23 00:55)
- **Three ways the reset was lost, fixed:**
  - **The old level put back over it:** an output that drops for a moment and comes back gets its previous volume back (since 1.87). That previous volume was noted before the reset, so when the output re-announced itself right after the song started (Bluetooth often does after a long pause), the old level came back over the start volume. Now a reset made after the drop wins: nothing older is put back.
  - **Bluetooth connecting just after:** the reset is made on the output in use when the sound starts; when another output (Bluetooth waking up) takes the sound within 15 s, it now gets the start volume too.
  - **An output picked in the app** (not the one Android sends media to): the phone's volume belongs to Android's output, so setting it changed nothing you heard — and the app's own volume was even put up to 100 %. There the app's own volume now takes the level (start volume ÷ the phone's volume).
- Every reset is written to the Player log with the output ("… set back to the start volume (10 %)", "… came in right after the start volume was set: set to it too").
- **Taking over from another app (01:04):** when the app starts playing while another app plays, it now first takes the sound (Android pauses the other app), then sets the start volume, then starts — so the other app's last moment isn't played at the start volume. The reset stays on the phone's media volume (asked 01:02 / 01:04: kept as it is).

## Unreadable files never shown (requested 2026-11-23 01:07 / 01:08, screenshot: a scrambled "video")
- **Not possible:** playing the encrypted offline downloads of Spotify (or any streaming app) — they're DRM-protected and only their own app can decrypt them.
- **Now hidden everywhere instead** (folder lists, Library → Songs / Videos, searches, indexing, the queue, Up next):
  - the offline-download folders of streaming apps — Spotify, Deezer, Tidal, Apple Music, YouTube Music, Amazon Music, SoundCloud, Qobuz (Android/data / Android/media);
  - files whose name or title isn't text (scrambled bytes, "�", control characters) — every script and emoji still count as text;
  - phone files the player tried to open both ways and couldn't (the card being present): remembered on this phone and hidden from then on.
- They never go into the queue (Play, Add to queue, Play next, Load playlist, Jump to, the queue kept from last time); one still in a queue is taken out when its turn comes and the next item plays. Asked for on its own: a short "Encrypted or unreadable file — can't be played".

## More music on the phone, like VLC (reported 2026-11-23 01:11)
- **Found, two reasons VLC showed more:**
  - **Formats:** the app only took a short list of file types; Android lists more audio, which was dropped — audiobooks (.m4b), voice notes and recordings (.amr, .awb, .3ga), MIDI (.mid), Dolby / DTS (.ac3, .eac3, .dts), .oga, .caf, .tta, .mp2, .spx, .tak, ringtone files (.m4r), tracker music (.mod, .xm, .it, .s3m) and others; and video types like .mts, .m2t, .divx, .asf, .rm / .rmvb, .f4v, .mxf, .ogm, .3g2.
  - **Places:** VLC shows every place on the phone; the app shows the places added to the Library (Music, Download …, chosen in the wizard or Find media folders). Library → Songs now says when there are more: "+ N more songs on the phone in places not in the Library — add them", which opens Find media folders.
- Every one of these formats is now played, listed, searched and indexed — on the phone and on the network.
- **Still different from VLC:** VLC has "All files access", so it also reads folders Android itself keeps out of its media list (folders with a ".nomedia" file, e.g. some messaging apps' audio). The app only sees what Android lists, without that access.
- **All files access, like VLC (01:14):** Settings → Library & files → new section "Phone storage" → "All files access (like VLC)". The switch opens Android's page for the app ("Allow access to manage all files"); its line says whether it's on (read again when you come back). With it on, the app reads the phone's storage itself (internal storage, SD card, USB) and adds the media files Android's own media list leaves out — folders with a ".nomedia" file (messaging apps' audio and voice notes …), files Android didn't index — to Library → Songs, Library → Videos and the searches. Hidden ".folders", the apps' private data (Android/data, obb) and unreadable files (streaming apps' encrypted downloads, scrambled names) stay out. Off: as before, what Android lists. Helper on a hold; found by the Settings search.

## Helpers on the new settings (requested 2026-11-23 01:16)
- With Helpers on, the new settings show their helper like the others (and always on a long press):
  - Audio → Start volume: on a still hold of the slider; Reset volume after: on the first change (once per visit, not on every digit typed).
  - Library & files → All files access (like VLC): its helper first, Android's page opens when it's closed.
  - Clock aspect → Full screen: Full-screen brightness, Scrolling name size and colour — on their first change; the helper now also explains the full-screen clock itself (double tap to open / close, long press for Clock aspect, turning with the phone, screen on, play / pause, the name, alarms over it, night dimming).

# After 1.89.0

## Full-screen clock and visualisation: brightness left, volume right (requested 2026-11-23 02:00)
- On the full-screen clock and the full-screen visualisation, slide up / down: on the left half of the screen the brightness (up = brighter; kept as that screen's full-screen brightness), on the right half the sound volume (up = louder; the phone's media volume, or the app's own on an output picked in the app). A short "☀ N %" / "🔊 N %" shows the level. Upright and sideways alike.
- The visualisation's colour combinations move to sliding left / right. Helpers and the settings' lines say so.

## Floating buttons, charging on the full screens (requested 2026-11-23 02:26)
- **⏭ stitched to the floating play button:** a second round button, 2/3 of the play button's size, same colour, transparency and shadow, attached at its lower right. It skips to the next item of the queue (radio: the next station; a single item: the "Add more items to the queue" hint). Dragging either one moves both, and the pair always stays whole inside the visible area. On the players and on the full-screen clock and visualisation.
- **Taps on the buttons don't leave a full screen:** a double tap on the floating buttons is never taken as the double tap that goes back to the player.
- **Visualisation:** the floating buttons are shown on the full-screen visualisation like on the clock (unless the floating button is set Off).
- **Charging while a full screen shows:** plugging in no longer changes the screen: the full screen's own brightness is put back at once, and only a small "⚡ N %" appears at the top, as dim as the rest of the screen (the clock's night dimming included). Unplugged, it goes away. (Android's own charging animation, where the phone shows one, is Android's and can't be hidden by the app.)

# After 1.91.0

## Radio skipped to the next station every 15 s (reported 2026-11-23 08:39)
- **Cause:** the "no sound for 5 s" check read the app's sound-engine figures even when the sound wasn't going through the engine (libVLC's own output, e.g. after a fallback, or before the engine took over); those figures stood still, so every station looked silent after its 10 s to connect + 5 s.
- **Now:** a station counts as playing while its stream moves (libVLC's play clock) or the engine's output moves; it counts as silent only when the engine is the output, has measured the level, and it stayed under −66 dBFS for more than 5 s. Short buffering no longer counts while the stream still moves. Each skip still goes to the Player log with its reason.

# After 1.92.0 — the saved requests of 2026-11-28 (01:09–01:27)

## NAS and network shares
- **Several shares, some down (1):** each share is checked on its own; only the unreachable ones get the "missing share" handling, the reachable ones are used normally.
- **"NAS not found" once (2):** the message shows at most once per app session, only on Songs or Video, never on the radio.
- **False reachable / unreachable flapping (24):** a share is marked off only after 3 failed checks in a row (each retried with a 3 s timeout); checks failing while a ReplayGain scan or indexing is busy don't count. A NAS song whose play clock is moving is never cut from the queue.
- **Back on line (11):** when a share comes back, the song that stopped on the error is opened again at its place (after a 1.5 s settle), with no app restart.
- **Remembered IP addresses (9):** the servers found on the LAN are remembered; when one isn't found now it's still offered ("· not found now"), with an "invalid / not reachable" note if connecting fails.
- **Delete a share (10):** 🗑 on each location row in the Library, with a confirmation.
- **Label (26):** "NAS unreach" → "NAS unreachable".
- **Throttled LAN transfers (6):** ReplayGain copies measure the link; once the rate stays within ±2 % for 60 s it is taken as the maximum and background transfers are held to 60 % of it for the session. Radio and playback are never throttled or counted.

## Player and queue
- **Exit closes everything (3):** all the app's notifications are removed on Exit; only alarm notifications may stay.
- **Radio "no signal" (5):** a station is skipped only after 20 s with no sound (after its 15 s to connect); a moving stream clock counts as playing.
- **Active buttons (13):** Random, Repeat All and RGain show in the accent colour when on.
- **Radio favourites reorder (15):** ≡ handle on the radio player's favourites; drag to reorder.
- **Add album to queue (17):** in a queue item's long-press menu; the song's folder goes in after it, without touching the song playing; Sequential when it's the playing song's album.
- **Open song folder from the queue (18):** works with no playlist loaded.
- **Queue changes never interrupt the song (19):** loading or changing the queue keeps the song playing (or paused); the radio player still starts a chosen station at once.
- **Clock comes back after scrolling on the radio player (21):** only a real scroll counts.
- **After a reboot (23):** the queue is saved to the phone (2 s after each change, every 20 s while playing) and loaded again.
- **Identify song (25):** a small "♪ Identify" button under the play button, on the radio and song players, only when pressed (MusicBrainz, at most two tries, the second with a simpler search). Radio: the result goes to the Server log, no pop-ups (the button shows "Found · logged" / "Not found · logged"). Songs: the found title, artist and album are written to the file's tags (the same safe copy-and-check way as ReplayGain; a song playing gets them when it's over, together with any ReplayGain waiting). If the file already has other names, a Yes / No question shows the old and new names; it closes by itself with nothing written after Settings → Radio → Identify song (default 20 s). Helper on the setting.

## Sound
- **Start volume on a new output (8):** Settings → Audio → "Start volume on a new output" (on by default, helper): when the sound moves to another device it starts at the Start volume there; checked again 1.2 s later in case Android puts the device's own level back.

## Alarms
- **Flash light without notification spam (4):** the torch blinks by itself (brightness levels on Android 13+), no repeated notifications.
- **Short notification alarms (16):** a second list of alarms for daily moments — a short vibration and a short sound, rings once, a notification you can swipe away; not in the calendar, never in front of the player. Section at the bottom of the global alarm settings, each with its own switch; a link at the top of every alarm settings page jumps there. Time and days set like the main alarms.

## Helpers (12)
- Each helper shows at most once per app session; Alarm settings → Helpers has a switch per settings page (Alarm page, Audio, Radio, Video, Look, Library & files, Visualisation, Clock aspect, File associations).

## Export / import (7)
- Exports carry the locations' indexes and each song's and station's Loudness / Treble / Preamp. After a reinstall or upgrade, importing brings the indexes back: the app only checks and updates them, no full re-indexing. A backup restore brings them back too.

## Race conditions (28)
- Small waits where things happen together: the queue is saved 2 s after changes settle, Exit clears the notifications again 250 ms later, a share back on line settles 1.5 s before the song is reopened, the start volume is checked again 1.2 s after a new output connects, the radio watchdog waits 15 s for a station to connect.

## Not done in this release — see the notes
- 14 (Huawei install), 20 (choose between two Bluetooth outputs), 22 (disconnect idle Bluetooth), 27 (Sleep / reset button: mock-up first).

# After 1.93.0

## Sleep under play, a reset-sound button (request 27, mock-up approved 2026-11-28 01:48)
- **Under the play button, close to it:** ♪ Identify and Sleep side by side on one row, centred under play (between −10 and +10). Sleep is ringed in the accent colour while set and shows what's left ("Sleep · 25 min", "Sleep · 2 songs"); a tap opens the same Sleep menu as before. Song and radio players.
- **Reset sound:** a new round button under the sine button, the same size and look, crossed by a red diagonal line (shown with the sine button, when the tone sliders are on).
  - Slightly long press: Loudness, Treble and Preamp back to 0 at once, and the sound profile kept for the song (or station) playing is removed. A short note confirms; written to the Player log.
  - Short tap: only a short hint ("Hold to reset Loudness, Treble and Preamp to 0 …"), nothing changes.
- **Radio player the same (confirmed 2026-11-28 02:22):** ♪ Identify (result to the log), Sleep (time choices only) and the reset button sit in the same places on the radio player; the reset removes the station's own sound profile, and a station left at 0 / 0 / 0 isn't given a new one when you switch stations.

## Android 10 and Huawei (requests 14 / 29)
- **Installs on Android 10 and 11 now** (was Android 12 and newer): e.g. Huawei with EMUI 12 / HarmonyOS, which run Android 10. Android 12+ phones are unchanged.
- On Android 10 / 11: exact alarms need no permission (the red alarm warning doesn't ask for it); Bluetooth needs no "Nearby devices"; the vibration, full-screen bars, the player notification and the safe-area padding use the older calls; ReplayGain for phone files without folder access stays in the app (no write request there); "All files access" is the storage permission. The crash notice from Android's exit records needs Android 11 (the app's own crash log works everywhere).
- **Huawei / Honor:** the app needs no Google services. Alarm health and the "Keep playing in the background" question explain Huawei's App launch (switch off "Manage automatically", allow Auto-launch, Secondary launch, Run in background) and open that page directly ("App launch" / "Open"); Xiaomi's Autostart page too.

## Throttling finished, with a speed floor (requests 30 / 34)
- **ReplayGain network reads:** kept to 70 % of the measured network maximum (was 60 %).
- **Indexing:** its tag reads now count too: the first 60 s of real reading measure the files per second at full speed, then indexing is kept to 70 % of that rate for the session (the Server log says both numbers). Parallel reads aren't cut.
- **CPU:** ReplayGain measuring runs at background priority and rests a fifth of the time it works — about 83 % of full speed, the phone cooler and playback first.
- So indexing and ReplayGain stay at least 70 % as fast as in 1.92.

## Location cards in order (requests 31 / 32)
- Header: the share's name on one line, its address under it.
- **Address:** a grid — Auto and + in the left column, one address per row on the right (LAN / VPN / Other on the left, the IP on the right, aligned); each address once (the repeated LAN address is gone). "In use: … (LAN / VPN)". Helpers for Auto and + (long press; once per session on a tap with Helpers on).
- **Folders:** one row per folder with its own 🔍 Index on the right. **+ Folder · ↻ Rescan · 🗑 Delete** as equal buttons. **Write access:** the state on the left, "Check" on the right, inside the card.
- **LAN storage with a VPN address shows again under Internet** as a linked card (🔗): same folders, index and login, at its VPN address with its own Online state; edited and deleted with the LAN card.

## Smaller ones
- **Add a station by URL (33):** a second field, "Displayed name (optional)"; empty = the name found as before.
- **Longer buffers and time-outs (35):** songs keep 8 s from the network (was 3 s), radio 5 s (was 3 s, still starting quickly), videos 4 s (was 2.5 s); NAS file reads wait 15 s for an answer (was 6 s) before failing, web streams 30 s (was 20 s); server checks keep their short times so an unreachable NAS is still noticed quickly. Songs up to 250 MB are cached ahead (was 100 MB).
- **Alarms under the clock in ringing order (36):** the next to ring on top (a snoozed one at its snooze time), switched-off alarms last; re-sorted every minute and on any change.
- **Alarms shown under the clock (37):** Look → 1–10 rows (default 5), with a helper.
- **Identified radio song on the player (38):** after ♪ Identify finds it, the title (big) and artist · album show in place of "Live" / the station's text. Taken off on pause / stop, another station, the station's own text changing, a pause in the sound (1.5 s), or a rhythm change (the bass beat's tempo moving over 15 % for 3 s, or the beat lost and a new one starting); each removal is logged with its reason.
- **Touch guard (39):** the players' main buttons (play / pause, ⏮ ⏭, −10 / +10, Sleep, Identify, sine, clock / visualisation, Random / Repeat / RGain, floating buttons; video play) act only after a 120 ms hold without sliding; the same button again within 0.4 s is ignored. Playback & gestures → "Touch guard" (Off … 300 ms), helper; Helpers now have a Playback & gestures switch too.

# After 1.94.0

## Helpers: their own settings page (requested 2026-11-28 02:50)
- The Helpers switches leave the Alarm clock settings page and get their own page, **Settings → Helpers** (a new link on the main Settings page; its place set in Look like the others): "Helpers" on / off, and under it one switch per settings page (Alarm page, Audio, Playback & gestures, Radio, Video, Look, Library & files, Visualisation, Clock aspect, File associations). Helper text on a long press; found by the Settings search.

## Player buttons squeezed by the Identify / Sleep row (screenshot 2026-11-28 02:51, 1.94.0 radio player)
- **Cause:** the Identify / Sleep row was inside the player buttons' auto-fitting row; with a long status ("Not found · logged") it was wider than the play button, so the whole row was shrunk — tiny ⏮ / ⏸ / ⏭ while the two pills (fixed text size) stayed big, and the Next column ran into the sine / reset buttons.
- **Now:** Identify and Sleep are their own row just under the player buttons, centred, outside the fitting row (the buttons keep their size), each a fixed width so a status never moves anything; shorter statuses ("Found ✓", "Not found", "Tags ✓", "After song ✓", "Timed out"; the full result is in the log).
- **Nothing moves (02:53):** the ♪ Identify label never changes and both buttons keep one size and place. What a button is doing shows by a strong colour instead: Identify pulses in the accent colour while it looks up / writes, turns solid green when found / written and solid red when not found / not written / timed out (a few seconds; details in the log). Sleep is solid accent while a sleep timer is set. The reset button flashes solid red (line in white) for a moment when it resets.

## Identify by sound (requested 2026-11-28 02:54 / 02:55)
- **Why it said "Not found" on the radio:** it looked songs up by the station's song text only; a station that sends none ("Live") had nothing to look up. The log now says so.
- **Radio — AudD:** with an AudD token (Settings → Radio → Identify by sound), ♪ Identify listens to 12 s of what is playing (the button pulses) and AudD recognises the song from anywhere in it — with or without the station's song text. Then the song text on MusicBrainz as before. 300 recognitions free, then paid by AudD.
- **Songs — AcoustID:** with an AcoustID application key, the file's fingerprint (Chromaprint, its first 2 minutes, made on the phone; NAS files read directly) and its length are looked up on AcoustID → MusicBrainz; then the tags / file name as before. AcoustID doesn't match a moment from the middle of a song, so it isn't used for the radio.
- "How?" helpers for both keys; every result and every reason for no result in the Server log (audd.io, acoustid.org, musicbrainz.org). Chromaprint 1.5.1 (MIT with LGPL parts) and KissFFT (BSD) bundled as libchromaprint.so, listed under Radio with the MP3 encoder.

## Exit left the process running (reported 2026-11-28 03:09, process monitor: "vlc interface" CPU 25 %, 80 MB after Exit)
- **Likely causes, both fixed:** (1) the process was ended by a delayed step on the screen's thread; when stopping the player hung there (a network read stuck in libVLC), that step never ran and the process stayed, still working. Now a plain thread ends the process 1.5 s after Exit whatever happens. (2) The alarm service is "sticky" (Android restarts it after the process is ended): it's now stopped on Exit unless an alarm is ringing, snoozed or watched.
- **If it still comes back:** the app writes to the Player log when it starts again within 30 min of an Exit — on Android 15 and newer with Android's own reason (an alarm, a broadcast, a service, the screen saver …), so the cause can be found.

## NAS "unreachable" too often; pictures, picture search and ReplayGain waiting (reported 2026-11-28 08:27)
- **Found:** two NAS checks wrote into the same "answered / didn't answer" record. The NAS monitor's check is forgiving (3 failures in a row before off line, no count while the app's own scan loads the network), but the check used by searches and the queue made one quick 1.5 s try and wrote its result over it — one slow answer while the NAS was busy (a ReplayGain copy) put it off line for 20 s for everything: NAS songs left the queue, NAS pictures weren't read, scans waited.
- **Now:** one shared, forgiving check for all; each try waits 3 s, then 5 s, before counting as a failure.
- **Touch guard narrowed (08:27):** it applied to every pill of the player's pop-ups too (the picture search's buttons needed a hold and seemed not to work). Now only the player's own buttons and its Random / Repeat / RGain pills; default 60 ms (shorter than a normal tap — was 120 ms).
- **Picture search: results within seconds, the list filling as they come (08:31: "no results for 30 s or more"):** it waited for the automatic picture search of other songs to finish (a shared lock), asked MusicBrainz for every title variant before showing anything, and fetched the previews one by one, each allowed 20–30 s on a slow site. Now it doesn't wait for the background searches (only MusicBrainz's one-request-per-second rule is shared), asks the shops (iTunes, Deezer) and MusicBrainz at the same time, fetches previews 6 at a time with short limits (8 s without data → next), and shows each picture as soon as it's there, with "Still looking…" until the search ends.

## Network hiccups retried, slow NAS no longer skipped (request 35, finished 2026-11-28 08:35)
- **Silent retry:** a NAS / web song (not radio) whose read fails is reopened at the same place after 2 s, then 5 s, with nothing shown; only a third failure counts — the error, and the queue moving on, as before. Each retry is in the Server log.
- **No skip for a slow answer:** before a NAS song starts in a list, its server is checked; a check slower than 2 s used to skip the song ("not reachable") — with the 8 s network buffer and a NAS busy with a ReplayGain copy, that skipped songs that were fine. Now the check may take 6 s and a slow answer never skips (logged as "answers slowly — not skipped"); only a file that is surely not there is skipped.
- **Screen's thread checked:** the screens' file and network reads (folder lists, NAS deletes and moves, cue files, pictures, picture search) already run in the background; the few left on the screen's thread are small reads of a file you just picked. Switching from one network item to the next (08:38): libVLC closed the old item on the screen's thread, and a NAS / web item stuck in a read froze the screen meanwhile. The old network item is now closed on its own thread first; if that takes over 0.4 s, the next item starts as soon as it's closed (the screen stays free; a newer choice replaces it), noted in the Player log.

## Picture search still spinning, pictures not loading, NAS "unreachable", ReplayGain late — one cause (screenshot 2026-11-28 08:51, 1.96.0: 3 min "Looking for…")
- **Likely cause:** all slow work shared Android's one pool of 64 threads. Each list row (Up next, the queue) reads its album folder's picture from the NAS; with the NAS slow (busy copying), each read can wait 15–25 s, the threads ran out, and everything else waiting for a thread — the NAS checks (then timing out → "unreachable"), the picture search, the player's picture, ReplayGain — queued behind them.
- **Now:** the lists' folder pictures use at most 4 threads; the NAS checks and the internet lookups (picture search, MusicBrainz) have their own threads — a slow NAS can't hold them up.
- **Picture search limited to 45 s:** after that it shows what it found or "nothing found", and the Server log says the sites answered too slowly.

## The NAS check storm (from the error log of 2026-11-28 08:53, 1.96.0)
- **Found in the log:** "Transcend didn't answer (6631 in a row)", dozens of times in the same second, while a NAS song was playing. Every queue item (a 93-hour queue) asked for its own NAS check whenever the last answer was older than 20 s, so thousands of checks ran at once; they used up the shared threads, so they themselves failed (and so did pictures, the picture search and scans) — a NAS that worked looked off line.
- **Now:** one check at a time per location — everyone else waits for that answer; a NAS song playing on counts as proof the NAS answers (noted every 10 s, no check needed); the checks have their own threads (1.97); failures are logged when the state changes and then once every 30, not on every check.

## From the error log of 2026-11-28 09:38 (1.98.0)
- **NAS check storm: gone** — no failed NAS checks after 1.98.0 was installed (the last ones are from 08:55, the older version).
- **The app's own sound output lost after song changes:** 7 times since 09:17 "App output gave no sound: libVLC delivered no sound to the app — switched to libVLC output" (the sound then goes through libVLC's plain output, without the app's tone, ReplayGain levelling and resampler). It started with 1.96's change that closed the old network item on another thread before the next one opened; that change is taken back — the old item is closed by libVLC itself again, as in 1.95.
- **ReplayGain copies "didn't match the server" / "written but not found when read back" (dozens, 09:15–09:27, NAS busy):** a piece the NAS didn't send in time was counted as different content, so whole copies were dropped and made again (more load), and a read-back that failed counted as "not written". Now each sample piece is read up to 3 times (1 s, 2 s apart) and only bytes that really differ count; a copy that can't be checked is noted as such; the read-back after writing is tried 3 times (2 s, then 4 s apart) before "not written".

## Visualisation started by itself, the button couldn't switch it off (reported 2026-11-28 10:00)
- **Why:** when no album picture is found, the visualisation fills the picture's place by itself (20 Nov); the button only switched the "always" visualisation, so with no picture it stayed whatever was pressed (and pictures weren't being found because of the NAS / thread problems fixed in 1.98–1.99).
- **Now:** the visualisation button is lit whenever the visualisation shows there, for either reason, and a press switches it off — then a plain ♪ sign takes the picture's place when there's no picture — until the button is pressed again (kept while the app runs).

## Values as sliders, on / off as switches (requested 2026-11-28 10:04)
- Every setting that is a number is now a slider with its value shown at the right (inputs where a value is typed stay as they are). Changed from tap-to-cycle or numbered buttons:
  - Playback & gestures: Double-tap seek (5–60 s), Touch guard (Off … 300 ms);
  - Radio: Free space limit (Off … 200 GB), Share of free space (10–90 %), Identify song question time (5–120 s);
  - Look: Scroll bar width (4–9 px), Up next songs on the player (0–20, were − / + buttons);
  - Alarm page: Fade-in time (Off … 10 min), Snoozes allowed (None, 1–10, No limit), Stop by itself after (5–60 min, Never);
  - Alarm clock settings: Wake check after Stop (Off … 30 min).
- On / off: the subtitle format's "Bold" is a switch (was a button). Every other on / off setting already was one.
- Choices that aren't numbers (e.g. Off / Screen flash / Flash light, Hardware / Software, Songs / Radio / All) stay as choice buttons.

## Identify song removed; Sleep centred under play (requested 2026-11-28 10:08)
- The ♪ Identify button and everything behind it are gone: the MusicBrainz / AcoustID / AudD lookups, the Chromaprint fingerprint library (the APK is smaller), the "replace the names?" question, writing names into tags, the identified radio song on the player, and the settings (Radio → Identify song, Identify by sound, the keys) with their helpers.
- Sleep is alone under the player buttons, centred under play, in its own row (never shrinks the buttons); solid accent while a sleep timer is set.

## Process still there after Exit (reported again 2026-11-28 10:10, 1.99.0)
- 1.96 already ends the process 1.5 s after Exit from its own thread, whatever is stuck — so a process seen afterwards is most likely the app started again by Android. To find what does it: when the app starts within 30 min of an Exit, an error entry "App started again N s after Exit — started by …" is written (Android's own reason, readable on this phone: an alarm, a broadcast, a service, the screen saver, a scheduled job, opened by hand …) — so it shows in "Collect error logs".
- Exit with songs still being saved from the radio waited for them without a limit: now at most 30 s, then the app closes.
- **Found (10:12): the app's clock is the phone's screen saver.** Android starts the app whenever the screen saver starts (charging, docked), so after Exit the process came back. Now Exit also switches the clock screen saver off for Android until the app is opened again; opening the app puts it back as it was (the phone's screen-saver choice is kept). Meanwhile the phone shows its own screen saver or none.

## Whole-app check, three ways (2026-11-28 10:14)
1. **Android lint** (new "Lint" workflow, run by hand; 252 findings, 2 real crash risks):
   - **Android 10 crash:** deleting phone files (file menus, saved radio songs) used an Android 11 call; on Android 10 (the Huawei) the app would have closed. Now Android 10 deletes directly, with Android's own prompt for a file another app owns; Android 11+ unchanged. The ReplayGain write request (Android 11+) is guarded the same way.
   - **Open with:** two MPEG-TS video types in the manifest were written in capitals, which Android never matches — removed (the lower-case ones stay).
   - **Stale screens:** the playlist picker's "current playlist" mark and the ReplayGain dialog's "Scan / Add to queue" button didn't update while open — now follow the player / scan live.
   - Tidied: an invisible byte-order-mark character inside 3 source files written as an escape; an ambiguous if/else layout. The rest (style hints, static context references to the app, `commit()` used on purpose before the app ends, constants Android 10 simply ignores) checked and left as they are.
2. **detekt static analysis** (potential bugs, exceptions, coroutines): 7 hints, none a bug (an extra exception re-throw, hex formatting without locale — digits only).
3. **Song player vs radio player, side by side:** header, switch buttons, output pill, clock / visualisation buttons, ⏮ ⏭ (song / station), Sleep (time only on the radio), sine and reset (the station's own profile on the radio), tone sliders, floating buttons, notification buttons, picture place and its hiding / clock rules, touch guard — consistent. Song-only by design: −10 / +10, seek bar, Random / Repeat / RGain, Up next, Play next; radio-only: favourites with reorder, find stations, listening time. ReplayGain and the "no ReplayGain −3 dB" are never applied to radio. Also checked: no shared-pool blocking left (every waiting loop runs on its own thread).

# After 1.100.0

## Loading never cuts off the song playing (requested 2026-11-28 10:31)
- While a song plays, loading a playlist, a folder, a queue, a search selection or a single song (tapped, ▶ Play / Play now, opened from another app) no longer jumps to it: the song playing goes on to its end, and the new items go into the queue right after it — the one picked first, then the rest of its list (Random as chosen). A short note says so: "Added after the song playing — ⏭ starts … now".
- Unchanged: alarms, going back to a player at its place, radio stations and videos start at once; with nothing playing (or paused), a pick starts as before.

# After 1.101.0

## Every on / off state a switch (requested 2026-11-28 10:33, screenshot "Clock screen saver while charging … ✓")
- Rows that showed an on / off state as ✓ / Allow / On / Off are switches now, on every settings page: Clock screen saver while charging, Exact alarms, Full-screen alarm, Battery unrestricted (alarm settings → System), Background playback (Playback & gestures), Phone music folders (Library & files), VPN on (VPN page).
- These are Android's own permissions / settings: the switch shows their state now, and a tap opens Android's page for it (the switch follows when you come back). "VPN on" only shows the state (the VPN is switched in its own app).

# After 1.102.0

## Per-device sound optional in Export settings (requested 2026-11-28 10:50)
- Export / Import has its own row "Per output device sound (this phone's speakers, headphones, Bluetooth)", with the number of devices. Untick it and the preamp, balance and loudness start of each output device stay out of the file, so a file given to someone else doesn't fill their list with your devices.
- It used to go inside "Settings". Older files still import it, shown as this row.

## Level of songs without ReplayGain, a slider (requested 2026-11-28 10:54 / 10:56)
- Settings → Audio → ReplayGain → "Songs without ReplayGain": −12 dB … 0 dB in 0.5 dB steps (default −7 dB; it was a fixed −3 dB, requested 10:57). One global setting for every song with no ReplayGain tag — phone, home network and the home NAS over the VPN alike (over the VPN it used to be a fixed −6 dB; songs there aren't measured, so they keep this level for the whole song).
- A change applies at once to a song playing without ReplayGain (app output; libVLC's own output takes it from the next song). The player line shows the level used ("No RG · −4.5 dB until measured").
- Helper on a hold; found by the Settings search; saved with the settings and in export / import.
- **Front Preamp slider in sync (requested 10:58):** on a song without ReplayGain, the song player's Preamp slider shows the correction together with the song's own Preamp — the real level (e.g. at −7.0 with the default), labelled "Preamp (no RG −7.0)". Moving it changes only the song's own Preamp (kept per song as before); the correction stays. When the song's ReplayGain is measured, the correction leaves the slider at once (back to the song's own Preamp, plain "Preamp"). Radio and videos unchanged.
- **Radio takes the same correction (requested 11:01):** every station plays at the "Songs without ReplayGain" level while ReplayGain is on (a stream never has ReplayGain). Nothing is read, scanned or written for radio. The radio player's Preamp slider shows it the same way ("Preamp (no RG −7.0)"); the station's own Preamp is kept per station as before. A change of the setting applies at once to the station playing.

## Reset button and the sound profile, with a 30 s play rule (requested 2026-11-28 11:03)
- Reset (long press on the crossed sine button): Loudness, Treble and Preamp back to 0 and the song's / station's own sound profile removed (all three values) — as before.
- Profiles made again the same way for songs and radio: values changed by hand become the item's own profile once it has played 30 s with them (play time since the last change; pauses don't count). Left sooner, nothing is kept. Each save (and each change not kept) is in the Player log.
- Radio no longer keeps whatever values a station was played with: like songs, only values set by hand and played 30 s.

## Whole-app check, three ways, plus duplicates / leftovers / odd logic (requested 2026-11-28 11:06 / 11:08)
1. **Android lint** (CI run 46133587766): 238 findings, nothing new since the last check — the earlier fixes hold. The 5 "StateFlow read once in a screen" spots were looked at again: three were real (a dialog not following changes while open) and now follow live — Jump to / Play next's "in queue" marks, the data-saving question's station choices, the short alarm page's "Short alarm / New short alarm" title. The rest (key handling, Bluetooth codec read in a try) are as intended.
2. **detekt** (bugs, exceptions, coroutines): the same 7 old style hints, no new ones.
3. **Review of today's changes** (per-device export, the no-ReplayGain slider for songs / VPN / radio, the front Preamp in sync, the 30 s profile rule): one gap fixed — with libVLC's own output the front Preamp slider didn't show a changed "Songs without ReplayGain" value until the next song; now at once.
- **Leftovers removed:** the unused NetBIOS name query, two unused server-name / VPN helpers, the fixed −6 dB VPN value, the counters of the taken-back "close on another thread" change, an unused tall-video flag, an unused radio-recording segment size, an unused player-rows set, a settings page reading the alarm state for nothing (an extra redraw), and the Touch guard helper still naming ♪ Identify.
- **Duplicates:** 0.5 % of the code (jscpd, blocks of 12+ lines): almost all import lists; the only logic twice is the small local HTTP request reader of the SFTP and SMB bridges (16 lines), left as it is.
- **Odd logic scan** (same if / else branches, upside-down ranges, a value compared with itself): nothing real found.

## Short pop-ups up to 20 s (requested 2026-11-28 11:15)
- Look → "Short pop-ups stay for": 1–20 s (was 1–10 s), default 3 s as before; the helper says the range.

# After 1.103.0

## One touch guard for the players and every settings page (requested 2026-11-28 11:21)
- "Touch guard" moved from Playback & gestures to the top of the main Settings page, in its own box (Off … 300 ms, default 60 ms).
- The same delay now applies to every settings page and sub-page: Settings and its pages, Sound settings, alarm settings and each alarm's page, Clock aspect, Visualisation, Logs, Export / import, Find media folders. A touch let go sooner than the delay doesn't press any button, switch, choice or link there; long presses, scrolling and sliders work as before.
- The players keep their guard as before (the same delay, plus the same button ignored again within 0.4 s). Pop-up windows keep plain taps (a guard there made buttons seem not to work, 08:27).
- Helper updated; the Settings search finds it on the main page.

## Treble per output device (requested 2026-11-28 11:34 / 11:38, mock-up shown)
- Settings → Audio → Per output device: each device found (and each with saved values) gets a Treble row, −5 … +5 in half steps (the players' Treble scale), default 0, between Preamp and Loudness.
- Kept only there: it's added to the sound whenever that device plays (songs, radio, videos), on top of the song's / station's own Treble, with the Treble band's filter; the two together stay within ±5. The players' Treble slider is not moved by it — it shows 0 or the song's / station's own value only.
- Switches by itself when the sound moves to another device. App's own sound output only. Helper on a long press; exported with "Per output device sound".
- **Every per-device setting follows that rule (requested 11:39 / 11:41):** checked — the device's Preamp, Balance and Treble act on the sound only; the players' sliders show only the song's / station's own values. The Loudness label keeps showing the reduced value Auto loudness uses at the current volume ("Loudness (auto 3.2)"), as before.

## Loudness per output device, hidden, with the volume rule (requested 2026-11-28 11:43)
- Settings → Audio → Per output device: a Loudness row for each device, −15 … +15 in half steps (the players' Loudness scale), default 0, under Preamp.
- Added hidden to the song's / station's own Loudness whenever that device plays (songs, radio, videos); the sum (kept within 0 … 15) follows the volume rule like before: with Auto loudness, all of it up to the device's "Loudness flat from" volume, less above, none at full volume. The overall level is made up for it hidden, the way the players' Preamp follows their Loudness.
- The player shows only the visible sliders' own values: the Loudness slider shows the song's / station's value, and its "(auto …)" label what that value gives at the current volume — the device's part isn't in either.
- App's own sound output only. Helper on a long press; exported with "Per output device sound".
- **Device settings independent and invisible (requested 11:45):** each output device's Preamp, Loudness, Treble, Loudness flat from and Balance act on that device on their own, whatever the players' sliders (set by hand) and ReplayGain are — added in full on top, never shown on the players. The device's Loudness and Treble are no longer cut off when the player's own value is already high (the sums may now reach 30 and ±10, past the sliders' 15 and ±5). Only the safety limits stay: the overall level never above +12 dB, and the clip protection keeps a song's loudest peak clean.

## Clipping written to the Sound engine log (requested 2026-11-28 11:48 / 11:49)
- The app's sound engine now counts every moment the sound goes over full scale before the limiter (clipping it catches), and how far over.
- The first time it happens on a song or a radio station, one entry goes to Settings → Logs → Sound engine (an error line, so it's in "Collect error logs"): the item (title, artist, address), where in it, how long it was over and the highest level over; the player's values (Loudness with its auto value, Treble, Preamp, the no-RG correction, RGain and the ReplayGain used); the global values (Preamp, ReplayGain pre-amp, Prevent clipping, Songs without ReplayGain, Auto loudness, tone sliders, Treble band); the output device's values (Preamp, Loudness, Treble, Loudness flat from, Balance); the total gain and the phone volume.
- Once per song / station while the app runs — never repeated for the same one. App's own sound output only.

## Measured ReplayGain not used on the song playing, nor when played again (reported 2026-11-28 12:04, screenshot: Queensrÿche, "No RG · −7.0 dB until measured" after its scan)
- **Likely cause:** the scan keeps a song's value under its address, and the player looks it up under its own copy of that address. The two can be written differently for the same file — a letter like "ÿ" as %C3%BF or as itself, a space as %20 — so the value measured was never found: no switch while playing, and none when the song was loaded again (while its file is waiting to be written, the app's kept value is what counts).
- **Now:** every ReplayGain lookup compares the decoded address: the values kept in the app (saved ones are converted at start), the tag cache, the "song playing measured now" hand-over, the scan's "is this the song playing?" check, and the waiting written-later copies — which also means a file can never be rewritten while it plays because its address was written another way.
- The Player log says when a just-measured value is put on ("ReplayGain just measured, used now — track −8.12 dB").
- **From the error log of 12:06 (1.104.0):**
  - The 09:51 "Re-Arrange You … it wasn't written; scanned again": the song's tagged copy was still waiting to be written (it had been playing) and its value was kept in the app — a scan started meanwhile read the file, called it "not written" and measured it again. Songs with a copy waiting or a value kept in the app now count as done.
  - "Copy of … didn't match the server — dropped" (Operation: Mindcrime 11:57, Dedicated to Chaos 10:35): the file is sized in full before the copy starts, so a copy that was stopped or failed part-way was logged as a mismatch too. Now the log says which: "not finished (stopped: no longer needed / the server stopped sending)" or a real mismatch.
  - The error-log zip had null characters inside (tools took app-errors.txt for a binary file): taken out.
  - "App output gave no sound" stopped after 09:41 — 1.99's revert holds.

## The process at 149 % CPU with the screen saver off (reported 2026-11-28 13:20, process monitor: "vlc interface CPU 149.13 %, MEM 80 MB")
- **Likely cause:** Android starts the app's process in the background for its alarm work (an alarm due, the phone's time set, the alarms rescheduled, a job) — no screen opened. Every start of the process also started the automatic indexing of the home-network folders (up to 6 reading threads), which is what used the CPU with nobody using the app.
- **Now:** automatic indexing (new folders, interrupted runs, "every N days", the 5-minute checks) starts only once the app's screen has been opened in that process. Indexing asked by hand, and the indexing of a played file's folder, are unchanged.
- **A background start with nothing to do ends itself:** if, 90 s after the process started, no screen was opened, nothing was played, no alarm is ringing or snoozed, the clock screen saver isn't showing, and no ReplayGain scan or radio recording is running, the process closes (written to the Player log; checked again every minute while one of those is busy). Alarms still ring — Android starts the app again for them.
- The "App started again … after Exit — started by …" entry (Player log, in "Collect error logs") still says what started it.

## Short notification alarms: time fields, and one sound / duration / vibration for all (requested 2026-11-28 13:22, screenshots)
- **Fixed:** the hh and mm fields stood side by side, so the digit pad opened squeezed into two columns beside the other field (3, 6, 9 and → missing). Now "Hour (hh)" and "Minutes (mm)" are one under the other, full width, and the pad opens whole under the one being typed.
- **New, for every short alarm** (a box under the list in the alarm settings):
  - **Sound:** Android's sound picker — any notification, alarm or ringtone sound on the phone, the default notification sound, or none; its name is shown.
  - **Sound plays for:** 1–60 s (default 3 s); a short sound repeats until the time is up.
  - **Vibration:** Off / Short (0.3 s) / Long (1.5 s) / Pulses (for as long as the sound plays).
  - **▶ Try it:** plays the sound and vibration as set.
- The app now plays the sound and vibrates itself (the notification channel is silent), so the choice applies at once; plays on the notification volume. Saved and exported with the short alarms. Helpers on a long press.

## The app didn't start at 15 % battery (reported 2026-11-28 13:26)
- **Cause:** the battery check runs at the very start of the app, before the player exists. Above 15 % it stops early; at 15 % or less (not charging) it looked at the player to see whether something was playing — which didn't exist yet — and the app closed as it opened. (The same kind of start-up crash as the "output" one of 22 Nov.)
- **Fixed:** the check reads the player safely at any point of the start, and a battery report can never take the app down. At 15 % the app opens with its red colours and only playing allowed, at 10 % with its message, as intended.
- **No log entry for each start (requested 13:28):** "App started again … after Exit" is written only when Android started the app by itself (an alarm, a broadcast, a service …), not when it's opened by hand, and only on phones that say why (Android 15+). The "started in the background with nothing to do — closed" entry is not written at all.

## Sound check: everything that can change the sound (requested 2026-11-28 13:34)
- **Source (format, bitrate):** codec (lossless / lossy), sample rate, channels, bit depth (and that libVLC hands the app 16 bit), bitrate (the file's, or worked out from size and length; for radio the station's, with a note when it's low).
- **The app's corrections now:** global Preamp, this output's Preamp, ReplayGain mode and the value used (or the "Songs without ReplayGain" level), ReplayGain pre-amp, Prevent clipping and the cap it sets, the radio's no-ReplayGain correction, the player's Preamp, the level made up for the output's Loudness, the total digital level, balance; tone sliders, Loudness (player + output, what Auto loudness uses at this volume), Treble (player + output, in dB now, how much "flatten at volume" leaves), the Treble band (with a note when a shelf sits low enough to move the upper mids); phone / app volume, sound engine, 16-bit hand-over, network buffer.
- **Dynamics (measured, in → out):** peak, average level (RMS), crest factor — and whether the limiter took punch away — loudness range over 0.4 s blocks, clipped samples already in libVLC's sound.
- **Bandwidth and tone (measured):** highest frequency with sound in and out (with a note when the source stops below ~16.5 kHz, typical of lossy / low bitrate), lowest frequency, and the engine's tone change per band from 40 Hz to 16 kHz (level change taken out) — with a plain line when the highs from 4 kHz up are lowered ("sounds dull / dampened") or raised.

## Short alarms made no sound, only the vibration — also with "Try it" (reported 2026-11-28 14:25 / 14:26)
- **Likely cause:** the sound played on the notification stream, which Android mutes when the phone is on vibrate or silent (and which is often turned down); a sound that failed to start was dropped without a trace.
- **Now:** played on the alarm stream (the phone's alarm volume), heard whatever the ringer mode; music playing is lowered meanwhile and comes back after. If the chosen sound can't be opened, the default notification sound, then the default alarm sound, is used. A sound that can't be played at all, or an alarm volume at 0, is written to the Alarm log.

# After 1.107.0

## Scrolling names jerky on the players and in the queue (reported 2026-11-28 14:33)
- **Likely cause:** the sound engine's thread holds a lock while it waits for Android to take the next piece of sound (tens of milliseconds at a time). Reading the engine's counters waited on that lock — and since 1.104 the clipping check reads them from the screen's thread every second while a song plays (the radio's "no sound" watchdog and the Sound engine panel in Settings do too). Each wait froze the screen for a moment: the gliding names jumped instead of moving smoothly, everywhere on the player and in the queue.
- **1.108 fix taken back (error log 14:43):** it read the counters only when the lock happened to be free — almost never, as the sound thread holds it nearly all the time — so the "frames heard" stayed frozen, the app's sound output was judged silent ("the phone did not play the sound") and the sound fell back to libVLC's output. **Now:** the sound thread itself stores the frames heard and the stream's state after every piece it hands to Android, and they're read without any lock — never waiting, always current.

## Crash on a playlist page with nothing playing (error log 14:43, 1.108.0)
- "ForegroundServiceDidNotStartInTimeException": the playback service, asked to start in the foreground, found the player empty (a list loading, a stop) and ended without going to the foreground first — Android closes an app for that. It now always goes to the foreground first, then ends.

## Long-press menus: text size, font, row height, vertical spacing (requested 2026-11-28 14:57 / 14:59 / 15:00 / 15:01)
- Settings → Look → "Long-press menus", with a preview of three entries — choice buttons, no sliders, no reordering or hiding of entries:
  - **Menu text size:** Small / Medium / Large / Extra large / Huge (the old Small … Extra large carry over).
  - **Menu font:** Standard / Condensed / Light / Serif / Mono.
  - **Menu row height:** Auto / Compact / Normal / Tall / Extra tall (each entry at least that tall, text centred).
  - **Menu vertical spacing:** None / Small / Medium / Large / Extra large (space above and below each entry's text).
  - Reset menus.
- Applies to every long-press menu (songs, videos, folders, stations, the player's menus) and the search results.
- **The menu grows with its entries:** as wide as the longest entry needs at the chosen size and font, up to the screen's width (was 340 dp at most, so entries wrapped), and as tall as they need (it scrolls only when the screen is full).
- Helpers on a long press; saved and exported with the settings.
- **Sideways fit (requested 15:05):** with the phone sideways (the video player most of all) the screen is short; when fewer than 6 entries of a menu would fit at the chosen row height and spacing, its rows go to Auto height and then less spacing until 6 fit (or no spacing is left). Text size and font stay as chosen; upright, nothing changes. Same on the song, radio and video players and every other menu.

# After 1.110.0

## "vlc interface isn't responding" when a video started (2026-11-28 15:41, error log: the not-responding trace)
- **What the trace shows:** the screen's thread was in libVLC, setting the picture's shape for our picture-size check, waiting for libVLC's player lock. libVLC's own thread held it while making the video's picture output: that starts its subtitle text engine, and fontconfig scanned every font on the phone (FcInitLoadConfigAndFonts → FcConfigBuildFonts) — over 10 s; Android called the app not responding.
- **Why it's slow:** libVLC's font engine had no folder to keep its list of the phone's fonts, so the whole scan ran again for every video.
- **Now:**
  - fontconfig gets a cache folder of the app's own (set before libVLC starts), so the list is made once and read back after — the first video after installing may still take a moment, then no more;
  - while a video's picture output is being made, the screen's thread no longer calls libVLC to size the picture or change its format (the format chosen meanwhile is kept): both are applied the moment the picture output exists. So even a slow start can't freeze the screen.

## Series queue whatever the episode was opened from (reported 2026-11-28 15:52, "Ted.Lasso.S04E07…" played alone, ⏮ ⏭ grey)
- **Why:** the series queue was made only when the episode was tapped in a folder list, and only from the files of that list. Opened from Find, Library → Videos, Browse, another app or a single-file menu, the episode played alone — and episodes in subfolders (one folder per season) were never found.
- **Now:** whenever an episode starts and the queue doesn't already hold other episodes of its series, its own folder with all its subfolders (phone or network) is read in the background; every file of the same series goes into the queue in season / episode order around it, and a short note says how many. The episode playing goes on untouched; ⏮ ⏭ and Up next work at once. Once per episode start; a playlist you made is left as it is.
- **Adding an episode brings its series (requested 15:54):** Add to queue or Play next on an episode — the item playing goes on uninterrupted, and the episode's folder and subfolders are read in the background: every episode of the series goes into the queue in succession (season / episode order) where the added one went. If the episode playing is of the same series, only the episodes after it follow. Episodes already in the queue are moved into that succession, so each is in it once. A short note says how many.

# After 1.112.0

## Empty the queue (requested 2026-11-28 15:56)
- "Empty" (red) next to Save in Up next on the song and video players, and on the Queue page next to "Save as playlist". It asks first ("Empty the queue? All N other items leave the queue. "<title>" plays on."); then every item but the one playing leaves the queue, and that one plays on uninterrupted. With nothing playing, the queue is emptied completely. An episode playing doesn't bring its series back by itself afterwards.
- **Videos only (16:17):** the Empty button is on the video player's Up next, and on the Queue page only while a video plays — not on the song player.

## Audio sync profile per Bluetooth device, videos only (requested 2026-11-28 16:18)
- Each Bluetooth device now keeps its own video sync profile: the value last set with Audio/Sync on a video played on that device is saved for the device (across app restarts), and every video on it that has no value of its own starts with it. Order used: this video on this device → this session's value → the device's profile → older saved values → 0. A video that runs 30 s with the profile's value keeps it as its own.
- Videos only: songs and radio never take a device's sync value (only one set for that very file). Speaker, wired and USB outputs get no profile (they have no Bluetooth delay).
- The Audio/Sync bar's line says so ("Now: from this Bluetooth device's profile").

# After 1.114.0

## Exit: the process killed completely (reported again 2026-11-28 18:20, screen saver already off)
- **Checked:** Exit ends the process for sure (Android's exit records: killed, signal 9 — three separate ways within 1.5 s). The error logs up to 15:41 show no automatic start after an Exit (only the app opened by hand). So a process seen afterwards was started again by Android.
- **What could start it again, now closed:**
  - **The alarm service was "sticky":** Android starts a sticky service again whenever its process ends — Exit too. Exit stopped it only when no alarm was ringing, snoozed or in its wake check. It's no longer sticky (a ringing or snoozed alarm is kept by Android's own alarm timers anyway).
  - **An old wake check never ended:** at every start of the app a wake check whose time was over got 30 s more, kept the alarm service and its 90 s guard timer going — and the guard started the app again every 90 s. A wake check that's over now ends.
  - **Exit ends the alarm side too:** a wake check running is ended, the 90 s guard timer cancelled, the alarm service stopped.
- **Still starts the app, by design:** an alarm (or a snoozed one, a short alarm) at its time; the phone restarting (to set the alarms again — such a background start closes itself after 90 s with nothing to do).
- If the process still comes back, "Collect error logs" has "App started again … after Exit — started by …" with Android's reason.

## Woken after Exit on Android 12 (reported 2026-11-28 19:07; Android 17 exits fine)
- Android 10–14 don't tell an app why it was started, so the log said nothing there. Now the app notes the first part of itself that runs after a start — an alarm timer (which one: ring, guard, short alarm, snooze …, with the alarm), the playback / alarm / ReplayGain service (and whether Android started it again by itself), the clock screen saver, or the screen opened — and, on the first start within a day of an Exit, writes "App started again N s after Exit — first: …" to the Player log (in "Collect error logs"). The screen opened by hand isn't logged. Nothing of the app in 3 s: "Android started the process by itself".
- Android 15+ keep Android's own reason as before; the window is now a day after Exit (was 30 min) on all versions.
- **Found (Android 12 log of 19:31):** "App started again 3 s after Exit — first: the playback service". While Exit stopped the player, the player's state change asked Android to start its playback service again — after Exit had asked to stop it. The process ended with that start still waiting, and Android carried it out 3 s later in a new process (Android 17 drops such a start; Android 12 doesn't). **Fixed:** the player never asks for its service while the app is exiting; and a start left over from an Exit, arriving in a new process with nothing opened or played, ends the service and the process at once.

## NAS reached over SFTP: "NAS unreachable", folders not playing, NAS search on the VPN (reported 2026-11-29 00:12 / 00:13)
- **Found:** every "can the NAS be used now" rule took a location on Libraries → LAN for a Samba share. Away from home, a LAN location was allowed only when chosen with VPN-NAS — which lists Samba shares only — so an SFTP location reached at the NAS's ZeroTier address was always refused before playing (browsing doesn't go through that rule, so it worked). The player's NAS button tested Samba's port 445 only (Samba doesn't listen on the ZeroTier side), and the VPN search looked for port 445 only, so it kept searching and asking which network to search.
- **Now:** a location that isn't a Samba share (SFTP, FTP, WebDAV, NFS) is reached at its own address and port wherever the phone is — home Wi-Fi, VPN or routed — and is judged by its own check on its own port (the same 3-strikes check as before); "VPN-NAS" and "Not this session" apply to Samba shares only.
- **NAS button:** counts those locations (and an SFTP / FTP … location under Internet that has the same address as a Samba share): one answering → "NAS active" (at home) / "VPN - NAS active" (over the VPN), whatever port 445 does; "NAS unreachable" only when none of the NAS's ways in answers.
- **No search while it works:** a NAS already in use through such a location gets no "start the VPN" / "use the NAS away from home?" question and no "which network to search?" offer; a search started by hand (Settings → VPN) still runs.

# After 1.118.0

## "NAS not found — which network to search?" while the NAS was reachable over the VPN (screenshot 2026-11-29 00:28)
- **Why:** the VPN search knocks only on the Samba port (445) and identifies servers by their Samba name. A NAS that answers over SFTP, or whose Samba is slow to answer over ZeroTier, wasn't identified — and was then called "not found", even with the Library page behind showing it "reachable over the VPN".
- **Now:** before asking, the NAS's known addresses (LAN, VPN, extra ones) are tried on Samba and SFTP, and so are the other entries of the same server (its SFTP entry). If any answers, the question isn't asked (written to the VPN log: "not identified by the search, but it answers at a known address").

# After 1.119.0

## SFTP songs "could not play", no reason anywhere (error log 2026-11-29 00:37, 1.119.0)
- **Seen:** right after the update, 00:35–00:37, four songs of the Al Di Meola album (SFTP, 192.168.192.40 over the VPN) didn't play. In the same minutes both Samba servers' checks failed too (3 in a row → off line), so the NAS / VPN link was most likely really down for those two minutes.
- **What hid it:** the app's SFTP bridge (which streams SFTP songs to libVLC) swallowed every error without a word, and libVLC's message named the bridge's local address (127.0.0.1), so it was filed as "Could not open (background read)" in the Indexing log instead of being the song playing's error.
- **Now:**
  - every failure of the bridge is written to the server's log with the reason in plain words ("The server didn't answer", "User or password not accepted" …), once per song every 30 s; connections libVLC closes itself (seek, next song) aren't counted;
  - an SFTP session that can't be made is tried once more after 1 s (a VPN / Wi-Fi change just before often breaks the first try);
  - a libVLC message for the bridge's address counts as the song playing (SFTP and the SMB bridge alike).
- **ReplayGain for SFTP songs:** the scan said "this kind of source can't be read for scanning" for all five. SFTP songs are now measured through the same bridge; their values are kept in the app (tags aren't written over SFTP).

## Over the VPN, nothing but playing (requested 2026-11-29 00:42)
- A song, folder or picture counts as "over the VPN" when the VPN is up and the address the app uses for it now (its server's LAN / VPN / chosen address — Samba, SFTP or a web location) is a private address that isn't on the network the phone is on.
- There, the app only plays (and lists folders to choose what to play). Nothing else touches the NAS:
  - **ReplayGain:** no automatic scan and no "scan?" question; such songs are left out of any scan started from a menu ("left for home — over the VPN only playback", one line in the VPN log); tagged copies waiting to be written stay waiting until home.
  - **Caching ahead:** none.
  - **Indexing:** none (as before).
  - **Folder pictures:** read from the NAS's folders for showing only while the phone is on Wi-Fi (refined 00:53); on mobile data not at all. Never saved into the NAS's folders over the VPN (pictures found on the internet are kept in the app).
- The "Wi-Fi or mobile data?" question after "Use NAS" is gone: Wi-Fi no longer unlocks caching or ReplayGain over the VPN.
- At home (the NAS on the phone's own network) everything works as before.
- **The rule, final (requested 00:57; replaces the 00:55 "at home with the VPN up counts as LAN"):**
  - LAN without the VPN: everything usable (ReplayGain, indexing, caching ahead, pictures read and saved).
  - VPN up on Wi-Fi — at home too: only playing, and the NAS folders' pictures read for showing.
  - VPN up on mobile data: only playing.
  - "The NAS" = a private address (home network, ZeroTier, Tailscale); phone files and internet sites aren't affected.

# After 1.120.0

## "NAS not found — which network to search?" asked again (screenshot 2026-11-29 01:05, 1.120.0, mobile data + VPN)
- **Likely why:** the VPN search goes through every saved Samba location, also the old one at 192.168.192.114 that the logs show never answering ("not found on the VPN, its host name isn't known yet" since 23 Nov). Any such entry not answering brought the question up, every search.
- **Now:** asked only for a NAS chosen with "Use NAS" that doesn't answer at any of its addresses (Samba or SFTP, its other entries included), and at most once per app session. Others are just written to the VPN log ("not found — not asked").

## The share could be browsed, its songs wouldn't play (asked 2026-11-29 01:06)
- **Found:** the NAS is saved twice — Samba (Transcend, 192.168.5.1) and SFTP (192.168.192.40, its ZeroTier address). Browsing goes through the SFTP entry with its own login. A song, though, could carry the id of the Samba entry (both entries share the address), and then:
  - its availability was judged by the **Samba** check (port 445 — which over the VPN didn't answer: "Transcend … off line"), so the queue treated it as NAS offline;
  - when it was opened, the **Samba user and password** were sent to the SSH server — refused, and the bridge said nothing (fixed in 1.120 to log it).
- **Now:** an SFTP song always belongs to the SFTP entry of its server (the one with one of its addresses — in use, LAN or VPN): checked on the SSH port, logged in with the SFTP user, the same way browsing does. Playing, the queue checks, ReplayGain reading and the server log all follow it.
- **Second look at the whole SFTP play path (asked 01:09: "another analysis before asking for a log"):** browse and play now share the SFTP client and the server's SFTP entry; checked step by step — the queue's NAS gate (now the SFTP entry: not held back by the Samba share being off line over the VPN), the "is it there?" probe (SFTP always passes), the cached-ahead copy (none for SFTP / over the VPN), the bridge's address and path (same decoding as browsing), libVLC's HTTP request (Range / 206, as the working SMB bridge). Two more weak spots fixed:
  - **Login:** the bridge now gets every login that may belong to the song (the server's SFTP entry first, then the song's own, the entry it carries, any other SFTP entry of the same server) and goes down the list when the SSH server refuses one; the login that works is kept for that song.
  - **Slow first connection:** the SSH connection gets 20 s (was 10 s) — over ZeroTier on mobile data the first packets to the NAS can take several seconds — and a connection that fails is tried once more (1.120).

# After 1.121.0

## SFTP songs connected to the wrong address; "isn't responding" on tapping one (screenshot + error log 2026-11-29 01:18 / 01:19, 1.121.0)
- **The real cause, from 1.121's new log lines:** every song failed with "Couldn't stream … socket is not established" — at **sftp://192.168.5.1/…**, the Samba entry's LAN address, not 192.168.192.40 where the SFTP entry (and browsing) is. The NAS is saved twice (Samba Transcend 192.168.5.1 with the VPN address 192.168.192.40 stored, and SFTP 192.168.192.40). When songs went into lists, the app turned "VPN addresses" back into LAN addresses through any entry that had them — so the SFTP songs got the Samba entry's LAN address, unreachable over the VPN.
- **Fixed:**
  - an smb:// address is only ever turned LAN ↔ VPN through a Samba entry, an sftp:// one only through an SFTP entry;
  - songs already saved with the wrong address (queue, playlists) are played at their SFTP entry's own address.
- **"isn't responding" (01:18):** connecting to that unreachable address held the lock of the whole SFTP client for up to 20 s, and the screen's thread needed the same lock to hand the tapped song to the player. Now each server has its own lock and handing a song over takes none — the screen never waits on the network.

# After 1.122.0

## Constant buffering over the VPN (reported 2026-11-29 01:33)
- **Why:** libVLC read an SFTP song only as fast as it played it (pausing reads when its buffer was full), and each piece was asked of the NAS just when needed, a few requests at a time — over ZeroTier on mobile data every slow moment of the link became a pause in the music.
- **Now:** the song playing is downloaded whole into a file on the phone as fast as the link allows (64 SFTP requests in flight instead of 16), from the moment it's chosen; libVLC plays from that file and only waits while the download is behind it. A jump past what's downloaded is read straight from the NAS. Only the song playing (and the one before, briefly) — nothing downloaded ahead, so the "over the VPN only playing" rule holds. Leftovers are deleted at the next start; it needs 600 MB free, else it streams as before.

## Mobile data used, on every player (requested 2026-11-29 01:51)
- On mobile data, the song player and the video player now show the same red line as the radio player: "On mobile data · this song 12.4 MB · songs total 85 MB" ("this video … · videos total …"), live, every second.
- Where: song player under the artist / album (by the VPN-NAS button); video player upright under the title, sideways in the top bar under its buttons (when it's pulled down). The radio player keeps its line.
- Each player keeps its own total for the app run (radio, songs, videos); what an item used is added when the next one starts. Counted the same way as the radio: everything the app receives while that item plays.

# After 1.124.0

## Android 12: the app woken again after Exit (error logs 2026-11-29 11:04 / 11:09, the Android 12 phone on 1.117.0)
- **Seen:** Exit at 11:07:09 (process ended); a new process at 11:07:14 — 5 s later, nothing opened — ended 2 s after by 1.117's guard (the playback service started again by Android, with nothing to do). So 1.117 closes it again, but it is still woken for a moment.
- **Why:** on Android 10–14, when a process ends while a start of its service hasn't finished (the screen's thread busy at Exit), Android counts the service as "to be restarted" and starts it — and the app — again a few seconds later. Android 15+ (the Android 17 phone) doesn't.
- **Now:** Exit switches the playback and ReplayGain services off for Android before the process ends. Android then drops every start or restart of them that is pending, and nothing can start them until the app starts again for any reason (opened, an alarm, the phone starting), which switches them back on first. Alarms are unaffected (their service is kept as it was). If Android still starts the service, the Player log (in "Collect error logs") now says so at once.

# After 1.125.0

## Stutters while a ReplayGain scan runs; wrong ReplayGain values; Sound check for SFTP (sound check + error log 2026-11-29 13:15)
- **Stutters (scan of 100 files over Samba while an SFTP song played):** a ReplayGain scan that read SFTP songs went through the same read-ahead as the player — one per file — and each new one pushed out the oldest, deleting the read-ahead of the song playing under it (log: "Couldn't stream … sftp-fill/…: open failed: ENOENT", "Pipe closed"). Now only the player reads ahead; the scan, the Sound check and the tag reading read straight. The read-ahead file exists from the moment it's made (a reader never finds it missing) and a missing one falls back to reading from the NAS.
- **Wrong ReplayGain values:** "RG track +15.25 dB" on Open Sesame (so the player had pulled its own Preamp to −11 dB), "track +30.62 dB" on Say It Isn't So — measurements of reads cut short (part of the song, then silence). Now a measurement must have decoded at least 97 % of the song's length (else the read is tried again, never saved), and one quieter than −42 LUFS (a gain over +24 dB) is a failure. Once, at the next start, values kept in the app for SFTP songs and any gain over +20 dB are dropped and measured again.
- **Sound check on SFTP songs:** "File: can't be read here" / "Android's decoder: couldn't open this file (sftp)" — now read through the app's SFTP bridge, so the source format, bitrate and the libVLC-vs-Android decoding comparison work for SFTP too.

# After 1.126.0

## ReplayGain over SFTP: "read incomplete: 0 s of 124 s decoded" (screenshot 2026-11-29 13:27)
- The new 97 % check caught what was wrong: through the SFTP bridge, the phone's decoder opens many reads at once and the NAS (a small router, SSH encryption on its CPU) answered few of them — the songs were measured from a few seconds, or none.
- Now an SFTP song is copied to the phone first in one SSH read (64 requests in flight), checked against its size on the NAS, measured from the copy and the copy deleted. One SFTP copy at a time, so the router keeps up with the song playing.

## Access per share: SMB, SFTP or Auto (requested 2026-11-29 13:29, mock-up approved: SMB / SFTP / Auto, merge the twin)
- Library → LAN, each Samba share's card: a new **Access** row — SMB · SFTP · Auto (Auto: Samba at home on the LAN, SFTP over the VPN), "now: SMB / SFTP" under it, the SFTP side (port, user, the SSH folder of the share, e.g. Samba "Transcend" = SFTP "/mnt/Transcend") with ✎ to edit, and **Check SFTP** (lists the share over SSH: "✓ answers · N entries" or why not). Helper on a long press (and once per session with Helpers on).
- The share stays one location: folders, queue, playlists, index and ReplayGain keep its smb:// addresses; only reading changes. Through SFTP: playing (with the read-ahead of the song playing), browsing folders (listed over SSH, given back as the share's addresses), the "is it there" check before a song, the location's online check (SSH port), folder pictures, ReplayGain measuring (copied over SSH first) and the Sound check. Writing ReplayGain tags and indexing stay on Samba.
- **Merge (once, at the next start):** a NAS saved twice — the Samba share and a separate SFTP entry with one of its addresses (Transcend 192.168.5.1 and the SFTP entry 192.168.192.40) — becomes one: the SFTP entry's login, port and the SSH folder of the share (taken from its folders, e.g. /mnt/Transcend) go into the share, set to Auto; songs of the SFTP entry in playlists and the kept queues are moved to the share's addresses; the SFTP entry is removed (written to the server's log).
- Saved with the locations and in export / import.

## Whole-app check (requested 2026-11-29 13:43)
- **Android lint** (CI run 46263815292): 255 findings, 9 marked errors — none new that can crash: two key-event calls (meant), a context-to-activity cast (works), two state reads in the battery / ReplayGain pop-ups (harmless), the Bluetooth codec read (inside a try), and an indentation warning in the folder-picture code (tidied). The Android 12+ constants used on Android 10 / 11 are all behind version checks or inside a try (they're simply ignored there).
- **Review of everything changed since 1.117** (VPN rules, SFTP bridge and read-ahead, SMB / SFTP / Auto access, the merge, mobile data line, Exit, ReplayGain checks). Two real issues fixed:
  - **Skipped songs kept downloading:** a song skipped before its read-ahead finished went on downloading in the background (up to three at once) — mobile data spent on songs no longer playing. Now only the song playing downloads; a skipped one stops at once.
  - **Long wait on an unreachable NAS:** when the SFTP server didn't answer, the bridge waited 20 s, then the same again before giving up. Now one wait, the reason logged, and the player's own retry takes over.

# After 1.127.0

## ReplayGain over Samba: "read incomplete: 0 s of 782 s decoded" (screenshot 2026-11-29 14:07, Access SMB)
- The 97 % check (1.126) now catches it over Samba too: the songs were measured from a copy on the phone that decoded almost nothing — the same fault that wrote +15 / +30 dB before 1.126 (measured on near-silence). The copies pass their size and sampled-content checks, so the cause isn't certain yet.
- **Now:** a copy that decodes short is never used again for that song — the next try reads the song straight from the server (Samba), so the scan can still succeed. And the failure message says exactly what happened: where it was read from (copy and its size / server), the decoder, rate / channels / sample format, how many packets went in and up to what time, how many came out, and whether the end was reached — so one error log shows the cause.
- **Found (error log 14:10, 1.127):** the phone's log has "MediaCodec: Released by resource manager" during the scan — with four songs decoded at once, Android took decoders back in the middle of songs, and they stopped as if the song had ended. That is the "read incomplete" over Samba and over SFTP alike, and before 1.126 the gains of +15 … +43 dB (measured on a second or two). **Now:** one song decoded at a time; a decoder that says "end" long before the input does counts as stopped by Android and the song is tried again; values kept in the app over +14 dB are dropped once more and measured again.
- **Several songs at once again, balanced (requested 14:15, replaces "one at a time"):**
  - one shared queue in list order (the song playing first); each decoder slot takes the first song whose sound is ready — a phone song, or a network song already copied — so no slot waits for a download while another song could be measured;
  - decoder slots adapt: 2 to start; when Android takes a decoder back (its error, an early "end", or no answer for 15 s) → one slot fewer (down to 1) and that song goes back to the front, measured again (not counted as a failed try; 5 times at most); 8 songs in a row measured well → one slot more (up to 4, never more than the phone's cores − 1). Each take-back is in the ReplayGain log with the slots left;
  - downloads stay one at a time ahead of the decoders, at most 500 MB of copies on the phone; a copy that decoded short is read from the server next time; the scan page says how many are measured at a time.

# After 1.128.0

## The real cause of "read incomplete" (scan result 2026-11-29 14:26, 1.128's diagnosis)
- 1.128's message showed it: "c2.sec.flac.decoder … input 4 packets to 0 s; output 4 buffers; end of stream" — read from the server as well as from copies. The phone's file reader handed the decoder only the first 4 frames (the quiet start of the song) and then said "end": Samsung's FLAC decoder gives small input buffers, and the first real music frame didn't fit, which the reader reports as the end of the file. So the copies were fine all along; the decoder's buffers were too small (this is also what measured the +15 … +43 dB values on a few quiet frames).
- **Now:** the decoder is asked for input buffers of at least 1 MB; every frame is read into the app's own 8 MB buffer first and checked against the decoder's (a frame that doesn't fit is a clear error, never a silent "end"). The same larger buffers for the Sound check's decoding and the radio recording's conversion.

## Folder of the song playing not found (ReplayGain log 14:22: "Folder of Sinnerman: 0 songs found, folder muzica_flac/")
- The folder worked out from the song's address didn't hold the song, so the automatic scan had nothing to measure. Now the song's noted folder is tried too, and the song itself is always measured; the log line also gives the song's address and noted folder.

# After 1.129.0

## ReplayGain: Android's file reader gives up on these files — libVLC measures them (scan result 2026-11-29 14:35)
- With 8 MB buffers (1.129) it's still "input 3 packets to 0 s … end of stream": it isn't the decoder's buffer, Android's own file reader stops after the first frames of these FLAC files (from the copy and from the server alike). libVLC — the player — plays them fine.
- **Now:** when Android's reader stops short, the song is decoded by libVLC instead, as fast as it can, into a 16-bit WAV file in the phone's cache (from the copy already on the phone, else straight from the server), measured from that file and the file deleted. It must also cover at least 97 % of the song, or it's a failure that names both reasons. Songs Android reads whole are measured as before.

# After 1.130.0

## libVLC measuring for phone songs too (asked 2026-11-29 15:06)
- The libVLC fallback opened a phone song (content://) by its address, which libVLC can't always read. Now a phone song is opened through Android first and libVLC reads the open file (as the player does); file paths are given as paths. Network songs and copies as before.

## "Queue ›" shows the whole queue's length (requested 2026-11-29 15:17, song and video players)
- Next to Up next, "Queue › 3h 12m 05s" is now always the length of the whole queue (every item), not the time left — which showed "9 s" because most queued songs had no length noted.
- Each item's length: its own (folder listing / playlist), the tag cache, the player (once it played), else looked up in the background, one at a time — phone songs from Android's media library, network songs by libVLC reading their header (at home only; over the VPN nothing but playing). Found lengths are added to the tag cache. While some are still unknown, "≥" is shown before the total, which grows as they're found.

## Full-width tile buttons with thin frames (requested 2026-11-29 15:20 / 15:24, mock-up approved: filled tiles; not the player commands)
- **Library · Playlists · Settings** (Library and Playlists pages): three equal tiles across the whole width, height and letters worked out from the screen (about 7 % of its height, 48–80 dp; upright and sideways), each with a thin frame; the page you're on tinted and framed in the accent colour.
- **Song and radio players, the rows that aren't playback commands:** the two other players (Songs / Radio / Video) as equal tiles with the output on the right in a wider place (upright); Sequential / Random · Repeat · RGain as three equal tiles (lit in the accent colour when on, touch guard kept); under "Up next", **Save queue** and **Queue · total** as two tiles. Every tile has a thin frame; text shrinks to fit a narrow tile.
- Unchanged: ⏮ ⏯ ⏭, −10 / +10, Sleep, sine / reset, sliders, titles, picture; the video player; the sideways header row (one fitted row as before). The Library bar is not added to the players.

## The sun button: screen-on as a real switch (requested 2026-11-29 15:28)
- The sun on the song, radio and video players' header is now a button, always shown there: in the accent colour while the screen is kept on; a tap turns keeping the screen on off (the screen times out as the phone's setting says) and the sun goes grey; another tap turns it back on. A short note says which. The choice is kept, also after restarting the app.
- The full-screen visualisation and full-screen clock still keep the screen on whatever the button says. Drawn by the app (was an emoji, which can't change colour).

## Library / Playlists header and tab order (requested 2026-11-29 15:31)
- Header row: the Settings symbol first on the left, a little bigger; then back (when there's a page behind), the output, the page's own buttons (▶ Audio / Video, +, ⋮); the power (Exit) always last on the right — on Playlists too. (The players already end with it.)
- Library tabs in this order: Internal · Songs · Radio · LAN · Internet — the same with the Video switch (Songs becomes Videos).

## Permission switches that act, and an Android permissions page (requested 2026-11-29 15:40)
- **Battery unrestricted** (Alarm clock → System) and **Android lets the app run in the background** (Playback & gestures): once the app is already unrestricted, Android ignores its own question, so the tap did nothing. Now the tap opens the app's page in Android (battery there), where it can be set back; when not unrestricted it still asks. Exact alarms and Full-screen alarm fall back to the app's page where Android has no page of their own. The switches read Android's state again when you come back.
- **Settings → Android permissions** (new page, in the main list and in the links order; listed one by one 15:52): every permission the app uses, one row each with its Android name — Notifications, Music (audio files), Videos, Storage (Android 12 and older), All files access, Phone music folders, Nearby devices, Bluetooth (Android 11 and older), Exact alarms (Android 12), Alarms and reminders, Full-screen notifications, Battery unrestricted, Read / Write calendar, Approximate / Precise location, Screen saver, Internet, Network state, Wi-Fi state, Wi-Fi multicast, Background service, Media playback and Data sync services, Keep awake, Start after a reboot, Vibration. Each has what it's for, a switch showing Android's state now (the same action as its row elsewhere: asks, or opens Android's page), "If not granted: …" — what is lost without it — under it, and "Not used on this Android version" where it doesn't apply. On top, the count: "N granted / M not granted" (rows not used on this Android version counted apart, 15:59); a tap on "not granted" scrolls to the first permission not granted and lights it for a moment (16:00); a double tap anywhere on the page scrolls back to the top, and the next tap on "not granted" goes on to the next one not granted (round to the first after the last, 16:01). No "granted at install" group. The rows also stay where they were; all in the settings search.

## Settings pages reorganised (settings review, applied 2026-11-29 15:40)
- Removed "Automatic scanning" and "Watch folders for changes" (nothing used them).
- Auto-rotate set once, in Look → Sizes and spacing; Video → Rotation shows it and opens Look.
- Renamed: "Keep playing when the app is in the background"; "Android lets the app run in the background (battery)".
- Preamps named by what they cover: "Preamp – all sound" (Audio, says it adds to the others), "Preamp – this device" (per output), "Preamp – this song" / "Preamp – this station" (player menus); also in the sound details.
- "Visualisation full-screen brightness" and "Clock full-screen brightness" (one search entry each).
- Each colour picker is titled with what it colours (accent – files / radio, switch on / off, floating button, clock on the video, scrolling name).
- About and licences on the main Settings page: version, libVLC, the MP3 encoder (moved from Radio).
- "Use the library root again" says it forgets the chosen folder.
- One page **Network, NAS and VPN**: your shares (each opens its card; Add a share), VPN, SMB1, Song links (Spotify). Old VPN links open it.
- **Look** in subsections: Sizes and spacing (Auto-rotate, scroll bar, button size, plus Text size / Page titles size / Vertical spacing moved from the main page, list row spacing), Players, Floating button, Pop-ups and menus, Colours, Alarm rows, Scrolling names (all 7 autoscroll speeds; Video, Radio and Library link there), Order of the Settings links. The main page keeps Touch guard, the wizard and a link to the sizes.
- Audio links to Sound check (in Logs). Logs → Player: "Playback events: skips, output changes, volume resets, restarts". Automatic ReplayGain: "with the VPN on, nothing is scanned (done at home)". Home NAS through the VPN: only playing (and album pictures on Wi-Fi).

# After 1.131.0

## Buttons as tall as their text (requested 2026-11-29 16:19, screenshot of Sequential / Repeat / RGain)
- Everywhere in the app a text button is now as tall as its text plus a small padding — 6 dp above and under, 12 dp at the sides — the same in every section, on the players and on every page (it was up to 64 dp on the tiles, at least 40 dp on Android's own buttons).
- Tiles (Library · Playlists · Settings, the other players, Sequential / Repeat / RGain, Save queue / Queue · total): one text size for the whole app (15 sp); a row whose labels don't all fit shrinks them together, so the tiles of a row always have the same text and height (no more one tile with smaller letters, cut with "…").
- The same padding on the choice pills, the app's text / filled / outlined buttons (dialogs, Reset …), the wizard and help header buttons, the location cards' buttons, Save, Empty queue, the output pill, the video sync buttons and the buttons under the video (their height now follows their text).
- Unchanged: round symbol buttons (play, ⏮ ⏭, sine, clock …), the big alarm-system button, the video's sideways side columns (they share the screen's height).

## Pop-ups and helpers over the item pressed (requested 2026-11-29 16:23)
- Every question / confirmation pop-up, every helper and every long-press menu now opens above the item pressed (its bottom just over where the finger touched); it goes under the item only when there's no room above, and in the middle when there's room neither way. Pop-ups that open by themselves (not after a touch) stay in the middle. Menus open above the row they belong to (their left edges lined up), under it only when there's no room.

## Buttons on one line, long press shows the whole text (requested 2026-11-29 16:25)
- A button's text never takes more than one row: pills and tiles shrink their text to fit, then end with "…"; the app's text / filled / outlined buttons scale their content down to fit; the other buttons (wizard / help headers, Save, location card buttons, video buttons) stay on one line.
- A long press on such a button shows its whole text in a short note at the bottom — unless the button has a helper of its own on long press (that still shows).

# After 1.132.0

## Sliders in their own areas (requested 2026-11-29 18:50, screenshot of the JBL Flip 4 controls)
- Settings with a slider that had the name squeezed on its left (broken over two or three rows) and the value on its right now have an area each: a framed box with the name (on as many rows as it needs) and the value on the first row, the slider under them across the whole width.
- Where: each output device's Preamp, Loudness, Treble, Loudness flat from and Balance (Settings → Audio → Per output device, and the Sound output sheet; Balance's L and R under the slider's ends, a tap on its value centres it), the Sound output sheet's Volume, the alarm pages' sliders, the Visualisation page's sliders (brightness, amplitude, lava amplitude, sensitivity, bar thickness and the pattern sliders), and the subtitle Font size (Bold now on its own row).
- Unchanged: the sliders on the players (tone sliders, Hue/Sat over the video) and settings already laid out with the name above the slider.
- Slimmer (18:52): 4 dp above the name, the slider 24 dp tall (was 30), tight line spacing, 2–3 dp between the areas.

## Select all and Add all to queue in a song's menu (requested 2026-11-29 18:53)
- Inside a folder (phone or network), the long-press menu of a song or video has two more choices under Select…: **Select all** (every song, video and subfolder of the folder selected, with the usual selection bar: Play selected, + Queue …) and **Add all to queue (N)** (every song / video of the folder, in the list's order, added to the queue; the item playing goes on; a note says how many were added and how many were already in it).

## ReplayGain scan menu defaults (requested 2026-11-29 18:56)
- The "ReplayGain scan…" window now opens with: **All files** in the folder (when the song's folder has others; else just the file), **Per file (track gain only)**, and **Re-scan files that already have tags** ticked. Each can still be changed before starting.

## ReplayGain report lists every item (requested 2026-11-29 18:58)
- After every scan started by hand, the report pop-up opens and lists every item of the scan with its result — the value measured and where it went (written to the file / kept in the app) in the accent colour, items already tagged and left as they were, problems in red — not only the problems. "Open scan page" stays.

## ReplayGain of the next song, ahead (requested 2026-11-29 19:01)
- While a queue plays, the next song is checked a few seconds after each song starts; when it has no ReplayGain, the automatic scan of its folder (the album, disc folders included) starts in the background before it's reached. After the queue was changed by hand (added, removed, moved, Play next, album added, Random / Sequential), the check waits until 20 s after the last change. Only with "Automatic ReplayGain for folders" on; over the VPN nothing (only playing). Each such start is in the ReplayGain log.

## The place being browsed is lit (requested 2026-11-29 19:03)
- On the Places row above folder lists, the place being browsed — 📱 Phone, 💾 SD card or the network location actually in use — is always lit in the accent colour (tinted, framed, bold).

## A file opened from another app (reported 2026-11-29 19:06 / 19:07)
- It's looked up in Android's media list (by its path, or its name and size) and played as the phone file it is: 📂 Browse opens its folder, and its per-file choices work.
- The song queue isn't lost: what the players had is kept first, and the Songs (Radio / Video) button brings back that player's whole kept queue — playlist, place and order, also after an Exit — and plays on.
- Rotate on a phone video now turns the picture: the video view itself is turned (drawn in a TextureView while turned, which can be turned; the normal view can't), laid out with width and height swapped so the turned picture fills the area. libVLC's turning filter isn't used any more.

## Audio sync per Bluetooth device (requested 2026-11-29 19:08)
- The value set with Audio/Sync on a Bluetooth device is that device's: every video played on it starts with it, kept across restarts, until it's changed by hand again on that device (no per-video values over it). Other outputs keep a value per file.

## Pop-ups never under the hand (reported 2026-11-29 19:14)
- A pop-up or helper opened by a touch gets at most the room on the larger side of the touch: above it whenever it fits there, else under it; when it's taller than that room it shrinks and its text scrolls — it no longer falls back to the middle of the screen, under the finger.

# After 1.133.0

## Android 12: started again after Exit when the connection changed (reported 2026-11-29 19:28)
- **Cause:** going from Wi-Fi to mobile data (or between any networks), the mobile network sets the phone's time / time zone, and Android tells every app that listens for that — the app listened (to set its alarms for the new time), so Android started it again after Exit.
- **Now:** the time / time-zone listener is its own part of the app. On Exit it's switched off for Android when no alarm needs it (no alarm on, no short alarm on), so a connection change can't start the app; opening the app switches it on again. With alarms on it stays (they must follow a new time zone), but a start by it with nothing open or playing sets the alarms and closes the app again within 1.5 s.
- Checked for every other way a connection change could start the app: nothing else listens for network changes from outside the app (the network watchers live only while the app runs).

## After Exit, only Open with (and alarms) start the app (requested 2026-11-29 19:30; alarms kept, answered 19:30)
- After Exit the app is started only by opening a file with it ("Open with") or by opening it yourself — and, while an alarm or short alarm is on, by that alarm's time (and a phone restart / time change, to set it again).
- Exit switches off for Android every other part that could start it: the playback service (and its media-controls resumption), the ReplayGain service, the clock screen saver, and — when no alarm is on — the time / time-zone listener, the alarm timers' receiver and the alarm service. Opening the app (any start) switches them all on again.
- A start only to set the alarms again (phone restarted, app updated, time / zone changed) with nothing open or playing closes the app again after 1.5 s.

## Video brightness in step with the phone (reported 2026-11-29 19:39)
- **Why:** the swipe set the app window's own brightness (which locks the phone's slider: "controlled by the app"), started from 50 % whatever the phone was at, and counted in straight percent of the panel, while the phone's slider follows Android's brightness curve — so 100 % in the app looked like ~70 % on the phone.
- **Now:** the swipe starts from the phone's level now and counts on the phone slider's own scale (Android's curve), so the % shown is the phone's %.
  - With **Modify system settings** allowed (new row on Settings → Android permissions): the swipe sets the phone's own brightness — nothing locked, the phone's slider moves with it and keeps it (auto-brightness is switched to manual when the swipe is used).
  - Without it: the swipe brightens only the app's window, and that's dropped as soon as the phone's brightness is changed (the phone wins) and when the video player closes; a hint says once how to allow it.

## Back from a video: the start volume (requested 2026-11-29 19:40)
- Going from the video player to the song or radio player (the player buttons, or anything that starts a song / station after a video), the volume goes back to Settings → Audio → Start volume on the output in use (on an output picked in the app, through the app's own volume). Not while an alarm rings. Written to the Player log.

## Short alarms: players paused, sound made sure (reported 2026-11-29 19:42)
- While a short alarm sounds, every player is paused: the app's own (it goes on where it was when the sound ends) and other apps' (Android's "pause for a moment" instead of "play lower").
- The sound: the music no longer plays over it; the player's volume is full; if Android's media player can't play the chosen sound, the default notification / alarm sounds are tried, then Android's own ringtone player on the alarm stream. Every ring is written to the Alarm log with the sound used and the phone's alarm volume ("… of …"), or why nothing could be played — an alarm volume at 0 is said there too.

# After 1.134.0

## Visualisation ahead of the sound (requested 2026-11-29 20:37 / 20:40: forward only)
- The visualisation can be moved ahead of the sound, to bring the pictures in step with what's heard (on Bluetooth the sound comes later than the phone sends it): it reads the sound queued in the app's sound engine for the coming moments. Only the pictures move (spectrum / analysers, lava, MilkDrop, the level meters); the sound isn't touched.
- Set with a sideways swipe on the visualisation in the player's picture place (right = further ahead; a note shows the value and how much sound is queued now), or Settings → Visualisation → "Pictures ahead of the sound" (0 – 3000 ms, 10 ms steps; same value). Kept per output device. Helper on a hold.
- The most it can be ahead is the sound already queued (shown under the slider — on music the largest output buffer the phone allows); beyond that it makes no further difference. App's own sound output only.

## Video Audio/Sync: 0 – 3.00 s (requested 2026-11-29 20:44)
- The Audio/Sync bar's slider now goes from 0 to 3.00 s (was 2.00 s) across the whole width, still in 0.01 s steps.

## Screen-on sun: bright orange, 20 % bigger (requested 2026-11-29 20:45)
- The sun button on the players' headers is bright orange while the screen is kept on (grey when off, as before), and 20 % bigger.

## Settings sliders for both "sound forward" values (asked 2026-11-29 20:47)
- Visualisation: Settings → Visualisation → "Pictures ahead of the sound" holds the same value as the swipe on the visualisation (per output device).
- Video: Settings → Video → new section "Audio sync (Bluetooth)": one slider per Bluetooth device (those with a value, and the one in use), 0 – 3.00 s, the same value the player's Audio/Sync bar sets; a change applies at once to a video playing on that device; a tap on the value sets it back to 0.

## Rotate left a still picture on screen (reported 2026-11-29 20:49)
- Turning a video switches it between the normal video surface and the one that can be turned; the one not in use kept showing its last frame over the picture until the player was left. Now only the surface in use is shown (the other is hidden at once), on every switch: Rotate, back to 0°, the next video, the view coming back on screen.

# After 1.135.0 (requests of 2026-11-30 15:33)

## No old-level sound when the output changes
- When the sound moves to another output and the start volume is set there, a short bit was heard first at the old level. Now the app's sound is silenced at once (0.4 s; 0.7 s for an output picked in the app), the volume set, and the sound comes back at the new level. Output changes are noticed within 0.7 s (was 1.5 s).

## RGain button: Track → Album → Off
- The player's RGain button has three states in turn: "RGain: Track", "RGain: Album", "RGain: Off" — used as chosen. Going to Album on a song that has only a track value: a short pop-up says the album value doesn't exist (the track value does) and the button goes straight on to Off.

## Buttons keep their design in every state
- Tiles are sized for the longest label they can show, so switching (RGain: Off, Random / Sequential, Repeat: One / All, the queue length) never changes the size of the row's tiles. Pills keep one text weight in every state (selected or not), so they don't change width when picked.

## ReplayGain: album values too
- Every scan now also gives the album value to the songs of the same album (by their tags) — "Per file" with more than one song measures track gain for each and album gain per album; the automatic folder scan does the same. The automatic scan starts only when a song has no TRACK value (a missing album value alone doesn't start it).

## Short pop-ups follow Look → "Short pop-ups stay for"
- The automatic ReplayGain result, the "ReplayGain wasn't written" note, the VPN / NAS notes, the sleep note, the hints on the players and the visualisation notes all stay for the time set there; the app's other quick messages (copied, added to the queue, deleted, saved …) now use the same short pop-up instead of Android's fixed-time toast.

## ReplayGain of an album from the player did nothing
- Long press on the album name → Scan: with "Re-scan files that already have tags" ticked, network songs measured in the last 10 days were still left out — so a recently scanned album was dropped whole and nothing started. Now they're measured again as asked; when nothing is left to scan a short pop-up says why.

## Visualisation ahead: per device and pattern, with a switch
- The value is kept for each output device and each visualisation pattern, across Exit and restarts, until changed by hand. Settings → Visualisation: a switch "Pictures ahead of the sound" (on by default) and, while on, the slider showing the value for the output in use and the pattern shown. A swipe on the visualisation switches it on if it was off.

## Alarm screen: no Close; the wake check decides; snooze leaves the screen (requested 2026-11-30 15:44)
- The Close buttons are gone from the alarm screen.
- Wake check (after Stop): "I'm awake" leaves the screen and the check goes on in the background — moving the phone (or unlocking it, the charger, headphones) ends it; no sign by the end → "Are you awake?" (30 s, vibrating) on the same screen, then it rings again there. A tap on "I'm awake" (screen or notification) no longer ends the check by itself; in "Are you awake?" the tap still answers it.
- Snooze: the alarm screen closes and what was on screen before comes back; the alarm screen comes back on top when it rings again (the notification keeps Dismiss / the snooze time meanwhile).

## New app icon (requested 2026-11-30 15:49 – 15:55, mock-up approved)
- The dark background has a rounded white 1 px frame just inside its edge (rounded like the home screen's icon shape); the orange triangle has a black outline and an orange outline around it.

## Add all to playlist / queue from any song's menu; playlist list scrolls (requested 2026-11-30 16:43)
- Long press on a song or video in a folder, the Songs list, the Videos list, a playlist or the queue / Up next: "Add all to playlist… (N)" — every file of that list, nothing to select first. "Add all to queue (N)" too (folders already had it; not in the queue itself).
- The Add to playlist window: the playlists scroll inside it, so every one can be reached; the new playlist name and Create stay below.

## App icon fixed on the home screen (2026-11-30 16:44)
- The phone put the icon, shrunk, on a white plate. It's now an adaptive icon: the phone's own icon shape is the dark background, the rounded white frame sits inside it, the triangle in the middle. Also used for themed (single-colour) icons on Android 13+.

## Delete a playlist from everywhere it's shown (requested 2026-11-30 16:47)
- Playlists page: long press a playlist → "Delete playlist…". A playlist's own page: ⋮ → "Delete playlist…". The player's "Playing from" window: "Delete…" next to Play / Random / Load. The Add to playlist window: long press a playlist.
- The same question each time ("Delete "name"? N items"); only the list goes, the files stay. A short note confirms it.

## Scrolling everywhere, upright and sideways (requested 2026-11-30 16:49 – 16:50)
- Every pop-up window: the part between the title and the buttons scrolls when it's longer than the room — the buttons stay in view. Sideways (little height) nothing is cut any more. Windows with a list of their own keep scrolling that list as before.
- The pop-ups that used Android's standard window (alarm settings, the setup guide, the exit question, some ReplayGain and subtitle windows …) now use the app's own: placed over the item pressed, above the keyboard, and scrolling like the others.
- The "ReplayGain added" and "ReplayGain wasn't written" notes scroll when sideways.
- Alarm screen (16:54: resize, not scroll): when the clock, name and buttons don't fit — sideways, a short screen, the half screen while it flashes — they're drawn smaller, all of them, centred and still using the full width; never scrolled, never cut. When they fit nothing changes.
- Already scrolling, checked: the menus opened by long press (they use the larger side of the touch and scroll), the players, Settings pages, the lists.

## Scroll bar everywhere something scrolls (requested 2026-11-30 17:08)
- Every pop-up window, information pop-up, long-press menu and submenu, and every page that scrolls (Settings, alarms, help, the player's page …) shows the Songs list's scroll bar on the right while there's more to see: the width set in Settings; drag along the right edge to jump anywhere (accent colour while held). A tap on the edge still goes to what's there.

## Repeat: All / One / Off (requested 2026-11-30 17:14)
- The song player's Repeat button goes All → One → Off → All. All: the queue goes round (as before). One: the item plays again. Off: playback stops after the last item of the queue (⏭ on the last item still goes to the first). All and One in the accent colour, Off plain. The setting you had stays (All or One).

## Buttons look like buttons, everywhere (requested 2026-11-30 17:25 – 17:26, mock-up approved)
- Every button has a body: a slightly raised grey fill, a very thin edge (half a dp — never under one pixel, so it never vanishes on any screen) and a faint shine along the top. The window buttons (Cancel, OK, Delete …), the round symbol buttons (⋮ ✕ ← …), the symbols and words that were only coloured text (✕, ⚙, +, ‹ ›, ▲ ▼, "Search again", "Contents", "How to get them?" …) and the setup guide / help / Save buttons all have it now.
- Five states, the same everywhere: Normal (can be pressed, off) · Active (on / chosen now: thin accent edge, accent tint — Random, Repeat All / One, RGain, chosen choices, a favourite ★) · Main (solid accent: the main action) · Danger (thin red edge, red text: Delete, Drop, Clear, Remove ✕) · Inactive (no fill, dashed edge, faded text: can't be pressed now — ▲ ▼ with one result, ⏮ ⏭ with one item, Add selected with nothing picked, Continue without a valid time, disabled window buttons …).
- The player's round buttons and the buttons over the video keep their own look with the same very thin edge.
- Small or low-resolution screens: the space inside and between buttons shrinks with the screen width (never bigger than before); texts shrink to fit one line; symbol buttons keep their touch area.

## The smallest symbols doubled (requested 2026-11-30 17:31)
- Every symbol shown on its own at 16 sp or less (or at the default text size) is twice as big: ✕ (search bars, queue and Up next rows, sources, settings search history, panels), ▲ ▼ of the search bars, 🔍 🔎 📁 📂, ⬆, ↺ (tone reset), ▤, ⚠, the ▶ and ✓ marks of the folder and video lists. Labels that start with a symbol and go on with a name keep their text size.

## The app's main colour everywhere (requested 2026-11-30 17:34)
- Window buttons whose label had no colour of its own (Cancel, Close, Back …) now use the app's main colour, like OK / Create; red stays for Delete and the like, faded for inactive ones.
- The playback notification's colour follows the main colour set in Settings.
- (17:35) Everything follows the main colour set in Settings → Look: also what sits outside the pages (help pop-ups, the short notes) and the playback notification. The alarm screen keeps its yellow (Stop …) (17:40). The keep-screen-on symbol (bright orange) and the background-work button (red) stay as they were (17:37). The radio player keeps its own main colour when one is set for it. Colours that mean something (red for delete / errors, the green ✓ of notes, yellow → red of a recording) stay as they are.
- (17:42) Radio and video players too: the big ▶ / ⏸ buttons (song, radio, video) have the main-action body, the sine and tone-reset buttons and the jump-to-time ▶ a very thin edge, the video's jump-to-time digit keys, the subtitle results and folder rows, the sync panel's switch, the queue's Empty (red) and Save buttons the new body and states. Video overlay buttons keep their see-through look with the thin edge.

## Never twice in a list, silently (requested 2026-11-30 17:44 – 17:45)
- Whatever adds to a list, a duplicate never gets in, and nothing is said about it: a playlist holds each file once (a .cue track by its own start), a new playlist with a name already used joins the existing one, a station is kept once (by its address), a folder once in a library's folders; the queue already took each item once.
- (17:48) The note after adding says what was added and how many duplicates were left out (17:49): "8 added to the queue · 4 duplicates not added"; all of them duplicates: "4 duplicates not added" — for the queue (song menus, folders, Songs list, playlists, album) and Add to playlist.

## Calls of any app pause the players (reported 2026-11-30 19:28)
- A WhatsApp call didn't pause the songs player: WhatsApp (and other call apps) may only ask the other apps to lower their sound, which the app ignores for notifications. Now a call pauses: when a call app asks for the sound, and also when the phone is in a call (ringing, phone call, voice / video call of any app) — checked once a second while something plays (Android 10 doesn't announce it).
- When the call is over, playback goes on where it was — not if you paused by hand meanwhile. Pressing play during a call plays (that call doesn't pause it again). Each call pause is written to the app's log.

## Just the symbol on two buttons (requested 2026-11-30 19:59 / 20:02)
- The alarms page ⚙ and the ⋮ of each item in a playlist (song and radio playlists) show only the symbol, no button shape. All other buttons keep the button body.

## Snoozed alarm: the screen can be opened again to stop it (reported 2026-11-30 20:04)
- After Snooze, opening the alarm screen again (the banner on top of the app, the notification) closed it again after a moment, so the snoozed alarm couldn't be stopped. Now the screen goes away only right after Snooze is pressed on it; opened again while snoozed it stays, showing "Snoozed until …" and Dismiss alarm (with the pattern, when one is set).
- (20:05) Android's bottom button bar is hidden while the alarm screen shows, so nothing covers Stop / Snooze (the status bar stays); a swipe up from the bottom brings it back for a moment.

## ReplayGain scans and indexing survive a lost connection; Pause / Resume (requested 2026-11-30 20:07)
- ReplayGain scan window: **Pause** while it runs; **Resume** while paused (a line says why it's paused). Paused by you, it waits for you; Wi-Fi coming back doesn't start it.
- Pausing keeps exactly what's left: files not done yet, and every song of an album not finished (its album value is measured over the whole album again); what was written stays. The queue name says "… — N of M left".
- Kept on the phone: the scan in progress (what's left of it) and the waiting scans are saved as it goes — closed app, killed app or restarted phone, they're back in the queue and go on by themselves about 20 s after the app starts (not if you had paused them).
- Connection lost (no network, or Wi-Fi gone for home-network work): a scan reading network files, and indexing of network folders, pause instead of failing file after file; back on Wi-Fi they go on (indexing resumes at once, not in 5 minutes).
- The server stops answering mid-scan (NAS off, router down): the scan pauses, kept, and goes on by itself when the server answers again (checked every 30 s) — or press Resume.
- Indexing already kept what it had read when interrupted; it now also goes on as soon as the connection is back.

## The player's buttons in the app's button design; no scroll bar on the players (requested 2026-11-30 20:10)
- Song and radio player: the clock ⏰ and visualisation buttons (active when on), ⏮ ⏭ (inactive — dashed, faded — with one item), −10 / +10, the sine button, the sound-reset button (red while it flashes), Sleep (solid when set) and the NAS / VPN chip have the app's button body and thin edge, with the same states as everywhere.
- The song and radio players' page has no scroll bar any more (it still scrolls); every other page keeps it.
- (20:12 / 20:14) The player's sections never touch, in any order set in Look: always the same 6 dp between two sections shown, nothing for a section that shows nothing (Sleep no longer touches the Playlist button). The gap set in Look stays between the lines inside a section.
- (20:19) A button is never made taller than its text and the small padding, whatever is around it (a taller neighbour, a stretched row or column, a height set for the space): it keeps its height and sits centred. Pills, tiles, window buttons and Sleep.

## Fixes of 1.139.0 (reported 2026-11-30 20:29)
- The title block (song name, NAS chip, ReplayGain line) stayed in the middle of the page while the rest scrolled over it: it again stays at the top under the header once scrolled up to it, drawn over what scrolls under it (the new section spacing had changed where it measured itself).
- The ↺ (this song's own sound values) beside Loudness / Treble / Preamp was cut — the symbol doubling made it too big for its circle; back to its size.
- (20:37) Preamp has its ↺ on the right like Loudness and Treble: brings back this song's / station's own preamp (dimmed when none is saved); Loudness and Treble aren't touched by it.

## Player scrolling fixed (reported 2026-11-30 20:41 / 20:42)
- 1.139–1.141: the song player broke when scrolling, and on the radio player the clock came back drawn under the alarms and the buttons. The cause was the section spacing of 20:14 (each section wrapped on its own). The sections are back straight in the page; the constant small gap (6 dp, never touching, none for a section that shows nothing) is now the page's own spacing. The title block stays at the top again, the clock / picture hides and comes back as before.

## Settings pages (requested 2026-12-06 01:49)
- Every settings sub-page has a gear in its header (after Home) straight back to the main Settings page.
- The app's version is on top of every settings page, at the right of the title ("v1.143.0").
- About and licences shows the real installed version (it said 0.3.0); logs, reports and the cover lookup use it too.

## Songs and radio keep their own queues (reported 2026-12-06 01:49)
- A song played from search while the radio played took all the radio stations into the songs queue. Now a song played while the radio (or a video) plays starts in the songs player's own queue — its kept queue with the song after its place. Play next / Add to queue of a song while the radio plays add it to the songs queue, the radio playing on untouched (and the same for stations / videos the other way).

## Notifications: pause, then back as it was (requested 2026-12-06 01:49)
- Another app's notification sound pauses playback; after it, playback comes back on the same output device (the one picked in the app, e.g. the phone speaker while Bluetooth is connected) at the same phone volume. (Before: the sound jumped to Bluetooth and back.)

## Hi-res files from a network share (reported 2026-12-06 01:49)
- A 176.4 kHz / 24-bit FLAC (6 Mbit/s) from the router's SMB share stuttered. The SMB bridge now reads up to 8 MB ahead of the player, so a slow moment of the share or Wi-Fi isn't heard; and streams above 96 kHz are opened at half rate (176.4 → 88.2, 192 → 96 kHz) and converted in the app's engine (many phones convert such rates poorly in Android's mixer).

## Radio (requested 2026-12-06 01:49 – 01:50)
- A station whose sound stops (its buffer used up) waits and reconnects every 5 s before the next station of the list: Settings → Radio → "Wait before the next station", 5–30 s (15 by default).
- Library → Radio: Play on a search result or a favourite no longer opens the player — the page stays, and the station playing is marked (accent bar on the left, its name in the accent colour, "▶ playing"), so you can go on through the list and pick another.
- No mobile data while nothing plays: the recording kept for "Save this song" runs only while a station plays (or stopped less than a minute ago — a song being saved is finished); a station paused for more than a minute (by you, a call, a notification) closes its stream; Play starts it again, live.

## Treble band up to 20 kHz (requested 2026-12-06 01:53)
- The Treble band's frequency goes up to 20 kHz (typed, slid or dragged on the curve).
- The graph is drawn at the rate the sound engine filters at (the song's: 44.1, 48, 96 kHz …), so near 20 kHz it shows what is heard; a thick white curve shows the correction as set now (players' Treble + the output's own, at the volume now), with its value in dB.

## No coming back after Exit at battery levels (reported 2026-12-06 02:05, Android 12)
- After Exit the app was started again each time the battery reached a level. When Android starts the app by itself (nothing of the app asked: no alarm, no screen, no service) with nothing open or playing, it now closes again at once, quietly (a line in the app's log says so).
- In the background (nothing open, nothing playing) the battery rules show nothing, post no notification and close nothing; opened at 10 % or less, the message shows when the screen opens.
- ReplayGain scans kept from last time wait for the app to be opened before going on (a background start doesn't scan).

## Nothing playing: no internet traffic (requested 2026-12-06 02:10 / 02:14)
- While no player plays (paused or stopped), on any connection — Wi-Fi or mobile data — the app uses no internet: album pictures, the next song read ahead, station data and pictures, weather, subtitles looked up by themselves — all held. The one exception: searching internet radio stations (Library → Radio) works as usual. Starting to play lifts it at once.
- Paused, a station closes its stream at once (Play starts it again, live), and so does a song or video from the internet (Play goes on at the same place). The recording for "Save this song" stops a few seconds after the radio stops (a song being saved is finished).
- On mobile data, background work reading over the network (a ReplayGain scan, indexing, also of the home NAS over the VPN) pauses, kept, and goes on when something plays or Wi-Fi is back (checked every 30 s; written to the log).
- Your home network (192.168.x, 10.x …) isn't the internet: the rule doesn't touch it.

## Sleep timer keeps the app's clock screen saver (reported 2026-12-06 02:19)
- When the sleep timer closed the player while the app's clock was the screen saver (charging), the app's screen saver went away and Android's own one showed. Now the sleep timer closes everything else but leaves the clock screen saver as it is — it keeps showing, and it's the one Android uses next time too; the app's process ends by itself when the screen saver ends. (Exit by hand still switches it off until the app is opened again.)

## List rows: just the symbols (reported 2026-12-06 02:37)
- The small buttons in every list's rows (✕, ⋮, ★, ▶, ⓘ, ↻) no longer have a frame or background — just the symbol, still as easy to tap. Buttons outside lists keep their look.

## Timer on the clock (requested 2026-12-06 02:24)
- A small grey hourglass on the clock, always placed away from the hands (like the date and weather). Tap it: set a timer from 1 to 999 minutes (slider, −1 / +1, quick 5 / 10 / 25 / 30 / 45 / 60 / 90). While it runs, the time left shows under the hourglass (its sand runs down too); a tap gives +1 min, +5 min, Pause / Go on, Cancel timer, and a quiet notification counts down.
- At the end every player pauses (the app's and other apps') and the timer rings like Android's timer: a full-screen "Time's up" with Stop, +1 min, +5 min — also over the lock screen — and a notification with Stop and +1 min.
- Settings → Alarm clock → Timer: show the hourglass, the sound (timer beeps, the phone's alarm sounds, your own file or a song), volume, gentle start (0–30 s), rings at most (1–30 min), vibrate, play again after Stop.
- Works after Exit and a phone restart (Android's exact alarm timer).

## The clock walks around the screen (requested 2026-12-06 02:32)
- The charging screen saver clock and the full-screen clock (not the players' clock) move a few pixels now and then, turning slowly and bouncing off the edges, so over time they visit the whole free screen (less burn-in). Clock aspect → "Walk around the screen": step 2–15 px (default 4) and every 5–60 s (default 20). The full-screen clock is slightly smaller to leave it room.

## No yellow bar while snoozed (reported 2026-12-06 03:00)
- After Snooze the yellow bar no longer shows over the app's pages. The alarm's notification now says "Snoozed until HH:MM — Tap to dismiss the alarm"; a tap opens the alarm screen with Dismiss alarm. (The bar still shows while an alarm rings or checks you're awake.)

## Treble band graph and range (reported 2026-12-06 03:19)
- The "20k" mark now shows inside the graph (it was cut off at the right edge).
- The thick white "as set now" curve is always drawn — a flat line when the treble is at 0 dB.
- "At slider end (±5)" goes up to ±25 dB (was ±15); the graph's scale follows it.

## Hourglass clear of the hands (reported 2026-12-06 03:23)
- The hourglass could sit in the narrow gap between the hour and minute hands, touching one. It now goes out towards the numbers, where it is clear of both hands (their thickness counted) and of the date and weather, and stays put while it's still clear instead of moving every minute.

## Treble band graph fits the screen (reported 2026-12-06 03:43)
- The graph's height follows the screen's width (between 130 and 260 dp), so it keeps its proportions on any phone and sideways.
- Its lines, dashes and the frequency dot are sized for the screen's density, so they look the same on every phone.
- Frequency marks never overlap: when two would touch (12k and 20k on a narrow screen), the less important one is left out.
- (03:46) The graph's frequency axis is now linear, 0 to 20 kHz, with a mark every 2 kHz (0, 2k … 18k along the bottom, 20k at the top of its line so it never covers 18k). The treble region gets most of the width; dragging on the curve sets the frequency along the same axis.

## Radio after a long pause starts live (requested 2026-12-06 11:40)
- When a station is played again after more than 15 s of pause — paused by you, a call, a notification or another app — it always starts afresh: whatever was still queued for the output and in libVLC's buffer is thrown away and the stream is opened anew, so you hear the station live, nothing from before the pause. Shorter pauses go on as before. Logged in the Radio log.

## Volume chain rechecked (reported 2026-12-06 11:43)
- When a notification (or anything else) moved the sound to another output for a moment and back — Bluetooth → speaker → Bluetooth — the device could come back at the start volume instead of its own level: only one "level before" was kept, and the bounce overwrote it. Each output now keeps its own level for 2 minutes after it goes away, and gets exactly that back when it returns.
- Those kept levels are forgotten only on a deliberate reset (app start, the quiet time of "Reset volume after" over, back from a video), so an old level is never put back over the start volume.
- A device coming back is checked again 1.2 s later: if Android put its own remembered level back (Bluetooth absolute volume), the kept level is set once more. Every change is in the Volume log.

## The app no longer comes back after Exit (error log 2026-12-06 14:22)
- On Android 12 the app kept coming back a few seconds after Exit — each time closing again at once ("the playback service started again by Android"), sometimes ten times in a row. Every start of the app's process switched its playback and ReplayGain services back on, so a start of the service Android still had pending from before Exit went through and brought the app back. They're now switched on only right before the app itself needs one (playing, a ReplayGain scan) or when you open it.
- The radio recording's free-space limit ("recording limited to 30 %") is no longer an error (409 entries in the error log) and no longer pops up at every station start: it's noted in the log, and shown once per session only when it really shortens the buffer.

## Timer: the player is paused for the alert only (reported 2026-12-06 15:52)
- When the timer rang (also over the screen saver), the player stayed stopped afterwards — a station's stream is closed while paused, so it looked closed for good. Now the player plays on as soon as the alert is over: Stop, +1 / +5 min, or the alert stopping by itself; a station starts again live.
- Settings → Alarm clock → Timer: "Play again after the alert" (was "Play again after Stop"), now on by default.
- (15:54, songs player died when the timer rang) The timer's ringing service now always goes to the foreground first — Android ends the whole app when a service started that way doesn't — and logs it if the phone refuses. Its notification no longer shares a number with the "Next alarm" one (they replaced each other).

## Crash when a NAS folder doesn't answer (error log 2026-12-06 16:00)
- The app could crash completely (native crash in libVLC) a moment after listing a NAS folder ran out of time — e.g. when the NAS was slow to answer while the song's folder was being looked up. The app released libVLC's folder browser while libVLC was still busy with it. A listing given up on now leaves the browser alone until libVLC says it has finished, then releases it; anything it still reports is ignored.

## A NAS that stops sending files: on to the phone songs (reported 2026-12-06 16:03)
- The NAS could still answer the app's quick check (its network port open) while no longer opening or sending files, so it counted as on line and the player waited on its song forever. Now a NAS song that doesn't start within 20 s — or gives no sound for 20 s while it should be playing — marks that NAS as not answering for 2 minutes: its songs leave the queue and the next song from the phone plays. When the NAS answers again they come back to their places. Both steps are in the Player log.
- (16:06) When the NAS answers again, everything comes back at once: the queue gets its NAS songs back in their places (the song playing goes on), a NAS song that stopped on an error starts again where it was, a ReplayGain scan waiting for the NAS goes on immediately, and indexing that was cut or held resumes — one line in the Player log says so. While the NAS is held off, a ReplayGain scan pauses (kept) instead of failing file after file.
- (16:07) Settings → Network, NAS and VPN → Shares: "NAS off line for" slider, 30–300 s (default 120 s) — how long a NAS whose songs give no sound counts as off line before it's checked again. In export / import.
- (16:17, the same crash again in 1.148) The other place it came from is fixed too: looking up the length (or the tags, when indexing) of a NAS song that didn't answer in time released libVLC's object while libVLC was still reading it. Such an object is now left alone for 2 minutes before it's released.
- (16:29, the crash again in 1.149) Found for certain this time in the phone's own log: the folder reader given up on was freed by Java's memory clean-up while libVLC still used it. Such readers are now kept safely until libVLC is done with them. And the background length lookup of the queue's NAS songs rests 3 minutes after two reads in a row that didn't finish, instead of asking the stuck NAS every few seconds.

## Radio during a call; the app after Exit (error log 2026-12-06 17:34)
- During a call the radio's "no sound" watch reconnected the station every 4 seconds — it didn't know the station was paused for the call — and the call pause stopped it again at once (384 times in half an hour). The watch now leaves alone a station paused by anyone: a call, a notification, another app, the timer, or a paused stream that was closed. The log line says what kind of call it was (phone call, app call, ringing).
- After Exit the app could still come back for a moment: whatever started its process (Android, a broadcast, a timer) also loaded the kept queue, which started the playback service. After Exit the queue is now loaded only when you open the app, so nothing starts in the background.
- (18:12, installing another app "launched" the app) Android 12 sometimes starts an app's process by itself — after another app is installed, for its own housekeeping — without asking anything of it. Since 1.151 nothing of the app starts then (no player, no notification) and the process ends again; it now ends after 1.5 s instead of 3 s, and it's noted in the log as information, not as an error.
- (19:25) When the app's screen opens other than by a tap on its icon — a notification, "Open with", another app — the Player log notes which app asked and what for; after Exit it's an error entry, so it shows in the error log.

## No player notification from a background start (reported 2026-12-06 19:30)
- The app could appear in the background with its player notification on a paused station — e.g. when the phone reached 15 % battery — without being opened. Whenever Android started the app's process by itself (after closing it for memory, after an update, when power saving turns on …), the app loaded your kept queue, and that shows the player's notification. The kept queue is now loaded only when you open the app or ask for play (headset or Bluetooth button), so a background start shows nothing.

## After Exit, nothing starts without you (requested 2026-12-06 19:31 / 19:45)
- After Exit the app runs again only for something you asked for: opening it, an alarm or the timer you set (they ring as before), a player button on a headset, the clock screen saver, or the phone's time changing (to set the alarms again). Anything else that starts it — Android restarting a service, power saving at 15 %, another app being installed — makes it end again within a second, before anything shows; the log notes it as information.
- The app stays "exited" until you open it again, however long that takes (it was 24 hours). An alarm or the timer ringing meanwhile doesn't change that.

## You see every background start (requested 2026-12-06 19:55)
- Whenever the app's process starts in the background — not by you opening it — a quiet notification says "vlc interface started in the background" and, a moment later, what started it (an alarm, the timer, a player button, the screen saver, Android itself …). It stays while the app runs in the background and is removed when the app ends itself (an unsolicited start after Exit, nothing left to do, Exit) or when you open the app. One left behind by a process Android ended is removed at the next start. Tapping it opens the app.
- (19:58) The notification now shows always while the app runs ("vlc interface is running"; in the background with what started it) and disappears whenever the app ends — whoever ends it, Android included: it belongs to a small service that ends with the app.
- (19:59) Low-storage checks and switching between Wi-Fi and mobile data no longer bring the app up: every start, not only after Exit, ends within a second unless you asked for it (opening it, an alarm, the timer, a player button, the screen saver). A time change sent by the network only re-sets the alarms, then the app ends again.

## Your Preamp / Loudness right after a notification or another app's video (reported 2026-12-06 21:48)
- After a notification with sound or a video in the gallery, the sound could play for about 15 s as if Preamp and Loudness were at their defaults: the other app's sound left the app's own sound stream stuck, the app's "no sound" check found out only after a while and played through libVLC's output meanwhile (which treats those settings differently), then came back. Now:
  - when the sound was away for more than 2 s (a notification, another app, a call, a pause), the app opens its sound stream anew right before playing on, so a stuck stream isn't used at all;
  - the sound engine itself reopens a stream that takes no sound for a whole second;
  - the check looks every second and decides in 2 s (was 2.5 s / 4 s), and after a fall-back the app's own output is back within 0.3 s.

## prj007 0.2.0 — meters and 24-bit on the new engine (asked 2026-12-06 23:07)
- The stereo meters now move for songs on the new engine, in step with what you hear.
- New engine output: 24-bit (default — the song's full resolution through Preamp, Loudness, Treble and ReplayGain, as float) or 16-bit (dithered). Settings → Audio → Sound engine → New engine output; switching applies at once. The card shows what goes to the output now.

## prj007 0.2.1 — 24-bit fix (error log 2026-12-06 23:36)
- On the A56 the new engine's sound reached the output with the wrong timing on every song (the phone's decoder said 24-bit but most likely gave 16-bit). The samples are now checked before playing and read the right way; if the timing still disagrees, the engine drops to 16-bit for the rest of the run, at the same place in the song. Both are noted in the error log.
- Error logs from prj007 now say prj007 in their headers.

## prj007 — the name everywhere (asked 2026-12-06 23:47; not built yet)
- Everything in prj007 now says prj007: About, help texts, notifications, the screen saver ("prj007 clock"), saved files (Download/prj007: prj007-errors_…, prj007-log_…, prj007-setup_…).
- Still working with vlc interface: closing it when prj007 opens, your saved NAS passwords, and setup backups in both directions.
- After installing: pick the screen saver and any "Always open with prj007" choice again once if Android forgot them.- (23:52) No vlc interface names left in prj007 except where it closes vlc interface and reads its backups. Backups made by prj007 now say prj007 inside; ones from vlc interface still import.
