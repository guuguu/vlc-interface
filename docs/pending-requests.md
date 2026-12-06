# Pending requests (saved, not started — 2026-11-28)

Saved one by one as they come, to be done when asked ("comment" / go ahead).

1. **2026-11-28 01:09 — Several preset shares, some not reachable:** when several network shares (presets) are set up and some of them can't be reached, use only the reachable ones, and apply the "missing share" logic (NAS-offline handling: left out of queues / lists / searches, video queues kept with the pop-up, etc.) to the unreachable ones only — per share, not all-or-nothing.
2. **2026-11-28 01:09 — No spam of "NAS not found" messages:** show the NAS-unreachable message (NAS offline / NAS is inaccessible) at most once per session, and only while in Songs or Video — never while listening to the radio.
3. **2026-11-28 01:10 — Exit closes everything:** on Exit the app must close completely, with no notifications left behind (player, Up next, indexing, ReplayGain, problems …); only the alarms' notifications (next alarm, ringing / snoozed) may stay.
4. **2026-11-28 01:10 — No flashlight notification spam:** when an alarm rings with the flash light (Light blinking → Flash light), it must not fill the notifications with flashlight-related messages (e.g. the system's / camera's "flashlight on/off" or the app's own notes) — the blinking happens silently.
5. **2026-11-28 01:11 — Radio "no signal" watchdog still wrong:** the 5 s timeout for stations without signal is too short and not reliable — there was sound, yet the stations kept cycling with the same "station has no signal / no sound" error (on another network, still Wi-Fi). Needs a longer, trustworthy check (the detection gave false "no sound" while sound was playing).
6. **2026-11-28 01:11 — Throttle LAN transfers for ReplayGain and indexing:** RG scans and indexing must not take all the bandwidth nor 100 % CPU. While RG / indexing runs unthrottled, when the network transfer rate stays stable (within ±2 %) over 60 s, the app takes that as the network's maximum and from then on limits RG / indexing to 60 % of that detected maximum for the whole listening session. The traffic of radio stations and of the music / video being played from the network is not counted (neither in the measurement nor in the limit).
7. **2026-11-28 01:12 — Indexes and tone settings in export / import:** the export must also carry the locations' indexing results and the associated Loudness / Treble / Preamp settings (per song / station), and import them on reinstall or upgrade. No full re-indexing of the same locations after each reinstall — only a check and update (removing or adding what changed). At any time, restoring a backup must bring back the existing indexes for those locations as well.
8. **2026-11-28 01:12 — Start volume when the output device changes:** when the output device changes, lower the volume to the value set in Settings for returning after a pause in the play session (the Start volume used by "Reset volume after"). Add a setting for it (on / off switch) with a helper.
9. **2026-11-28 01:13 — Remember a share's IP addresses:** the IP addresses detected and first used for a share are saved; even when the share disappears (not found on the network any more), they stay visible and offered for connecting, with a message saying the address is no longer valid if the connection fails.
10. **2026-11-28 01:14 — Delete a network share:** offer the option to delete a network share (saved LAN / Internet location) from the app.
11. **2026-11-28 01:14 — Share back on line, app still says "inaccessible":** after a share lost the connection and came back, the app kept saying the share was inaccessible although it worked perfectly; only restarting the app helped. When a share comes back on line, the internal engine (network / libVLC / SMB state, caches, NAS status) must be restarted transparently so it's usable again without restarting the app.
12. **2026-11-28 01:15 — Helpers: once per session, and per-page switches:** when setting an alarm, helpers must appear once per session and that's it (not on every change). Create a page in Settings to enable / disable the helpers per settings sub-page (each sub-page — Audio, Video, Look, Alarm clock, Clock aspect, Visualisation, Library & files, … — with its own switch).
13. **2026-11-28 01:16 — Active state visible on the song player's buttons:** on the song player (front page), the Random, Repeat All and RGain (on track) buttons must clearly show when they're active — give them the app's main (accent) colour, as set for the other items, while on.
14. **2026-11-28 01:16 — Won't install on a Huawei (Android 12 / version 12.0.0.2):** the APK couldn't be installed, not even alongside / over the native VLC already installed; the message: "There was a problem parsing the package" ("A apărut o problemă la analizarea pachetului"). Find why (minimum Android version, CPU type the APK is built for, signature scheme, manifest features …) and make it install there.
15. **2026-11-28 01:17 — Reorder radio favourites on the player:** add the ability to reorder the stations in the favourite stations list on the radio player's front page (drag, like the queue).
16. **2026-11-28 01:17 — "Short notification alarms" (a second alarm list):** for daily moments (taking pills, doing exercises …), with a simplified setup:
    - not written to the calendar, not shown in front of the player;
    - a short vibration and a short Android notification sound; each rings once, and shows a notification on the screen and in the notification list (which can be swiped away there);
    - same setup logic as the main alarms (time, days / repetition …, simplified);
    - the list lives at the bottom of the global alarm settings page, as its own section named "Short notification alarms", with an enable / disable switch on each alarm like the alarms in front of the player;
    - advertised and linked at the top of every alarm settings page, with a link that jumps to that section.
17. **2026-11-28 01:18 — "Add album to queue" in a queue item's menu:** a long press on a queue item offers "Add album to queue": it inserts the whole content of the folder that song is in (its album) into the queue, without changing the item playing. When the album added is the one of the song playing, the play order switches to Sequential.
18. **2026-11-28 01:18 — "Open song folder" from a queue item doesn't work:** in the long-press menu of a song in the queue, "Open song folder" currently doesn't open the song's folder when no playlist is loaded. Fix it so it always opens the folder the song is in.
19. **2026-11-28 01:19 — Queue operations never interrupt the song playing:** any operation on the current queue (adding, inserting, adding an album, moving, removing other items, reordering, switching Random / Sequential …) must leave the playing song playing on, uninterrupted.
    - (01:19) Exception: on the radio player, choosing a station still starts playing it at once, as now.
20. **2026-11-28 01:20 — Choose between two connected Bluetooth outputs:** the phone can be connected to two Bluetooth audio devices at once, but neither the app nor Android lets me send the sound to a specific one. Make the app's output choice (Sound output sheet / output pill) list each connected Bluetooth device separately and play on the one picked.
21. **2026-11-28 01:20 — Radio player: clock doesn't come back after scrolling:** on the radio player, after scrolling down the front page, the clock doesn't come back the way it does on the song player. Apply the same rules on the radio player (hide while scrolled, come back after the set seconds). The visualisation already follows them there; check that the cover (station logo) and the clock do too, on both players.
22. **2026-11-28 01:22 — Disconnect idle Bluetooth audio:** when a Bluetooth audio device is connected, the app is in the background, and none of the app's players (songs, video, radio) has played anything for the last 30 minutes, stop the phone's Bluetooth connection to that audio device.
23. **2026-11-28 01:23 — Reload the last playlists after a phone reboot:** after the phone restarts, when the app is started, the last playlists / queues used (songs, video, radio) are loaded again.
24. **2026-11-28 01:24 — False NAS reachable / unreachable flapping:** while listening to a mixed playlist (NAS + phone songs), the NAS status kept switching between reachable and unreachable for no real reason, with all its consequences (the playlist's displayed content changing, the playing song skipped …). It's false. Check and add procedures to avoid it (e.g. never decide "unreachable" from one failed check, ignore checks while the network is busy, don't drop the playing item). The logs show a ReplayGain scan was running at those moments — likely the bandwidth / CPU it took made the checks fail; the throttling of request 6 should help.
25. **2026-11-28 01:25 — "Identify song" button (MusicBrainz), radio and song players:** a new button under the play button on the radio and song players, that identifies the song playing using MusicBrainz, run only by hand (tap):
    - if the first try gives no result, retry — at most twice in all;
    - radio: no pop-ups; the result (or no result) goes to a log record;
    - song player: the result is written into the song's tags; if the file already has a name (title / artist), ask whether to overwrite with a Yes / No pop-up — the pop-up closes on the answer, and if it isn't answered within its time-out nothing is written (time-out setting, default 20 s);
    - a section on the Radio settings page for it (the time-out setting included), with helpers.
26. **2026-11-28 01:25 — "NAS unreach" → "NAS unreachable":** replace the label "NAS unreach" on the song player's button, and everywhere it appears in the settings (and helpers), with "NAS unreachable".
27. **2026-11-28 01:26 — Sleep button moved; a "reset sound" button (mock-up first):**
    - move the Sleep button under the central play / pause button;
    - a new "reset" button, placed under the sine button (the one that jumps to the tone / audio-correction sliders), the same size and design as it, but crossed diagonally by a red line;
    - a slightly long press: Loudness, Treble and Preamp back to 0 and the sound profile kept for the song playing removed; a short press only shows a short helper for a moment;
    - show a mock-up when ready, before building.
28. **2026-11-28 01:27 — Guard against race conditions everywhere:** across the whole program, wherever a small delay (or a wait for the previous step to finish) is needed to avoid a race condition, insert it.

## Status — 1.93.0 (2026-11-28)
- Done: 1–13, 15–19, 21, 23–26, 28 (1.93.0); 14, 27, 29–39 (1.94.0).
- 27: mock-up approved 01:48 — done for the next release (after 1.93.0).
- 14: decided 01:56 — support Android 10 (request 29).
- 20, 22: dropped by the user (2026-11-28 08:35) — Android doesn't let normal apps do them.

29. **2026-11-28 01:56 — Install on Android 10 (for request 14, the Huawei):** lower the minimum Android version from 12 to 10 (minSdk 31 → 29) and guard the Android 12+ features so they're skipped or fall back on older phones: exact-alarm permission (not needed there), Bluetooth "Nearby devices" permission, Bluetooth LE output types, crash notices from Android's exit records (the app's own crash log stays), ReplayGain writes to phone files without createWriteRequest, full-screen bars and vibration with the older calls. Android 12+ phones unchanged. To confirm on the phone: Settings → About phone → Android version (10 expected; HarmonyOS counts as Android 10 level).
    - (02:29) Huawei compatibility too, beyond the Android version: the app uses no Google Play services (checked), so it runs on Huawei phones without them; Huawei's own battery manager (Phone Manager → App launch: "Manage manually", allow auto-launch / secondary launch / run in background) explained and linked from the battery / alarm permission prompts, so playback, alarms and indexing aren't stopped in the background; Huawei's notification and lock-screen settings linked the same way; HarmonyOS checked as Android 10 level; the install itself tested for the "problem parsing the package" message (Android version, 64-bit, signature).
30. **2026-11-28 01:59 — Throttling completed (request 6 was partial):** 1.93.0 throttles only the ReplayGain network reads. To add:
    - indexing: its tag reads (libVLC opening up to 8 files at once over SMB) count against the same 60 % limit — 2 parallel reads until the network maximum is found, then paced to the limit;
    - CPU: ReplayGain decoding on one low-priority thread with a short pause between files, slowing down further if playback stutters or the phone heats up.
31. **2026-11-28 02:02 — Order and coherence on the location cards (Library → LAN / Internet), screenshot of "192.168.5.1 · Transcend":** tidy the whole card (mock-up first). Seen on the screenshot:
    - title broken over two lines ("192.168.5.1 ·" / "Transcend"); the address is repeated under it (smb://192.168.5.1/Tran…);
    - Address chips: "LAN 192.168.5.1" and a plain "192.168.5.1" are the same address twice; Auto / LAN / VPN / remembered / + mixed with no grouping;
    - folders and their 🔍 Index buttons wrap together in one flow (muzica_flac, Index, muvi / Index on the next line), so it's unclear which Index belongs to which folder; + Folder and ↻ Rescan in the same flow;
    - "Write access: read / write" and "Check write access" not aligned; the button runs past the card's right edge;
    - sizes and paddings differ from chip to chip.
    - (02:04, mock-up v2 approved as the layout) Address as a two-column grid: left column Auto, + under it (same width); right column one address per row, all the same width, kind on the left (LAN / VPN / remembered) and the IP on the right, so the IPs line up. Folders: one row per folder with its own 🔍 Index on the right; + Folder and ↻ Rescan as two equal buttons under them; Write access state on the left, a short "Check" on the right, inside the card. Title one line (share name), address under it.
    - (02:05) Helpers for the Auto and + buttons (on a long press, and once per session on a tap when Helpers are on for Library & files):
      - Auto: the app picks the address by itself — the LAN address at home, the VPN address away (when the VPN is on), else the last one that answered; it checks again when the network changes.
      - +: add another address for this share by hand (an IP or a name, e.g. a second LAN address or the VPN one); it's kept with the share and offered in the list; long press on an address you added to remove it.
32. **2026-11-28 02:08 — LAN storage reached over the VPN also shown under Internet:** every LAN location that also has a VPN address (e.g. Transcend: LAN 192.168.5.1, VPN 192.168.192.40) gets a duplicate entry in the Internet section, using the VPN address.
    - Linked twin (confirmed 02:08): same share, folders, index and credentials as the LAN entry — no second indexing; the Internet card shows the VPN address and its own Online state; deleting the LAN location removes its twin.
33. **2026-11-28 02:11 — "Add a station by URL": a second field, Displayed name** (Library → Radio, screenshot): under the URL field, a "Displayed name" field; the station is saved and shown under that name. Left empty: the name found as now (playlist title / server name). Mock-up first (graphic change).
34. **2026-11-28 02:13 — Speed floor for the throttling (requests 6 and 30):** indexing and ReplayGain scans must stay at least 70 % as fast as in 1.92 (at most 30 % slower).
    - So the limit becomes 70 % of the measured network maximum (was 60 %), for ReplayGain and indexing alike.
    - Indexing keeps enough parallel reads to reach that speed (not cut to 2 if that's slower than 70 %); CPU pauses for ReplayGain sized so the scan time grows by at most 30 %.
    - Checked and logged: each scan / indexing run writes its speed next to the 1.92-style unthrottled speed measured at the start, so the floor can be seen in the logs.
35. **2026-11-28 02:14 — Longer network timeouts / buffers; always fluent sound, no interface glitches:**
    - Now (1.93): libVLC buffer songs 3 s network / 1.5 s phone, videos 2.5 s, radio 3 s (engine default 1.5 s); SMB reads give up after 6–8 s; web streams 20 s read, radio recording 30 s; cache-ahead of the next song.
    - Raise them so a slow or busy NAS / network never breaks the sound: bigger network buffer for songs and radio (e.g. 3 → 8 s; videos a bit more, seeking kept quick), longer SMB / HTTP read time-outs before an item counts as failed, the next song cached ahead earlier and further; a hiccup is retried silently before any skip or error.
    - Sound always fluent: playback has priority over everything else (indexing, ReplayGain, cover search, logs wait for it); the sound engine's own buffer kept full under load.
    - Interface free of glitches: no network, file or libVLC call on the screen's thread anywhere; heavy lists and pictures prepared in the background; checked across the app.
36. **2026-11-28 02:18 — Alarms under the clock on the players, in ringing order:** on the song / radio players' front page, the alarms shown under the clock are ordered by when they ring next — the next one to ring on top, then the following ones (weekly / dated alarms by their next time; switched-off alarms after the ones that are on). The order updates when an alarm rings, is snoozed, or is changed.
37. **2026-11-28 02:19 — Setting: how many alarm rows under the clock:** Look → next to "Alarm rows under the clock" (row height), a new "Alarms shown under the clock": 1–10 rows (default 5, as now; Reset). The box under the clock is that many rows tall; with more alarms the list scrolls inside it as now. With request 36's ringing order, the next ones to ring are the ones shown. Helper (long press; once per session on a change when Helpers are on for Look); found by the Settings search; in export / import.
38. **2026-11-28 02:26 — Identify on the radio: the song shown on the player front:** when ♪ Identify finds the song on the radio, its name ("Artist – Title", album when known) is shown on the radio player's front where a song's tags show on the song player, replacing "LIVE" (and the station's own "now playing" text). Still logged as now.
    - Erased (back to LIVE / the station's text) on an event that means the song is over: pause / stop, another station, the station's own "now playing" text changing, or a brutal rhythm change (the visualisation's beat engine: tempo jumping or the beat lost then a new one — the next song starting).
    - Mock-up first (graphic change).
39. **2026-11-28 02:28 — Touch guard on the player fronts' buttons:** every main action button on the song, radio and video players (play / pause, ⏮ ⏭, −10 / +10, Sleep, Identify, sine / reset, clock / visualisation, Random / Repeat / RGain, the floating buttons, header buttons) acts only after an extremely short hold — the finger must stay on it about 0.12 s and not slide; a brush, a touch that turns into a scroll, or a palm touch does nothing.
    - A second press of the same button within 0.4 s is ignored (no double actions); long presses and drags keep working as now.
    - A setting in Playback & gestures, "Touch guard" (Off … 300 ms, default 120 ms), with a helper; found by the Settings search; exported.
40. **2026-11-28 02:50 — Helpers on their own settings page:** moved from the alarm settings page to a new sub-page of the main Settings page ("Helpers"). Done for the next release.
41. **2026-11-28 02:55 — Identify by sound:** radio via AudD (12 s clip, user's token), songs via AcoustID (Chromaprint fingerprint, user's key); text lookup kept as the fallback. Done in 1.95.0.

## Status — 2026-11-28 08:35
- 20, 22 dropped. 35 finished for 1.96.0 (silent retry, no skip on a slow answer, the old network item closed off the screen's thread). Nothing left in the list.
42. **2026-11-28 10:50 — Per-device sound optional in Export settings:** its own category, off by unticking. Done after 1.102.0, not built yet.
43. **2026-11-28 10:54 — Slider for the level of songs without ReplayGain** (−12 … 0 dB, Settings → Audio → ReplayGain). Done after 1.102.0, not built yet.
44. **2026-11-28 10:56 — One global setting for songs without a ReplayGain tag:** the slider also covers the home NAS over the VPN (no separate VPN value). Done after 1.102.0, not built yet.
45. **2026-11-28 10:57 — Default for songs without ReplayGain: −7 dB** (was −3 dB). Done after 1.102.0, not built yet.
46. **2026-11-28 10:58 — Front Preamp slider in sync with the no-ReplayGain correction.** Done after 1.102.0, not built yet.
47. **2026-11-28 11:01 — Radio gets the no-ReplayGain correction** (no RG read / scan / write for radio). Done after 1.102.0, not built yet.
48. **2026-11-28 11:03 — Reset removes the sound profile; profiles kept only after 30 s of play with the manual values** (songs and radio). Done after 1.102.0, not built yet.
49. **2026-11-28 11:06 / 11:08 — Whole-app recheck (lint, detekt, review) + duplicates, leftovers, odd logic.** Done after 1.102.0, not built yet.
50. **2026-11-28 11:15 — Short pop-ups stay for: maximum 20 s** (was 10 s). Done after 1.102.0, not built yet.
51. **2026-11-28 11:21 — Touch guard the same on every settings page and sub-page; its slider on top of the main Settings page.** Done after 1.103.0, not built yet.
52. **2026-11-28 11:38 — Treble per output device** (settings page only, added to the sound, not shown on the players' slider). Done after 1.103.0, not built yet.
53. **2026-11-28 11:39 — Every per-device setting only in Settings, sound only** (player shows item values only; the Loudness "(auto …)" label kept, 11:41). Done after 1.103.0, not built yet.
54. **2026-11-28 11:43 — Loudness per output device** (hidden, added to the item's Loudness, follows the volume rule; player shows visible values only). Done after 1.103.0, not built yet.
55. **2026-11-28 11:45 — Device settings act independently of the players' manual / ReplayGain values, invisibly** (sums not cut at the sliders' limits). Done after 1.103.0, not built yet.
56. **2026-11-28 11:48 / 11:49 — Clipping in the Sound engine log, once per song / station, with every setting's value.** Done after 1.103.0, not built yet.
57. **2026-11-28 12:04 — Measured ReplayGain not applied (address written two ways).** Fixed after 1.104.0, not built yet.
58. **2026-11-28 12:07 — Error log 12:06: waiting writes not called "not written", stopped copies logged as such, no null characters in the zip.** Fixed after 1.104.0, not built yet.
59. **2026-11-28 13:20 — Background process at 149 % CPU:** no automatic indexing until the screen opens; idle background starts close after 90 s. Fixed after 1.105.0, not built yet.
60. **2026-11-28 13:22 — Short alarms: time fields fixed; global sound picker, duration and vibration.** Done after 1.105.0, not built yet.
61. **2026-11-28 13:26 — App didn't start at 15 % battery (battery check before the player existed).** Fixed after 1.105.0, not built yet.
62. **2026-11-28 13:34 — Sound check: source format / bitrate, every correction of the app, measured dynamics, bandwidth and tone change.** Done after 1.105.0, not built yet.
63. **2026-11-28 14:25 — Short alarms silent (only vibration), also on Try it:** now on the alarm stream, with fallbacks and logging. Fixed after 1.106.0, not built yet.
64. **2026-11-28 14:33 — Scrolling names jerky (counter read waited on the sound thread every second).** Fixed after 1.107.0, not built yet.
65. **2026-11-28 14:44 — Error log 14:43 (1.108): app output judged silent (stuck counters) → fixed properly; crash of the playback service with nothing playing → fixed.** Not built yet.
66. **2026-11-28 14:57–15:01 — Long-press menus: text size, font, row height, vertical spacing (choice buttons); menus grow with their entries; no reordering.** Done after 1.109.0, not built yet.
67. **2026-11-28 15:05 — Menus sideways: rows fit at least 6 entries (Auto height, less spacing).** Done after 1.109.0.
68. **2026-11-28 15:41 — Not responding at a video's start (fontconfig scanning all fonts under libVLC's lock):** font cache folder; no libVLC sizing calls on the screen's thread until the picture output exists. Fixed after 1.110.0, not built yet.
69. **2026-11-28 15:52 — Series queue from the episode's folder and subfolders, whatever it was opened from.** Done after 1.111.0, not built yet.
70. **2026-11-28 15:54 — Adding an episode adds its whole series in succession, the playing item uninterrupted.** Done after 1.111.0, not built yet.
71. **2026-11-28 15:56 — Empty-the-queue button (song / video Up next, Queue page), the item playing goes on.** Done after 1.112.0, not built yet.
72. **2026-11-28 16:17 — Empty-queue button for videos only.** Done after 1.113.0, not built yet.
73. **2026-11-28 16:18 — Audio sync profile per Bluetooth device, videos only.** Done after 1.113.0, not built yet.
74. **2026-11-28 18:20 — Exit: alarm service not sticky, old wake check ends, Exit ends wake check / guard timer / alarm service.** Fixed after 1.114.0, not built yet.
75. **2026-11-28 19:07 — Android 12 woken after Exit: log of the first part of the app that runs after a start (Android 10–14).** Not built yet.
76. **2026-11-28 19:31 — Android 12: playback service started again after Exit (a start asked during Exit) — fixed.** Not built yet.
77. **2026-11-29 00:12 — Connected to the NAS over SFTP, yet "NAS unreachable", NAS folders won't play, and the app keeps searching for the NAS offering the VPN subnet (00:13).** Fixed after 1.117.0, not built yet.
78. **2026-11-29 00:28 — "NAS not found" question asked while the NAS answered over the VPN (Samba-only search) — fixed.** Not built yet.
79. **2026-11-29 00:37 — Error log: SFTP songs failed silently (bridge errors not logged, misfiled as background reads); SFTP songs not measurable for ReplayGain — fixed.** Not built yet.
80. **2026-11-29 00:42 — Over the VPN no operation except playing media** (no ReplayGain, caching ahead, indexing, folder pictures; no Wi-Fi unlock). Done after 1.119.0, not built yet.
81. **2026-11-29 00:53 — Refined: over the VPN on Wi-Fi, NAS folder pictures are read for showing; ReplayGain and indexing still never.** Done after 1.119.0, not built yet.
82. **2026-11-29 00:57 — Final rule: LAN without VPN everything; VPN + Wi-Fi play and covers; VPN + mobile play only** (the 00:55 "at home with VPN counts as LAN" dropped). Done after 1.119.0, not built yet.
83. **2026-11-29 01:05 — "NAS not found" question still asked (1.120.0): only for a NAS chosen with Use NAS, at most once per session.** Fixed after 1.120.0, not built yet.
84. **2026-11-29 01:06 — SFTP share browsable but songs wouldn't play (songs tied to the Samba entry: Samba check and Samba login used).** Fixed after 1.120.0, not built yet.
85. **2026-11-29 01:09 — Second analysis of the SFTP play path without a new log: every possible login tried in order, 20 s SSH connect.** Fixed after 1.120.0, not built yet.
86. **2026-11-29 01:20 — SFTP songs at the Samba entry's LAN address (192.168.5.1) over the VPN; not responding on tapping a song (SFTP client lock).** Fixed after 1.121.0, not built yet.
87. **2026-11-29 01:33 — Constant buffering over the VPN: the song playing downloaded whole as fast as the link allows, played from the phone.** Done after 1.122.0, not built yet.
88. **2026-11-29 01:51 — Mobile data use shown on every player (songs, videos) like the radio.** Done after 1.123.0, not built yet.
89. **2026-11-29 12:32 — Android 12 still woken after Exit (playback service restarted by Android): the services are switched off for Android on Exit, back on at the next start.** Fixed after 1.124.0, not built yet.
90. **2026-11-29 13:15 — Stutter during a ReplayGain scan (scan pushed out the player's read-ahead), wrong RG values from cut reads (+15 / +30 dB), Sound check for SFTP.** Fixed after 1.125.0, not built yet.
91. **2026-11-29 13:27 — ReplayGain over SFTP: read incomplete — SFTP songs copied first (one at a time), then measured.** Fixed after 1.126.0, not built yet.
92. **2026-11-29 13:29 — Access per share: SMB / SFTP / Auto (Samba on the LAN, SFTP over the VPN); the separate SFTP entry merged into the share.** Done after 1.126.0, not built yet.
93. **2026-11-29 13:43 — Whole-app check (lint + review since 1.117): skipped songs' read-ahead stopped, one wait on an unreachable SFTP server.** Done after 1.126.0, not built yet.
94. **2026-11-29 14:07 — ReplayGain over Samba decoded 0 s of the song: short copies not reused (read from the server instead), full diagnosis in the message.** Not built yet.
95. **2026-11-29 14:15 — ReplayGain scan multithreaded with a proper procedure: shared queue (ready songs first), adaptive decoder slots (Android take-backs lower them, steady runs raise them), downloads balanced ahead.** In 1.128.0.
96. **2026-11-29 14:26 — Real cause of the ReplayGain 'read incomplete': Samsung FLAC decoder input buffers too small (reader said end after 4 frames) — 1 MB buffers, own read buffer; folder of the song playing not found → its noted folder / the song itself.** Not built yet.
97. **2026-11-29 14:35 — ReplayGain: Android's reader stops after 3 frames on some FLAC files — measured through libVLC (decoded to WAV) instead.** Not built yet.
98. **2026-11-29 15:06 — libVLC ReplayGain fallback for phone songs (opened through Android, like the player).** Not built yet.
99. **2026-11-29 15:17 — Up next: the whole queue's length always shown (song and video players), unknown lengths looked up in the background.** Not built yet.
100. **2026-11-29 15:20 / 15:24 — Full-width tile buttons with thin frames: Library bar, players' switch / mode / Up next rows (not the commands).** Not built yet.
101. **2026-11-29 15:28 — Sun button: turns screen-on off / on, grey when off, kept.** Not built yet.
102. **2026-11-29 15:31 — Library/Playlists header: Settings first (bigger), power last; tabs Internal · Songs · Radio · LAN · Internet (also Video).** Not built yet.
103. **2026-11-29 15:40 — Battery unrestricted switch acts again (opens Android's page once unrestricted); Settings → Android permissions page with every permission (rows kept where they were); all settings-review proposals applied.** Not built yet.
104. **2026-11-29 15:52 — Android permissions page: every permission on its own row (no "granted at install" group), each with "If not granted: …" under it.** Not built yet.
105. **2026-11-29 15:59 — Android permissions page: "N granted / M not granted" count on top.** Not built yet.
106. **2026-11-29 16:00 — Tap on "not granted" scrolls to the first permission not granted.** Not built yet.
107. **2026-11-29 16:01 — Android permissions: double tap anywhere scrolls back up; "not granted" then goes on to the next one.** Not built yet.
108. **2026-11-29 16:19 — Buttons everywhere as tall as their text plus a small padding; tile rows share one text size.** In 1.132.0.
109. **2026-11-29 16:23 — Pop-ups, helpers and menus open above the item pressed, under it only without room.** In 1.132.0.
110. **2026-11-29 16:25 — Buttons on one row; long press shows the whole text when no helper.** In 1.132.0.
111. **2026-11-29 18:50 — Settings sliders: name and value on top, slider full width under them, each in its own area.** In 1.133.0.
112. **2026-11-29 18:52 — Slider areas slimmer.** In 1.133.0.
113. **2026-11-29 18:53 — Song menu inside a folder: Select all, Add all to queue.** In 1.133.0.
114. **2026-11-29 18:56 — ReplayGain scan defaults: all files, per file, re-scan files with tags.** In 1.133.0.
115. **2026-11-29 18:58 — ReplayGain report: every item of the scan listed.** In 1.133.0.
116. **2026-11-29 19:01 — Next song's folder scanned for ReplayGain ahead (20 s after manual queue changes).** In 1.133.0.
117. **2026-11-29 19:03 — Places row: the place being browsed lit.** In 1.133.0.
118. **2026-11-29 19:06 — File opened from another app: browsable, song queue kept and brought back.** In 1.133.0.
119. **2026-11-29 19:07 — Rotate on a phone video: the video view turned.** In 1.133.0.
120. **2026-11-29 19:08 — Audio sync kept per Bluetooth device for every video until changed.** In 1.133.0.
121. **2026-11-29 19:14 — Pop-ups on the larger side of the touch, never under the hand.** In 1.133.0.
122. **2026-11-29 19:28 — Android 12 started again after Exit on a connection change (time / zone set by the network): listener off after Exit when no alarm needs it, else closes again at once.** In 1.134.0 — confirmed working on the phone (2026-11-30).
123. **2026-11-29 19:30 — After Exit only Open with (and alarms that are on) may start the app.** In 1.134.0.
124. **2026-11-29 19:39 — Video brightness swipe in step with the phone (phone scale, phone wins, sets the phone brightness when allowed).** In 1.134.0.
125. **2026-11-29 19:40 — From video back to songs / radio: start volume set.** In 1.134.0.
126. **2026-11-29 19:42 — Short alarms pause every player; sound made sure (fallbacks, logged).** In 1.134.0 — sound confirmed on the phone (2026-11-30).
127. **2026-11-29 20:40 — Visualisation ahead of the sound (swipe / slider, per output device, sound untouched).** In 1.135.0.
128. **2026-11-29 20:44 — Video Audio/Sync slider 0 – 3000 ms.** In 1.135.0.
129. **2026-11-29 20:45 — Screen-on sun bright orange and 20 % bigger.** In 1.135.0.
130. **2026-11-29 20:47 — Settings sliders for video Audio sync per Bluetooth device (in step with the player bar).** In 1.135.0.
131. **2026-11-29 20:49 — Rotate: still picture left on screen — the unused surface hidden.** In 1.135.0.
132. **2026-11-30 15:33 — Output change: no old-level bit before the start volume.** In 1.136.0.
133. **2026-11-30 15:33 — RGain button Track / Album / Off; Album without a value → note, then Off.** In 1.136.0.
134. **2026-11-30 15:33 — Buttons keep their size in every state (tiles sized for all labels, one pill weight).** In 1.136.0.
135. **2026-11-30 15:33 — Scans set album values for songs of the same album; only a missing track value starts the automatic scan.** In 1.136.0.
136. **2026-11-30 15:33 — Every short pop-up follows the "Short pop-ups stay for" setting.** In 1.136.0.
137. **2026-11-30 15:33 — Album ReplayGain from the player did nothing (recent songs dropped despite re-scan).** In 1.136.0 — confirmed working on the phone (2026-11-30).
138. **2026-11-30 15:33 — Visualisation ahead per device and pattern, kept; on / off switch (on by default).** In 1.136.0.
139. **2026-11-30 15:44 — Alarm screen: Close removed; I'm awake keeps the background check (ring again if not moved); snooze returns to the previous screen.** In 1.136.0.
140. **2026-11-30 15:55 — App icon: rounded white frame, triangle with black + orange outlines.** In 1.136.0.
141. **2026-11-30 16:43 — Add all songs of a folder (or list) to a playlist / the queue without selecting; the Add to playlist window scrolls to every playlist.** In 1.137.0.
142. **2026-11-30 16:44 — App icon on the phone: shrunk onto a white plate (old-style icon) → adaptive icon, the phone's icon shape is dark with the white frame inside.** In 1.137.0.
143. **2026-11-30 16:47 — Delete a playlist everywhere: Playlists page (long press), the playlist's page, the player's "Playing from" window, the Add to playlist window (long press) — one confirmation.** In 1.137.0.
144. **2026-11-30 16:49 / 16:50 — Scrolling everywhere it's needed, upright and sideways: every pop-up's text scrolls when longer than the room; the alarm screen is made smaller to fit instead (16:54: resize, not scroll).** In 1.137.0.
145. **2026-11-30 17:08 — Scroll bar (the Songs list's: thin line on the right, drag along it to jump) on every window, menu and submenu, and page that scrolls.** In 1.138.0.
146. **2026-11-30 17:14 — Player Repeat button: three states All → One → Off (Off stops after the last item).** In 1.138.0.
147. **2026-11-30 17:25 / 17:26 — Every button looks like a button (body + very thin edge), five states app-wide (normal / active / main / danger / inactive), sizes follow the screen (mock-up approved).** In 1.138.0.
148. **2026-11-30 17:31 — The smallest symbols doubled in size (symbol-only marks of 16 sp or less, and those at the default size).** In 1.138.0.
149. **2026-11-30 17:34 — Button labels without their own colour in the app's main colour; the same main colour everywhere (notification; 17:40: alarm screen stays yellow).** In 1.138.0.
150. **2026-11-30 17:35 — The main colour set in Settings used everywhere: also outside the pages (help pop-ups, short notes) and the notification; alarm screen stays yellow (17:37: keep-screen-on symbol and background-work button stay as they were).** In 1.138.0.
151. **2026-11-30 17:42 — The new button look, states, symbols and colours also on the radio and video players.** In 1.138.0.
152. **2026-11-30 17:44 / 17:45 — Never twice in a list, silently: playlists (same file once; one playlist per name), stations, library folders; the queue as before; the note after adding gives the number of duplicates not added (17:48 / 17:49).** In 1.138.0.
153. **2026-11-30 19:28 — A WhatsApp call didn't pause the songs player: calls of any app pause the players, playback goes on after the call.** In 1.139.0.
154. **2026-11-30 19:59 / 20:02 — No button shape on the two shown: the alarms page ⚙ and the ⋮ of a playlist's items (radio playlists too); every other button keeps its body.** In 1.139.0.
155. **2026-11-30 20:04 — After Snooze the alarm screen couldn't be brought back to stop the alarm (it showed for a second and went away): it now closes only right after Snooze is pressed; opened again while snoozed it stays, with Dismiss alarm.** In 1.139.0.
156. **2026-11-30 20:05 — The Android button bar was drawn over the alarm screen: the bottom bar is hidden while the alarm screen shows (status bar stays; a swipe up shows it for a moment).** In 1.139.0.
157. **2026-11-30 20:07 — Long ReplayGain scans / indexing: status kept when the connection is lost, Pause / Resume on the ReplayGain scan window, resumed when possible and by hand.** In 1.139.0.
158. **2026-11-30 20:10 — Player buttons area in the app's button design (clock, visualisation, ⏮ ⏭, −10 / +10, sine, sound reset, Sleep, NAS chip); no scroll bar on the front players.** In 1.139.0.
159. **2026-11-30 20:12 — Player sections never touch each other, whatever their order (Sleep touched the Playlist button): the same small gap (6 dp) between sections shown, none for an empty section (20:14).** In 1.139.0.
160. **2026-11-30 20:19 — A button is never enlarged vertically: always its text plus the small padding, centred in whatever room it's given.** In 1.139.0.
161. **2026-11-30 20:29 — 1.139.0: the song title block stayed fixed in the middle and the page scrolled over it; the ↺ beside the sound sliders was cut — fixed.** In 1.140.0.
162. **2026-11-30 20:37 — The Preamp slider had no ↺ on its right: added — this song's / station's own preamp back (dimmed when none is saved).** In 1.141.0.
163. **2026-11-30 20:41 / 20:42 — Songs player broken on scrolling; on the radio player the clock came back drawn under the alarms and buttons: the section wrapping of 20:14 undone, the constant gap kept as the page's spacing.** In 1.142.0.
164. **2026-12-06 01:49 — Every settings page / sub-page: a gear in the header back to the main Settings page; the app version on top of every settings page.** Done after 1.142.0, not built yet.
165. **2026-12-06 01:49 — About showed version 0.3.0: the real installed version everywhere (About, logs, reports).** Done after 1.142.0, not built yet.
166. **2026-12-06 01:49 — A song played from search while the radio played took all the stations into the songs queue: songs go to the songs player's own queue (Play: its kept queue with the song; Play next / Add to queue: added to it, the radio untouched).** Done after 1.142.0, not built yet.
167. **2026-12-06 01:49 — Another app's notification made the sound jump to Bluetooth and back: playback pauses during a notification and comes back on the same output at the same volume.** Done after 1.142.0, not built yet.
168. **2026-12-06 01:49 — Stutter on a 176.4 kHz / 24-bit FLAC (6 Mbit/s) from the router's SMB share: 8 MB read-ahead in the SMB bridge; streams over 96 kHz opened at half rate (88.2 / 96 kHz) and converted in the app.** Done after 1.142.0, not built yet — to verify.
169. **2026-12-06 01:49 — Radio stream used up: waits and reconnects (every 5 s) before the next station; Settings → Radio slider 5–30 s (15 by default).** Done after 1.142.0, not built yet.
170. **2026-12-06 01:50 / 02:05 / 02:06 — Android 12: after Exit the app came back each time a battery level was reached: started by Android with nothing of the app asking → closes again at once (logged); in the background the battery rules show / post / close nothing; kept ReplayGain scans wait for the app to be opened.** Done after 1.142.0, not built yet.
171. **2026-12-06 01:50 — Library radio search / favourites Play: the page stays, the station playing is marked in the lists (accent bar, name in accent, "▶ playing").** Done after 1.142.0, not built yet.
172. **2026-12-06 01:50 — Radio used mobile data while nothing played: the recording for saving songs runs only while a station plays (or stopped < 1 min); a station paused over a minute closes its stream.** Done after 1.142.0, not built yet.
173. **2026-12-06 01:53 — Treble band up to 20 kHz; its graph now drawn at the song's rate and showing the correction as set now.** Done after 1.142.0, not built yet.
174. **2026-12-06 02:10 — On mobile data with every player paused / stopped: no internet traffic at all (covers, read-ahead, station data, weather, scans, indexing, radio stream and recording); only what you do yourself (within 10 s of a touch) goes.** Done after 1.142.0, not built yet.
175. **2026-12-06 02:14 — Any player paused (any connection): no internet traffic; searching internet radio stations is the one exception. Paused internet songs / videos and stations close their stream and start again on play (songs at the same place).** Done after 1.142.0, not built yet.
176. **2026-12-06 02:19 — Sleep timer closing the radio while the app's clock screen saver showed: Android's own screen saver took over; now the app's clock screen saver stays (not switched off; the app's process ends when the screen saver ends).** Done after 1.142.0, not built yet.
177. **2026-12-06 02:37 — Buttons inside list rows show just their symbol (no frame, no background): queue ✕, up-next ✕, playlist items ⋮, stations ⋮, radio search ★ ⋮, library stations ★ ▶, sources ⓘ ⋮ ✕, phone folders ↻, alarm history ✕, picked songs ✕, date / search chips ✕.** Done after 1.142.0, not built yet.
178. **2026-12-06 02:24 / 02:27 — Timer from a small monochrome hourglass on the clock (away from the hands, time left under it): tap → 1–999 min (slider, ±1, 5/10/25/30/45/60/90), while running +1 / +5 / Pause / Cancel; at the end every player pauses and it rings (Android-timer beeps by default) with a full-screen "Time's up" (Stop, +1, +5) also over the lock screen and a notification. Settings → Alarm clock → Timer: hourglass shown, sound (beeps, alarm sounds, own file / song), volume, gentle start, rings at most, vibrate, play again after Stop.** Done after 1.142.0, not built yet.
179. **2026-12-06 02:32 / 02:34 — Screen saver and full-screen clock (not the players) walk around the free screen against burn-in: Clock aspect → "Walk around the screen": step 2–15 px (default 4), every 5–60 s (default 20); slowly turning, bouncing off the edges. The full-screen clock is a little smaller to leave room.** Done after 1.142.0, not built yet.
180. **2026-12-06 03:00 — No yellow bar over the app while an alarm is snoozed; the alarm's notification says "Snoozed until …" and a tap on it opens the alarm screen with Dismiss alarm.** Done after 1.142.0, not built yet.
181. **2026-12-06 03:19 — Treble band graph: the 20k label inside the box; the thick white "as set now" curve always drawn (also flat at 0 dB); "At slider end (±5)" up to ±25 dB (was 15).** Done after 1.143.0, not built yet.
182. **2026-12-06 03:23 — The hourglass touched the minute hand (placed in the narrow gap between the hands): now placed out by the numbers, where it's clear of both hands with their thickness counted, and kept there while it stays clear.** Done after 1.143.0, not built yet.
183. **2026-12-06 03:43 — Treble band graph not sized for the screen: its height now follows the screen width (130–260 dp), lines / dot / dashes sized in dp (same look on every screen density), and frequency labels that would overlap (12k / 20k on a narrow screen) are left out instead of drawn over each other.** Done after 1.144.0, not built yet.
184. **2026-12-06 03:46 — Treble band graph on a linear frequency axis 0–20 kHz with a mark every 2 kHz (all marks shown; 20k raised to the top of its line so it doesn't overlap 18k).** Done after 1.144.0, not built yet.
185. **2026-12-06 11:40 — A station played again after more than 15 s of pause (by hand, a call, a notification, another app) always starts afresh and live: the sound queued for the output and libVLC's buffer thrown away, the stream opened anew (logged).** Done after 1.145.0, not built yet.
186. **2026-12-06 11:43 — Volume chain rechecked: the level kept for an output that went away was one only, so a notification moving the sound to another output and back (Bluetooth → speaker → Bluetooth) overwrote it and the device came back at the start volume. Now kept per output (2 min), forgotten only on a deliberate reset (app start, quiet time over, back from a video); also re-checked 1.2 s after a device comes back (Android putting its own level back).** Done after 1.145.0, not built yet.
187. **2026-12-06 14:22 — Error log (1.146, Android 12): after Exit the app came back again and again ("the playback service started again by Android — closed at once", 14:19:06, 14:19:40, 11:12, 11:17; ten times on 12-04). Cause: every start of the process switched the playback / ReplayGain services back on, so the service start Android still had pending from before Exit went through. Now they're switched on only right before the app starts one (play, ReplayGain scan) or the screen opens. Also: the radio recording's free-space limit is logged as information (409 error entries), with a short note only when it really cuts the buffer, once per session.** Done after 1.146.0, not built yet.
188. **2026-12-06 15:52 — Timer ending on the screen saver: the player stayed stopped after the alert ("closed completely") — the timer now pauses the player for the alert only: after Stop, +1 / +5 min or when it stops by itself, the player plays on (a station opened again, live). Setting "Play again after the alert", on by default.** Done after 1.147.0, not built yet.
189. **2026-12-06 15:54 — Timer on the screen saver with the songs player: the player died completely. Found: the timer's ringing service could end without going to the foreground (Android then ends the whole app) — now in the foreground first, always, failures logged; its notification number clashed with the "next alarm" one (7301 → 7311). Plus 188: the player plays on after the alert.** Done after 1.147.0, not built yet — error log asked for to confirm.
190. **2026-12-06 16:00 — Error log (1.147, Samsung A56, Android 17): the "player died" was a native crash at 15:43:57 in libVLC's event thread, 1 s after a NAS folder listing ran out of time (the NAS didn't answer: Metallica S&M CD1, AC/DC Ballbreaker). The listing gave up and released libVLC's browser while libVLC was still busy with it; its next event called into the freed object. Now a browser given up on is only marked and released when libVLC says it has finished; its late events are ignored.** Done after 1.147.0, not built yet.
191. **2026-12-06 16:03 — A NAS song that couldn't be read didn't skip to the first phone song: the NAS's port still answered (counted as on line) while its files no longer came (SMB opens timing out), so the player waited forever. Now a NAS song that doesn't start within 20 s, or gives no sound for 20 s while it should play (not paused by anyone), marks its NAS "not answering" for 2 min: NAS songs leave the queue and the next phone song plays; they come back when the NAS answers again. Logged.** Done after 1.147.0, not built yet.
