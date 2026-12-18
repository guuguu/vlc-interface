package app.prj007.ui

/**
 * Explanations shown on a long-press of any setting (and by the Helpers): always deeper than the grey line under the
 * setting — what it does, what changes, when to use it, what it costs, and its default.
 */
object SettingHelp {
    private val texts: Map<String, String> = mapOf(
        // ---------------------------------------------------------------- Playback & gestures
        "Volume swipe" to "In the video player, slide a finger up or down on the right half of the screen to change the volume, without reaching for the phone's buttons. On the songs and radio players held sideways: up or down along the left side, from the edge to the album picture (taps there still work as before).\n\n" +
            "The volume moves in half steps — twice as many as Android's own, on the swipe and on the phone's volume buttons: a half step is Android's step above with the app's sound lowered by half that step. (Not in Bluetooth quality mode, where the app's own level stays at 100 %.)\n\n" +
            "On: the right half reacts to vertical slides; a short bar shows the level. Off: the right half ignores slides, useful if you often touch it by accident while holding the phone.\n\n" +
            "It changes the media volume, the same one as the volume keys. Default: on.",
        "Brightness swipe" to "In the video player, slide up or down on the left half of the screen to change the screen brightness while the video plays.\n\n" +
            "The change is only for the player: leaving it brings back the phone's own brightness. Off: the left half ignores slides.\n\n" +
            "Lower brightness also saves battery during long videos. Default: on.",
        "Double-tap seek" to "In the video player, a double tap near the left or right edge jumps back or forward by the number of seconds shown.\n\n" +
            "Tap the value to choose the jump (for example 10 s for films, 5 s for clips). Several double taps in a row add up.\n\n" +
            "The middle of the screen is never used for seeking: a single tap there shows the controls, a double tap opens picture-in-picture. Default: 10 s.",
        "Resume where I left off" to "A video opened again starts where you stopped it last time; the position is kept per file, on the phone, together with its audio and subtitle choices.\n\n" +
            "Songs always start from their beginning (an album or playlist keeps its own place instead). Off: every video starts from 0.\n\n" +
            "Positions can be exported with the setup (Resume positions). Default: on.",
        "Keep playing when the app is in the background" to "Music, radio and a video's sound go on when you leave the app or lock the screen, with Play / Pause / Next in the notification and on the lock screen.\n\n" +
            "Off: leaving the app pauses playback. Background playback uses a little battery for the sound and, for network songs, the Wi-Fi or mobile data that streams them.\n\n" +
            "Default: on.",
        "Android lets the app run in the background (battery)" to "Android may stop apps in the background to save battery, which can cut a playlist, a radio recording or an alarm preparation while you use other apps or the screen is off.\n\n" +
            "'Unrestricted' tells Android to leave the app running. The app only works in the background while it plays, records or prepares an alarm, so the cost is small.\n\n" +
            "Tap it to open Android's battery page for the app.",
        // ---------------------------------------------------------------- Audio
        "Sound check" to "Measures what really happens to the song playing, on this phone, instead of guessing. Start it while a song plays; " +
            "it takes about 15 s. Songs, videos and radio stations (for live radio, decoding isn't compared: a live stream can't be read twice).\n\n" +
            "Decoding: 10 s of what the decoder hands the app's sound processing (engine007) are compared, sample by sample, with the same passage " +
            "decoded by Android's own decoder. 'Identical' means the file arrives exactly as it is.\n\n" +
            "Processing: what engine007 (or the app's output) sends to Android is compared with what it received — bit-identical, only a level change " +
            "(ReplayGain, preamp, volume), or more (tone, treble, limiter); and whether the sample rate is converted, and by whom.\n\n" +
            "Output: the output, the stream's rate and format, the Bluetooth codec and link rate, Bluetooth quality mode, the phone " +
            "volume. Share or copy the result to compare with other players.\n\nAlso in the report (2026-11-28): the source (codec, lossless or lossy, rate, bit depth, bitrate — the station's for radio); every correction of the app's own now (each preamp, ReplayGain and its value, the no-ReplayGain correction, Prevent clipping, Loudness with Auto loudness, Treble and the Treble band, the output's own values, volumes, network buffer); and measured on what came in and what went out: peak, average level, crest factor and loudness range (dynamics, and whether the limiter took any punch), the highest and lowest frequency with sound, and the tone change per band from 40 Hz to 16 kHz — e.g. less treble from 4 kHz up, heard as dull.",
        "Music folders with write access" to "The phone folders the app may write ReplayGain tags into, given with Android's own folder picker: the app gets those folders and their subfolders only — not mails, photos, messages or anything else. Add one with \"+ Add a music folder…\" (pick your music folder, then \"Use this folder\" and \"Allow\"), or answer the question that comes the first time a phone folder gets ReplayGain or a song of it plays: Yes (Android's picker opens on that folder), No (never asked again for it — it can still be added here), or Choose location (another music folder from a list of those without access, or browsed in the app). Remove takes the access back at once.",
        "Treble band" to "The one filter the Treble slider on the players drives (double tap the Treble slider to come here).\n\n" +
            "Shelf: everything above the frequency is raised (Treble +) or lowered (Treble −) — like an amplifier's treble knob. " +
            "Peak: only a band around the frequency is raised or lowered — one band of a parametric equalizer.\n\n" +
            "Frequency 1–20 kHz (type it, slide it, or drag on the curve). Width: the shelf's slope (smaller = gentler rise) or " +
            "the peak's Q (smaller = wider band). At slider end: how many dB the slider's ±5 means (4–25 dB).\n\n" +
            "Flatten at volume: the correction shrinks in proportion to the volume — all of it at volume 0, none at the volume set " +
            "(e.g. 150 %: two thirds left at 50 %, a third at 100 %). Off (0): the whole correction at every volume. The white curve " +
            "shows Treble +5 at the volume now.\n\n" +
            "The curve shows the result: solid line Treble +5, dashed −5. One setting for all songs and stations; each song's own " +
            "Treble value works on top of it. Works with the app's own sound output. Default: Shelf, 4000 Hz, slope 0.6, ±10 dB.",
        "Start volume" to "The phone's media volume the app sets right before its first sound: after every start — after Exit (whatever volume was set meanwhile), after \"Restart the app\", after an update; not when Android restarted it after a short Bluetooth drop (back within 2 min) — and after the quiet time set in \"Reset volume after\". It's set on the output in use at that moment (speaker, headphones or the Bluetooth device).\n\n" +
            "At 20 % or less a pop-up says the volume was set to it, so a quiet or silent speaker after a start is explained — raise it with the volume buttons.\n\nDefault: 40 %.",
        "Start volume on a new output" to "On (default): whenever the sound moves to another output device — Bluetooth headphones or speaker connecting, wired headphones plugged in, an output picked in the Sound output sheet — the volume is set to the Start volume on that device, so it never starts loud there. A short drop of the same device that comes back (a Bluetooth hiccup) doesn't count: it gets its own volume back. Off: each device keeps the volume it had. Written to the Player log each time.",
        "Reset volume after" to "How many minutes with nothing playing (paused, stopped, or the app idle) before the volume goes back to the Start volume. It happens right before the next song, station or video starts — not while the phone is quiet, so other apps' sound isn't changed. The Preamp (everything) is a setting and stays as set; the app's own volume on a device it picked goes back to 100 %. An alarm never triggers it (it sets its own volume).\n\n" +
            "Typed with the digit pad, 0–999 minutes. 0 = never (the start volume only when the app starts). Default: 30 minutes.",
        "On screen buttons size" to "The size of the video player's tiles held sideways — Subtitles, Sound and Picture on the left, Speed, Browse and Sleep on the right, each with its value under its name. They never get larger than the screen allows: on a short screen all six shrink together. 60–160 %, default 100 %.",
        "Audio sync (Bluetooth)" to "How much earlier the sound of videos plays on each Bluetooth device (Bluetooth sound always comes late). The same value as the video player's Sound tile sets while playing on that device: every video on it starts with it, until changed. The Sound tile also has a fine slider (5 ms steps) and works on every output.",
        "Recognise words for auto sync" to "Auto sync also listens for words (request 367): the sound read ahead is run through an offline speech recogniser on the phone (Vosk; nothing is sent anywhere), and the words heard are matched to the subtitle's own words — pairs of words in a row found in both. The straight line through the most of them gives the subtitle's offset and, at once, a stretch when the subtitle was timed for another frame rate (a 23.976 fps subtitle on a 25 fps video drifts about 2.6 s a minute). Words decide when enough match; otherwise the speech timing works as before.\n\nNeeds the speech model of the language spoken (below), downloaded once. Reading with words is slower than without (still many times faster than the video plays) and uses more battery while it reads; the words found are kept per video, so a second viewing has them.",
        "Speech language" to "The language spoken in your videos: its speech model is used to recognise the words. Each model is downloaded once (31–290 MB, most about 40 MB) from alphacephei.com when you press Download, kept on the phone, and can be deleted here. Pick the language of the sound track, not of the subtitle (they're the same when you sync English subtitles on an English film).",
        "Speech model" to "Whether the chosen language's speech model is on the phone. Download fetches it once (Wi-Fi recommended) and unpacks it in the app's own storage; Delete frees the space. Until it's there, auto sync uses the speech timing alone.",
        "Subtitle sync log" to "Every auto sync step written down: the video and subtitle opened, where the speech comes from, the words recognised and matched, each check's numbers, drifts and stretches, offsets put on screen, your taps. A debugging log — also in Collect error logs (subtitle-sync.txt).",
        "Auto sync check every" to "While a video plays with subtitles, the app reads its sound track in the background, many times faster than it plays and up to 10 minutes ahead of the picture (nothing is played or encoded, and it pauses once 10 minutes ahead), and finds when someone is speaking — a voice's pitch, so a laugh track, applause, music beds and effects don't count. So changes are found before they reach the screen and made exactly where they start. The speech found is kept per video (about 70 KB for 2 hours), so a second viewing has all of it. When the sound can't be read ahead, the app listens to what it plays instead (not the microphone), which finds changes about a minute late.\n\nAt this interval the last 3 minutes are compared with the times the subtitle lines are on screen (up to 5 minutes either way); when nothing stands out there, 6 and then 10 minutes are compared. If they line up best with the subtitles moved by more than 0.3 s, and the match is clear, the subtitles are moved — in a gap between lines, so nothing jumps.\n\n" +
            "• Breaks put into the film (intermissions, spots): every 10 s the app checks that the last 40 s still fit; when the sound stops matching the lines twice running, the subtitles are held back (nothing over the break) and searched for every 10 s until they fit again — only from the last good sync forward (a break puts the film behind the subtitles), up to 30 min of break; once back, checked again 30 s later. The break is remembered: the next time the video plays, no subtitles over it.\n" +
            "• Lines for the hard of hearing ([door slams], (laughs), ♪ music ♪, \"JOHN:\") are always left out of the matching; they are still shown as usual.\n" +
            "• Times rounded in the file (whole seconds) are allowed for; lines keep their order.\n" +
            "• The offsets found are kept per video and followed the next time it plays.\n" +
            "• A subtitle inside the video is read whole first, then matched the same way.\n" +
            "• If you sync by hand, your value leads: only a jump of over 1 s changes it again.\n" +
            "• The result of each check shows in the Subtitles window.\n\n" +
            "Off: never checked. Default: every minute.",
        "Reaction time for quick sync" to "Used by \"Which line did you hear?\" (Subtitles → Heard the line): you press the button after hearing a line, so the line started a little before. This time is taken off the moment you pressed, then the line you tap is put at that moment.\n\n" +
            "If the subtitles keep coming a little late after a quick sync, raise it; a little early, lower it. 0 to 3 s in 0.1 s steps. Default: 0.8 s. Also changed by tapping \"− … s reaction\" at the top of the list.",
        "Treble band on / off" to "The switch on the Treble band's header. Off: no treble correction at all — neither the players' Treble slider nor any output device's own Treble. Everything set here is kept (shown faded) and comes back as it was when it's switched on. Default: on.",
        "Per output device on / off" to "The switch on this section's header: every output device's own corrections — Preamp, Loudness, Treble and Balance — off at once (kept, shown faded). Each device also has its own switch on its name row. Auto loudness isn't affected. Default: on.",
        "Spatializer" to "prj007's own spatializer for this output device: it widens the stereo picture so the sound spreads beyond the speakers (or out of your head on headphones).\n\n" +
            "How: only the difference between left and right (the \"side\") above about 180 Hz is raised. The centre — vocals, bass, kick — is never touched, bass is kept out so it never thins, and nothing is delayed, so pitch and timing stay exact; played in mono the sound is exactly the original.\n\n" +
            "Each device keeps its own switch and strength (your last setting for it). Off: the sound isn't touched at all. Strong settings colour the tone a little and raise the peaks (the limiter catches them); equaliser profiles were calibrated without it. Also on the players' header (↔): tap = on / off for the output in use, long press = here.",
        "Spatializer button" to "↔ in the players' header, left of the sound output: the spatializer of the output in use — filled in the accent colour when on.\n\nTap: on / off for that output (kept for it, the same as the switch in its card). Long press: Settings → Audio opened at that output's card, to set its strength.",
        "Spatializer mode" to "How this output's spatializer widens the sound.\n\nWide (speakers apart): for two speakers or headphones — the stereo difference (side) above 180 Hz is raised.\n\nCompact speaker: for one box (JBL Flip, a soundbar) or the phone's own speakers, whose sides are only centimetres apart — the side is raised more and its own echo 0.2 ms later is added, as crosstalk cancellation does, so the ear hears the sound wider than the box. Best sitting in front of it; it colours the side a little.\n\nIn both the centre (voices, bass, kick) and the mono sum stay untouched, nothing changes the pitch. Kept per output device.",
        "Spatializer tone correction" to "Keeps the tone of the widened sound as close as possible to the original. Widening raises the stereo difference above 180 Hz, and with it the highs and upper mids: the sound gets brighter. This correction follows, while the music plays, how much each band (180–700 Hz, 0.7–2.5 kHz, 2.5–7 kHz, above 7 kHz) gained against the sound without the spatializer, and takes that back — so the width stays and the tone is the original's.\n\n0 (the default) is off; higher brings it back more, 100 % fully. It works by itself, unseen, adjusting slowly (about 2 seconds) so nothing pumps; it's off whenever the spatializer is off. Kept per output device.",
        "Spatializer strength" to "How much the stereo picture is widened on this output device: 5 % barely, 200 % the most — twice the earlier maximum (Wide: the side above 180 Hz raised up to 3.8 times, +11.6 dB at 200 %; Compact speaker more, with its echo). Changes glide in at once, without clicks.\n\n" +
            "Low and middle settings are a mild, clean widening; high ones trade accuracy for width. Kept for this device even while the spatializer is off.",
        "Forget devices" to "Every output device prj007 keeps something for, except the one playing now — e.g. a car, a hotel TV or a friend's speaker you used once.\n\n" +
            "Forget (asks first) removes everything kept for that device: its Preamp, Loudness, Treble, Loudness flat from, Balance and its on / off, its equaliser profiles, its spatializer, its audio sync for videos, its visualisation timing and the remembered pick of it. If it's connected again later it starts afresh, like a new device. Can't be undone.",
        "Output device on / off" to "The switch on a device's name row: that device's own Preamp, Loudness, Treble and Balance off (kept, shown faded), the other devices unchanged. Default: on.",
        "Equaliser on / off" to "The switch on the Equaliser's header: the equaliser off on every output device at once; each device keeps its profile in use and gets it back when switched on. Each device also has its own switch on its equaliser page. Default: on.",
        "Device equaliser on / off" to "The switch on the Profiles header: this device's equaliser off (replaces the old \"Equaliser off\" row); switched on again it takes back the profile it had. Tapping a profile while it's off switches it on with that profile. The players' equaliser menu still has \"Equaliser off\".",
        "Between songs on / off" to "The switch on this section's header (replaces \"As they are\"). Off: each song plays to its end, then the next starts. On: Gapless or Crossfade, as chosen — the choice is kept while it's off. Default: off.",
        "ReplayGain on / off" to "The switch on this section's header (replaces the \"Off\" choice). Off: no ReplayGain level for songs; Track / Album / Auto is kept for when it's back on, as the players' RGain button does. Default: on (Auto).",
        "Loudness, Treble and Preamp sliders" to "Shows three sliders on the audio and radio players: Loudness (more bass and treble at low volume, like a hi-fi's loudness button), Treble, and Preamp (overall gain before the volume).\n\n" +
            "Off: the sliders are hidden and their values aren't applied (kept for when they're back on). Loudness fades away by itself as the volume goes up, so loud listening is never boomy.\n\n" +
            "Each output (speaker, headphones, Bluetooth) keeps its own values. Default: shown.",
        "Songs without ReplayGain" to "The level a song is played at when it has no ReplayGain at all — and every radio station (a stream never has ReplayGain; nothing is read, scanned or written for it) — from −12 dB to 0 dB in half-dB steps (default −7 dB). It's added to the preamps and the player's Preamp slider as they are.\n\n" +
            "It lasts until the song's ReplayGain is measured (the automatic scan does the playing song first); then its own value is put on, once. One setting for every song with no ReplayGain tag: phone, home network and the home NAS over the VPN alike (over the VPN songs aren't measured, so they keep this level for the whole song).\n\n" +
            "0 dB plays such songs at the same level as the rest; lower values keep loud untagged songs from jumping out. A change applies at once to a song playing without ReplayGain.",
        "Loudness per device" to "Extra Loudness for this output device only, on the players' Loudness scale (−15 … +15, in half steps; 0 = none): more for small speakers or headphones that lose the bass and treble at low volume, less for big speakers.\n\n" +
            "It's added hidden to the song's or station's own Loudness whenever this device plays (songs, radio, videos), and the sum follows Auto loudness like the players' Loudness: all of it up to the device's \"Loudness flat from\" volume, less above it, none at full volume. The overall level is made up for it, as the players' Preamp follows their Loudness.\n\n" +
            "The players' Loudness slider and its \"(auto …)\" label show only the song's or station's own value. It acts on its own, whatever the players' sliders and ReplayGain are set to: it's always added in full (the sum may go past the slider's 15). App's own sound output only. Exported with \"Per output device sound\".",
        "Treble per device" to "Extra Treble for this output device only, on the players' Treble scale (−5 … +5, in half steps; 0 = none): e.g. a little more for dull headphones, less for bright speakers.\n\n" +
            "It's added to the sound whenever this device plays — songs, radio and videos — on top of the song's or station's own Treble, with the Treble band's filter (Settings → Audio → Treble band). The players' Treble slider still shows only the song's or station's own value. It acts on its own, whatever the players' sliders and ReplayGain are set to: it's always added in full (the sum may go past the slider's ±5).\n\n" +
            "In engine007's sound processing. Exported with \"Per output device sound\".",
        // ---------------------------------------------------------------- Equaliser per output device (requests 262, 263)
        "Equaliser per output device" to "Equaliser profiles for each output device (this phone's speaker, wired headphones, each Bluetooth device…), made by ear with the calibration: they correct what that device does to the sound and follow your own hearing and taste. Up to 20 profiles per device; the one chosen stays in use on that device until another is chosen — on the songs and radio players' EQ button or here.\n\n" +
            "Each profile: 3 to 60 bands over 20 Hz – 20 kHz — in equal musical steps, or placed by hand from the band table — each with its own level (−10 … +10 dB, 0.1 dB steps), width (Q) and left / right balance, its own preamp and curve strength. Evenly spread, the first band is at 20 Hz and the last at 20 kHz. Used for songs, radio and videos, and it changes by itself with the output.\n\n" +
            "In engine007's sound processing, before Loudness and Treble. Exported with \"Per output device sound and equaliser\", and on its own with Export profiles.",
        "Equaliser profiles" to "The profiles of this output device, by their names: order number / user name / phone volume when made / linear, bassy or highs (only a name) / the speakers, a word of your own (if given). Tap one to use it on this device (it stays in use until another is chosen), or \"Equaliser off\".\n\n⋮ on a profile: Rename (the user name, linear / bassy / highs and the speakers; the number and the volume stay); Copy to another device (this one keeps it) or Move to another device (it leaves this one) — choose a device the phone knows or type the name of one not seen yet, exactly as the phone shows it; Share / export (that profile alone in a file, kept in Download/prj007 and sent with the app you choose — to someone else, or to keep); Delete (asks first; its number becomes free).",
        "Bands" to "How many bands cover 20 Hz – 20 kHz: from 3 (20 Hz, 630 Hz, 20 kHz) to 60 (fine steps of about 1/6 octave). The first band is always at 20 Hz and the last at 20 kHz; the others are spread between them in equal musical steps (the same number of octaves apart), the way the ear hears pitch.\n\n" +
            "Changing the count keeps the shape: each new band takes the level and balance found at its place on the old bands, in 0.1 dB steps. More bands give a finer correction but a longer calibration.\n\n" +
            "Bands moved, added or deleted in the band table (shown as \"custom\"): they stay where they are. More bands put new ones in the middle of the widest gaps; fewer combine the two closest neighbours into one between them. A new or combined band takes the level and balance between its neighbours and the calculated width.\n\nDefault: 10 bands.",
        "Add a band" to "Adds a band at a frequency you type (20 Hz – 20 000 Hz, to the hertz; the ±1 / 10 / 100 Hz buttons move it). It starts at 0 dB, centred, with its calculated width, so the sound doesn't change until you set it. A frequency another band has is refused. Up to 60 bands.\n\n" +
            "In the table, tap a band's centre to move it (its level, width and balance go with it) or to delete it (3 bands at least stay). Once bands are placed by hand the band count shows \"custom\".",
        "Band width (Q)" to "How wide a band acts, as Q: from 0.10 (very wide, several octaves) to 10 (narrow, about 1/7 octave), in 0.01 steps — type it or use the ±0.01 / 0.1 / 1 buttons.\n\n" +
            "Calculated (shown grey with \"calc\" in the table): the width at which the band meets its neighbours evenly — with 10 evenly spread bands Q 1.27, with 24 about 3.3, with 60 about 8.5. It follows when bands are moved, added or the count changes. \"Calculated\" in the window puts a typed width back to it.",
        "Headroom for boosts" to "A band raised above 0 dB (or a preamp above 0) makes loud passages go over full scale, which distorts. With this on, the whole sound is lowered by what would still go over 0 dB (both sides measured), so nothing distorts and the balance between bands stays as calibrated; the overall level is a little lower.\n\n" +
            "For songs it follows each song's own loudest peak (its ReplayGain peak, measured once and written into the file): a quiet master is lowered only by what it really needs — often nothing — a loud one by the whole amount. It's decided when the song starts and stays the same until it ends, so the level never moves during a song. Radio, and a song not measured yet, get the whole amount.\n\n" +
            "Off: the level isn't lowered; the limiter catches what goes over, which can be heard on loud songs with big boosts. Kept per profile.\n\nDefault: on.",
        "Create or change a profile" to "Opens the profile page for this device: the music pauses and a test noise plays on it. It starts from the profile in use (or flat). First the test volume (white noise over the whole 20 Hz – 20 kHz) and the band count, then band by band: the noise is filtered to the band and starts at the same loudness; set the band's level until you're happy with how loud it sounds, and its balance if one side sounds weaker.\n\n" +
            "The noise goes on while you move between bands, and the whole range can be heard through the curve from any band. Nothing changes the sound until you save. Only for the device playing now (the noise goes to the output in use).",
        "Test volume" to "The loudness of the test noise, in dB of full scale (its average level). Every band's noise starts at this same loudness, then moves with the band's level and the preamp.\n\n" +
            "Choose a level that's comfortable and clearly heard — around what you usually listen at. Keep the phone's volume where you normally listen and don't change it during the calibration (it goes into the profile's name).\n\nDefault: −30 dB.",
        "Band level" to "How loud this band is, from −10 to +10 dB, in 0.1 dB steps (the buttons move it by 0.1 or 0.5 dB; a tap on the value puts it back to 0). The noise you hear follows it at once.\n\n" +
            "Raise it until this band sounds as loud as you want it compared with the others, then go to the next band; going back and forth helps compare.",
        "Band balance" to "Left / right for this band only, up to 10 dB (0.1 dB steps): towards R lowers the left side, towards L lowers the right side (nothing is raised). Useful when one ear or one earbud hears a band weaker. A tap on the value centres it.",
        "Profile preamp" to "Moves the whole curve up or down (−10 … +10 dB, 0.1 dB steps): the dashed line on the curve shows where the bands' 0 dB now sits, gliding as you move it. Use it to keep the overall level close to the sound without the equaliser after boosting or cutting many bands. The test noise follows it. A tap on the value puts it back to 0.",
        "Curve strength" to "Makes the whole curve stronger or gentler without touching the bands one by one: every band's level and balance are scaled together — 100 % is the curve as calibrated, 50 % half as marked, 0 % flat, 200 % twice as marked. Nothing goes past ±10 dB. The curve drawing, the table and the test noise follow it. Kept with the profile (also on the settings page for the profile in use). A tap on the value puts it back to 100 %.",
        "Song with this curve" to "Plays (or pauses) the song loaded in the songs player, heard through the curve on this page — bands, balances, preamp, strength, headroom — before it's saved; every change on the page is heard at once. The test noise pauses while the song plays, and the song pauses when the noise is played. Leaving the page puts the saved profile back on the sound (the song plays on).",
        "Whole range check" to "From any band page (and the test volume page): white noise over the whole 20 Hz – 20 kHz played through every band, the balances and the preamp as set on the page — how the profile sounds as a whole. Tap again to go back to the band's own noise.",
        "Profile name" to "Every profile is named order number / user name / phone volume / option / speakers, e.g. 01/geo/+63%/linear/jbl (or 01/george/+75%/linear with no speakers given). The order number is the lowest one free on this device (01 … 20); the user name, the option and the speakers are set in the window that saves the profile (or renames it); the volume is the phone's media volume when the profile is saved. The option is linear, bassy or highs — only a name. The speakers are a word of your own (up to 16 characters, may stay empty): say the speakers used on this output, so profiles for two pairs of speakers on one DAC are told apart. A profile is saved only with its complete name.",
        "Save as a new profile" to "Opens the save window: write the user name, choose linear, bassy or highs and, if you like, the speakers there — the whole name is shown, and Save works only once it's complete. The window names the output device. The new profile is used from then on. It never changes an existing profile. Not possible without the complete name, or when the device has its 20 profiles.",
        "Overwrite a profile" to "Saves into an existing profile of this output device — you choose which one every time, even for one band: \"Band N only, into a profile…\" changes only that band (its other bands stay); \"Every band, into a profile…\" replaces the whole profile (its number stays; you write its new user name and option in the window, the volume is the phone's now). Both ask first, naming the device.",
        "Short alarm sound" to "The sound every short notification alarm plays: any of the phone's sounds (notification, alarm or ringtone sounds, and your own added to them), the default notification sound, or none. It plays on the phone's alarm volume (heard also with the phone on vibrate or silent), for the time set under it; music playing is lowered meanwhile.",
        "Short alarm vibration" to "How every short notification alarm vibrates: Off, Short (one 0.3 s buzz), Long (one 1.5 s buzz) or Pulses (short buzzes for as long as the sound plays). \"Try it\" plays the sound and the vibration as they are set.",
        "Long-press menus" to "How every long-press menu looks (songs, videos, folders, stations, the player's menus — and the search results): the text size, the font, how tall each entry is at least, and the space above and below each entry's text. The preview shows three entries as they'll look; Reset menus puts back the original look. The menu grows with its entries: as wide as the longest one needs (up to the screen's width) and as tall as they need (it scrolls only when the screen is full).\n\nA long press on any entry of an open menu still shows quick S / M / L / XL text sizes at its top.",
        "Menu font" to "The font of every long-press menu: Standard, Condensed (narrower — long entries fit on one line), Light, Serif or Mono.",
        "Prevent clipping" to "Loud songs boosted by Preamp or ReplayGain can go beyond the maximum and distort ('clip'). This lowers the gain just enough that the song's loudest peak stays clean.\n\n" +
            "It uses the peak values stored in the song's tags (written by ReplayGain scans). Songs without peak tags play as they are.\n\n" +
            "No battery or data cost. Default: on.",
        "Bluetooth quality mode" to "On a Bluetooth output, the app keeps its own volume at 100 % and uses the device's volume instead, and sends the sound at the Bluetooth link's sample rate.\n\n" +
            "That avoids one volume scaling and one rate conversion, so the sound reaches the codec (SBC, AAC, LDAC…) as clean as possible. The volume keys then move the device volume.\n\n" +
            "Only for Bluetooth outputs; speaker and wired headphones are unchanged. Default: off.",
        "Remember last output per device" to "When headphones or a Bluetooth speaker connect again, the app chooses them as the sound output by itself, with their own preamp, balance and loudness — unless you picked another output in the Sound output sheet: that pick stays until its device is disconnected or you pick another one.\n\n" +
            "Off: the app stays on the output you chose last, whatever connects.\n\nDefault: on.",
        "Pause when output disconnects" to "When headphones are unplugged or a Bluetooth device goes away, playback pauses instead of going on through the phone's speaker.\n\n" +
            "Off: the sound moves to the phone's speaker and keeps playing — fine at home, embarrassing on a bus.\n\nDefault: on.",
        // ---------------------------------------------------------------- Radio & saved songs
        "Keep radio ready to save" to "To save a song you hear on the radio — even one that already started — the app keeps a recording of the playing station in the background.\n\n" +
            "That is a second connection to the station, so twice the data. 'Wi-Fi only' records on Wi-Fi, 'Always' also on mobile data, 'Off' never (then songs can't be saved).\n\n" +
            "Recordings live in the radio buffer and are deleted as time passes. Default: Wi-Fi only.",
        "Saving root" to "The folder where saved radio songs go. Inside it, 'raw' holds songs as the station sends them, 'mp3' the re-encoded copies.\n\n" +
            "By default it is the root of your phone music library, so saved songs also appear in the Library. Tap to choose another folder (for example on the SD card).\n\n" +
            "Space used depends on the format and how many songs you save.",
        "Use the library root again" to "Goes back to saving radio songs in the root of your phone music library, forgetting the folder you chose.\n\n" +
            "Songs already saved stay where they are.",
        "Format" to "How saved radio songs are stored. 'Original' keeps the station's own stream (FLAC, AAC, OGG, MP3…) untouched — best quality, any size. 'MP3' re-encodes with LAME at V0 (the best variable quality).\n\n" +
            "MP3 plays everywhere and is smaller than FLAC, but re-encoding a lossy stream loses a little quality.\n\nDefault: MP3.",
        "Free space limit" to "Protects the phone from filling up: when free space is low, radio recordings may only use the share chosen below. Under 2 GB free nothing is recorded at all.\n\n" +
            "Off: recordings use what they need (the buffer length still limits them).",
        "Share of free space" to "When the free-space limit applies, the part of the remaining free space that radio recordings (kept minutes and songs being saved) may use.\n\n" +
            "A smaller share keeps more room for photos and apps; a bigger one allows longer buffers.",
        "Saved songs" to "The list of songs saved from the radio: play them, see where they are, or delete them (from the phone too).\n\n" +
            "They're also in the Library under their folder.",
        "Saved songs log" to "Each save attempt: the song saved and where, or why it couldn't be saved (not enough buffer, no space, station changed…).\n\n" +
            "Useful when a save seems to be missing.",
        "MP3 encoder" to "The LAME MP3 encoder bundled with the app, used when the format is MP3. It runs on the phone, no internet needed.\n\n" +
            "LAME is free software (LGPL), included unchanged.",
        "Access" to "How the app works with this share: through Samba (SMB) or through SFTP (SSH), the same share either way — " +
            "folders, queue, playlists, index and ReplayGain stay as they are, only the way files are read changes.\n\n" +
            "• SMB: always Samba.\n• SFTP: always SFTP — needs the SSH folder of the share (e.g. Samba \"Transcend\" = SFTP \"/mnt/Transcend\") and the SSH login (empty = the Samba login).\n" +
            "• Auto: Samba at home on the LAN, SFTP over the VPN (Samba is often slow or blocked through ZeroTier / Tailscale).\n\n" +
            "\"Check SFTP\" lists the share over SSH to see that the folder and login work. Writing ReplayGain tags and indexing stay on Samba.",
        "Address: Auto" to "The app picks this location's address by itself, every time it connects:\n\n" +
            "• at home (the phone on the same network as the server): the LAN address;\n" +
            "• on another network where one of the other saved addresses is reachable: that one;\n" +
            "• away from home with the VPN on: the VPN address;\n" +
            "• otherwise: the LAN address.\n\n" +
            "It follows Wi-Fi and VPN changes on its own. \"In use\" under the addresses says which one is used now. Tap an address instead to always use that one.",
        "Address: +" to "Adds another address for the same server by hand — an IP or a name, e.g. its address on ZeroTier / Tailscale or a second LAN address. " +
            "Its folders, files and index stay the same; only the way to reach it changes.\n\n" +
            "The new address joins the list on the right (tap it to always use it; Auto may pick it too). Long-press an added address to remove it.",
        "Helpers" to "Short pop-ups that explain a setting the first time you change it in each session (and what an alarm will do after you choose its days). " +
            "Off: no pop-ups at all. On: below it, one switch per settings page (Alarm page, Audio, Playback & gestures, Radio, Video, Look, Library & files, Visualisation, Clock aspect, File associations) to keep them for some pages only.\n\n" +
            "A long press on any setting always shows its explanation, whatever is chosen here.",
        "When the sleep timer ends" to "What the sleep timer does when its time is up (or its songs are played). Either way the sound fades out first.\n\n" +
            "Stop playing: the player pauses — songs, radio or video — and the app stays open. A timer by time pauses where it is; one at the end of a song, after some songs or after the album loads the next one paused, ready to go on. The volume is back to normal for when you press Play.\n\n" +
            "Exit the app: the app closes as the Exit button does; the next start begins with the songs player.\n\n" +
            "On charge: with Stop playing the player's full-screen clock opens (the song or station name gliding beside it) and keeps the screen on all night — on battery the screen times out as usual; with Exit the app, the app's clock screen saver shows (at once if the phone allows it, otherwise when the screen times out). A notification and a message on coming back say what happened.\n\nDefault: Stop playing.",
        "Export this page" to "↑ in a settings page's header (2026-12-14): saves just this page's settings to a file — in Download/prj007, named prj007-settings_<page>_<phone>_<date and time>.json — and opens the share list (to keep it in a cloud drive, send it to another phone …).\n\n" +
            "The file names its page, so it can only go back onto this same page. Audio adds the sound of the output in use (preamp, balance, loudness, treble); Alarm clock its settings, not the alarms; the equaliser pages their profiles. Passwords and keys are never in it.\n\n" +
            "The whole setup at once: Settings → Export & import.",
        "Import into this page" to "↓ in a settings page's header (2026-12-14): pick a file made with ↑ on this same page. First you see when and on which phone it was saved and how many of this page's settings change; Import puts them on — nothing outside this page is touched.\n\n" +
            "A file of another page isn't taken here: you're offered to open its own page and import it there, so the settings land where they belong. A whole setup file goes to Settings → Export & import.\n\n" +
            "Audio: the output's sound in the file goes onto the output in use now. Equaliser pages: profiles already there (same name and curve) are skipped.",
        "Notifications button" to "On the players (songs, radio, video; place it with Look → Order of the player rows).\n\n" +
            "🔔 Notifications active (always at a start): as usual — another app's notification sound pauses the music for a moment.\n\n" +
            "A tap opens its window: the slider (5 min … 24 h — finer steps to the left, bigger to the right; the length you chose last is kept), \"Silence for …\", \"Silence until I turn it back\" — and while silenced \"Notifications active again\" on top. A timed silence ends by itself (with the screen off, when the phone next wakes).\n\n" +
            "🔕 Notifications silenced: notifications change nothing in what plays, and — once prj007 is allowed in Android's \"Do Not Disturb access\" — Do Not Disturb is switched on so they make no sound, don't vibrate and don't show (no pop-up, no screen waking, no icon) — they wait in the notification list. Calls still ring and pause the music; alarms (prj007's and the phone's) still ring; the music goes on.\n\n" +
            "Back to active — the window, the time up, Exit, a restart of the app — puts Do Not Disturb back exactly as it was. After a crash, or Android ending the app, the next start does it. A press counts after the touch guard's time, like the players' other buttons.\n\n" +
            "An app can still sound if it's allowed through Do Not Disturb or one of its notification categories is set to ignore it (prj007 can't see which apps do). The first silencing in a session shows where to switch that off on this phone, with a button to its settings.",
        "Touch guard" to "Protects the players' main buttons from accidental touches — play / pause, ⏮ ⏭, −10 / +10, Sleep, the sine button, the clock and visualisation buttons, Random / Repeat / RGain, the video player's tiles (Subtitles, Sound, Picture, Speed, Browse, Find) and the floating buttons, on the song, radio and video players — and, with the same delay, every button, switch, choice and link of every settings page and sub-page (Settings and its pages, alarm settings and alarm pages, Clock aspect, Visualisation, Logs, Export / import, Find media folders).\n\n" +
            "A button acts only when the finger stayed on it at least this long without sliding: a brush, a palm, or a touch that turns into a scroll does nothing. On the players the same button pressed again within 0.4 s is ignored, so nothing happens twice. Pop-up windows keep plain taps.\n\n" +
            "60 ms (default) is shorter than a normal tap, so taps work as always while brushes are ignored; raise it if accidental presses still happen. Off: a plain tap, as before. Long presses and drags work as always.",
        "Radio buffer" to "How many minutes of the playing station are kept. A song that started up to this long ago can still be saved whole, and a connection lost and back within this time keeps the recording going.\n\n" +
            "Longer buffers use more phone storage (about 1 MB per minute for MP3 stations, much more for FLAC). The buffer is deleted when you stop the radio or clear caches.",
        // ---------------------------------------------------------------- Network & VPN
        "Allow SMB1" to "SMB1 is the oldest version of Windows file sharing; some old NAS and routers only speak it. On: the app can reach them, through its own SMB client.\n\n" +
            "SMB1 isn't encrypted and has known weaknesses: fine on your home network, avoid it over the internet. Off: SMB1-only servers can't be opened.\n\nDefault: off.",
        "Spotify links" to "Song links (the ⋯ menu of a song) can include Spotify when you add the Client ID and Secret of a free Spotify developer app.\n\n" +
            "No Spotify login is needed and the keys stay on the phone (exported only with passwords). Without keys, links to other services still work.",
        "VPN on" to "Whether a VPN is running on the phone right now, and which app runs it. It updates by itself.",
        "Home NAS through the VPN" to "Away from home with the VPN on, your home servers are reached through the VPN; at home they're reached directly, which is faster.\n\n" +
            "The app learns each server's VPN address the first time it is seen through the VPN. Off: home servers are only used at home.\n\n" +
            "Data: songs stream through the VPN over mobile data when away. Default: on.",
        "Ask to start the VPN" to "Away from home with the VPN off, when you open a home server, the app offers to start the VPN (it opens the VPN app chosen below, with its saved login).\n\n" +
            "'Away from home' means the phone isn't on the network of any address stored for a home server. Off: no question; home servers just aren't reachable away.",
        "VPN app" to "Which app 'Start the VPN' opens: automatic (the one installed), ZeroTier, Tailscale, or Android's VPN settings.\n\n" +
            "The VPN app keeps its own login; the app never sees it.",
        "Home servers on the VPN" to "The VPN addresses of your NAS, found by themselves when the VPN starts. 'Search for NAS now' looks again, for example after you add a server or change the VPN.\n\n" +
            "If a server isn't found, its home address is tried through the VPN too.",
        "VPN log" to "Everything the VPN link did: VPN on and off, servers found, switches between home network and VPN, and failures with their reason.",
        // ---------------------------------------------------------------- Logs
        "All errors" to "Every failure from every log in one list, newest first, with the page it came from. Start here when something didn't work.",
        "Deleted files" to "Every file deleted from the app, with its full path and when — to check what went away, or find a file to restore from a backup.",
        "Network" to "One log page per server (home network and internet): connections, listings, plays, and the reason of every failure (password, unreachable, protocol…).",
        "Indexing" to "Folders indexed for search: how many songs and videos were found in each, every automatic start (and why it waits: server not answering, battery, VPN on, background work paused, a ReplayGain scan running), pauses for ReplayGain, interrupted runs resumed, and files that couldn't be read in the background.",
        "ReplayGain" to "Every ReplayGain scan (loudness measurement): files done, and each file that had a problem, with the reason.",
        "Crashes" to "App crashes with their technical details, and why the app ended last time as Android reports it (killed for memory, battery, crash…). Useful to report a problem.",
        "Sound engine" to "engine007's log: what each song, station and video opened with (decoder — the phone's or FFmpeg —, format, rate, channels, what reaches Android), output checks and problems, a speed left on the player and set back, clipping (once per item) and the formats a decoder misreported.",
        "Export profiles" to "Writes every output device's equaliser profiles (names, bands, levels, balances, preamp, strength, headroom) to one file you choose — to keep, or to bring to another phone with prj007. They're also in Settings → Export / import with \"Per output device sound and equaliser\".",
        "Import profiles" to "Adds the profiles of a file made with Export profiles or Share / export: first they're listed, each with the device it goes to — the device it was made for when known here, else the one this page shows; tap it to choose another device or \"Don't import this one\" (a friend's profile for your own speakers, say). Nothing here is replaced: a profile already here with the same name and curve is skipped, a number already taken gets the next free one, and a device takes 20 profiles at most (the others are counted as left out).",
        "engine007 output" to "How precisely engine007 hands the sound to Android after your sound settings.\n\n" +
            "24-bit (default): the song keeps its full resolution through Preamp, Loudness, Treble and ReplayGain; a 16-bit song " +
            "loses nothing either (it just travels in a bigger container).\n\n" +
            "16-bit: processed the same way, then reduced to 16-bit with dither — use it only if a device plays the 24-bit output " +
            "badly (silence, crackle).\n\n" +
            "Some phones' decoders deliver 16-bit even when 24-bit is asked for; the app notices and reads them right (noted in " +
            "the Sound engine log). Under the switches: what reaches the output now.",
        "Automatic profile" to "On (default): prj007 adapts by itself to this phone — how much background work runs at once by the " +
            "phone's class, background work waiting while the phone is hot, the battery low or Battery Saver on, visualisations at " +
            "30 fps and no songs cached ahead under Battery Saver, NAS song lengths only on Wi-Fi or while charging, smaller covers " +
            "on phones with little RAM, and the evaluation after each update.\n\n" +
            "Off: none of that — the usual limits (as for a strong phone), nothing waits, no evaluation by itself (Evaluate again " +
            "still works). The measurements, the battery history and the advice stay; the Write to the NAS switch is separate.",
        "The screen" to "Android doesn't tell apps whether the screen is OLED or LCD, so the app works it out from the model and from what " +
            "the screen can do (HDR, high refresh rates); when that isn't enough, the model's published details (looked up on " +
            "Wi-Fi only, just the model number sent) complete it. Correct it here if it's wrong: the advice depends on it.\n\n" +
            "OLED: each pixel makes its own light — black pixels are off, so dark pages and the analyser styles on black cost little.\n\n" +
            "LCD: a backlight lights the whole screen whatever it shows — brightness and screen-on time are what cost battery.",
        "prj007 on this phone" to "Measured while you use the app, never guessed: every 30 s the app notes what it is doing (a song with the " +
            "screen off, the player on screen, a visualisation style, the radio, a video …), the processor time it used and the battery " +
            "the phone used meanwhile (not counted while charging). After 3 minutes of a use, its cost shows here: battery per hour " +
            "(the whole phone's use while doing that) and the app's share of one processor core. \"Measure afresh\" starts over.",
        "Battery history" to "Android keeps its battery history to itself — apps can't read it. So prj007 keeps its own from its install: " +
            "per day, how long the phone ran on battery with the app running, how much battery it used, and how much of that went while " +
            "prj007 played. Hourly, the level and the temperature. Kept 30 days. Time when the app wasn't running isn't seen.",
        "NAS speed" to "Reads up to 20 MB of a NAS song from your list (a FLAC first) exactly the way the player reads it — through the " +
            "app's Samba / SFTP bridge, over the VPN when it is up — and measures the speed after the first byte. The result says which " +
            "songs will play smoothly. Also written in that server's network log.",
        "Write to the NAS" to "Off (default, advised): nothing is ever written to a network share — ReplayGain values, covers and the " +
            "like are kept in the app instead, deleting files on the NAS and saving files there are refused. Writing over the network is " +
            "slow (over the VPN especially) and risky for the files if the link drops.\n\n" +
            "On: the usual rules apply (read-only shares are still left alone, nothing over the VPN but playing).",
        "What prj007 does by itself" to "From the phone's class (measured at install and at each update): how many background jobs may run " +
            "at once, how many songs a ReplayGain scan decodes together, how many folders indexing reads together, how many covers are " +
            "looked up together and how big covers are kept in memory — worked out again each time a job or a file starts, from " +
            "the class and the phone's state then: one step up while charging and cool, one step down when warm (35–40 °C) or with " +
            "the battery under 30 % and not charging; with a NAS song playing, background network work goes one at a time. The " +
            "screen being off changes nothing (only what draws stops). Work already running is never cut.\n\n" +
            "Background work (ReplayGain scans, indexing, length look-ups) waits while the phone is hot (40 °C), the battery is under " +
            "20 % and not charging, or Battery Saver is on. Battery Saver also limits visualisations to 30 frames a second and stops " +
            "caching songs ahead. With the screen off nothing is fed to the visualisations. NAS song lengths are looked up only on " +
            "Wi-Fi or while charging.",
        "Common logs" to "The logs you may want to look back on: the Player log (skips, output changes, volume resets, " +
            "hand-overs between songs), Deleted files, ReplayGain scans and Mobile data.\n\n" +
            "Off: nothing more is written to them (what is there stays). With Debugging logs off too, the app logs nothing at all.",
        "Debugging logs" to "The detailed logs used to find a problem: Crashes (and why the app ended last time), one per network server (every connection, listing, read and " +
            "indexing run), the Sound engine log, Radio pictures, and the screen-freeze watch (what the app was busy with when " +
            "the screen stopped).\n\n" +
            "Off: nothing more is written to them (what is there stays) — a little less work for the phone. Turn them on again " +
            "before collecting error logs for a problem. With Common logs off too, the app logs nothing at all.",
        "Between songs" to "What happens where one song ends and the next begins (songs on engine007; radio and videos as always). " +
            "One choice at a time.\n\n" +
            "As they are (default): each song plays to its end, then the next starts.\n\n" +
            "Gapless: the next song is queued in engine007 half a minute before the end and follows sample to sample — no " +
            "silence and no click between them, the files' own encoder gaps removed. Made for albums played in order, live " +
            "records and DJ mixes whose tracks run into each other. Its ReplayGain level goes on exactly where it starts.\n\n" +
            "Crossfade: the next song starts while the one ending fades out (length below); with Beat sync on, on a beat.\n\n" +
            "Never for Repeat one, a sleep timer that stops at the end of the song, a track inside a whole-album file, the " +
            "round to a new random order, or a song that can't be reached now — those end and start as usual. The song that " +
            "ends counts as heard whole (today's list, play counts), and the player shows the next song's own length as soon " +
            "as it takes over. The Player log notes each hand-over.",
        "Crossfade length" to "How long both songs sound together: the ending one fades out while the next fades in, keeping the " +
            "same loudness all through (equal-power fade). 1 to 12 s, default 6. Never more than a third of the shorter song, so a " +
            "short song isn't half lost in fades.",
        "Beat sync" to "The crossfade starts on a beat of the song ending, and the next song's first sound lands on it.\n\n" +
            "Light work only: the bass of the last 6 seconds gives the beat (how often its hits repeat, and where); the next " +
            "song's first seconds are read once to find where its sound starts (the silence before it is skipped, up to 3 s). " +
            "If the output started it a little early or late, the new song catches up with a short 4 % speed change while it " +
            "is still quiet. The two songs' tempos aren't matched (no time-stretching). Music without a steady beat simply " +
            "crossfades at its usual moment.",
        "Mobile data" to "Every song, station or video played while on mobile data gets a line here when it ends (or when Wi-Fi " +
            "comes back): its name, the data the app used meanwhile, where it came from (the NAS and how — Samba or SFTP, over " +
            "the VPN — or the station), how long it played and the average rate. On the line under the name: this app run's " +
            "totals for songs, radio and videos.\n\n" +
            "The data is everything the app downloaded while that item played (its stream, its cover, the recording kept for " +
            "saving radio songs — one download with engine007). Lines under 64 KB aren't written.",
        "Radio pictures" to "For each song a station announced: the picture found and from where, or what was searched without result.",
        "Player" to "Songs skipped because they couldn't be found or reached, phone files that couldn't be played, and every time the sound output picked in the app was released, with the reason.",
        "Clear all caches" to "Deletes the radio buffer, songs being saved, radio pictures and temporary files, freeing their space now.\n\n" +
            "Settings, playlists, logs, saved songs and your files stay. Caches fill up again as you use the app.",
        // ---------------------------------------------------------------- Video
        "Auto-download missing subtitles" to "When a film has no subtitles in your preferred languages, the app searches OpenSubtitles and downloads the best match, saved next to the film.\n\n" +
            "It needs your free OpenSubtitles account and API key, and uses a little data per film. Off: only subtitles already in or next to the film are used.",
        "Preferred languages" to "Subtitle (and audio track) languages in order of preference, as short codes separated by commas, for example 'en, es'.\n\n" +
            "The first language found in a film is chosen; empty means the phone's language.",
        "Auto-rotate" to "On: the app turns with the phone, upright or sideways. Off: the app stays upright whatever the phone does.\n\n" +
            "Videos can always be turned with their own rotate button. Default: on.",
        // ---------------------------------------------------------------- Library
        "All files access (like VLC)" to "Android normally lets the app see only the files it lists as media. Some folders are left out of that list on purpose — folders with a \".nomedia\" file (often messaging apps' audio and voice notes), or files Android didn't index — so VLC, which has \"All files access\", can show more music.\n\n" +
            "Tap the switch to open Android's page for this app and turn \"Allow access to manage all files\" on (or off again). With it on, the app reads the phone's storage itself and adds those files to Library → Songs and Videos and to searches. Hidden \".folders\", the apps' private data and unreadable files (encrypted downloads of streaming apps) stay out.\n\n" +
            "The places you added to the Library still decide which of Android's own media folders are shown; Library → Songs says when there are songs in places not added.",
        "Index again" to "Pinned network folders (★) are indexed so their songs and videos can be searched without reading the NAS each time. This says when an indexed folder is read again to catch new, changed or removed files.\n\n" +
            "Never: only the first time, and when you tap 🔍 Index or ↻ Rescan. Every N days (default 4): each home-network folder is read again N days after its last indexing, by itself. When a new file appears: a folder is read again as soon as the app sees a file there that isn't in the index — when you open the folder or play something from it.\n\n" +
            "Indexing always runs in the background at low priority, several folders at once, pauses for ReplayGain scans and resumes after. Tags already read come from the cache, so reading again is quick. A file played from a folder that isn't indexed yet gets that folder indexed at once, whatever is chosen here.",
        "Automatic scanning" to "The library looks for new, changed and removed files by itself when the app starts and when sources come online.\n\n" +
            "Off: only when you tap Rescan — saves battery and NAS traffic with very large libraries.\n\nDefault: on.",
        "Watch folders for changes" to "While the app runs, phone folders are watched so new or removed files show up at once.\n\n" +
            "Off: changes are seen at the next scan. The cost is very small. Default: on.",
        "Album pictures from the internet" to "Albums without a picture get one from MusicBrainz / Cover Art Archive, and artists a photo from Wikimedia, when the album has none.\n\n" +
            "Pictures are resized for the phone and saved as cover.jpg / artist.jpg in the album folder when it holds one album, else in the pictures folder. Uses a little data once per album. Default: on.",
        "Pictures folder" to "Where pictures go for songs that aren't in a one-album folder: one file per picture, named by a unique id and tied to its song, album and artist.\n\n" +
            "Deleting it only means pictures are downloaded again when needed.",
        "Phone music folders" to "Android only lets an app write next to your songs after you allow a folder once (the Music folder, for example).\n\n" +
            "Allowed: album pictures are saved next to the songs, and other music apps see them too. Not allowed: pictures stay in the app's pictures folder.",
        "Removed from lists" to "Files and folders you took out of the lists with 'Remove from this list'. They were never deleted: open this to show them in the lists again.",
        "Find media folders" to "Searches the phone's storage — internal storage, the SD card, USB storage and Downloads — for folders that hold songs or videos.\n\n" +
            "The usual media folders on internal storage are in the Library already. Any other folder found is listed with a tick box: only the ones you tick are added. Folders already in the Library are shown as added and stay as they are (nothing is overwritten or added twice).\n\n" +
            "Use it after inserting an SD card or USB stick, or when songs you copied don't appear. It only reads Android's media index: no data, almost no battery.",
        "Launch the setup wizard" to "Opens the setup wizard again: the permissions page, then a page for each group of settings, with each setting's current value underneath.\n\n" +
            "Nothing changes unless you change it; Skip leaves a page as it is.",
        // ---------------------------------------------------------------- Look
        "Scroll bar width" to "Width of the bar on the right of long lists, in pixels. Drag the bar to scroll fast through thousands of songs.\n\nWider is easier to grab, narrower hides less of the rows.",
        "Button size" to "Size of every symbol button and its tap area, everywhere in the app. Bigger is easier to hit (in a car, with gloves); smaller shows more on screen.",
        "Automatic ReplayGain for folders" to "A song without any ReplayGain plays at Audio → ReplayGain → \"Songs without ReplayGain\" (default 7 dB under the current level) until it is measured; then its own value is put on once — one change, no going up and down. A song whose ReplayGain is known starts at its value.\n\nOn (default): when a song without any ReplayGain starts playing from the phone or from your network at home, every song of its album that has none is measured in the background (its folder, and every disc folder of it when the album is split in CD1 / CD2 / Disc 1 …) — no question, no notification, nothing to tap. Each song gets its own track gain (ReplayGain per song), written into the file's tags — on your NAS and on the phone. The song playing gets its tags as soon as it ends (a file can't be changed while it plays). Phone files: written in the music folders the app has write access to. The first time a phone folder gets ReplayGain (or a song of it plays), the app asks for its music folder: Yes (Android's folder picker opens on it — the app gets that folder and its subfolders only), Choose location (another music folder), or No; \"No\" is kept: that folder is never asked again (it can still be added by hand under Music folders with write access). Without access the values are kept in the app; a read-only NAS share keeps them in the app too. The song playing uses its value as soon as it's measured. When the whole album is done a short pop-up shows for 5 seconds: how many songs were scanned and each one's new gain. Songs that already have ReplayGain are left as they are. With the VPN on (at home too) nothing but playing for NAS songs: they're never scanned, asked about or written — that's done with the VPN off; nothing is cached ahead or indexed; folder pictures are read from the NAS for showing only on Wi-Fi (on mobile data not at all) and are never saved into the NAS's folders. Without the VPN, on the LAN, everything works. Off: the question for every folder, as before.",
        "Songs list autoscroll" to "Long rows in Library → Songs (artist – album – title) that don't fit glide continuously one way, starting over seamlessly, so you can read them whole. Rows that fit stay still. This is their speed: 100 % normal, up to 300 %; 0 keeps them still (cut with …).",
        "Folder lists autoscroll" to "Long folder and song names in the phone and network folder lists glide continuously one way when they don't fit; names that fit stay still. This is their speed: 100 % normal, up to 300 %; 0 keeps them still (cut with …).",
        "Video lists autoscroll" to "Long video names in the phone and network folder lists glide continuously one way when they don't fit; names that fit stay still. This is their speed: 100 % normal, up to 300 %; 0 keeps them still (cut with …).",
        "Favourite stations autoscroll" to "Long station names in your favourite stations (in the radio player and in Library → Radio) glide continuously one way when they don't fit; names that fit stay still. This is their speed: 100 % normal, up to 300 %; 0 keeps them still (cut with …).",
        "Find stations autoscroll" to "Long station names in the Find stations results and in station lists from playlists glide continuously one way when they don't fit; names that fit stay still. This is their speed: 100 % normal, up to 300 %; 0 keeps them still (cut with …).",
        "Up next autoscroll" to "Long names in the players' Up next lists glide continuously one way when they don't fit; names that fit stay still. This is their speed: 100 % normal, up to 300 %; 0 keeps them still.",
        "Player titles autoscroll" to "The title on the players — the song, the station and what it plays, the video — is on one line at full size; when it's too long it glides continuously one way, and a title that fits stays still and centred. This is its speed: 100 % normal, up to 300 %; 0 keeps it still (cut with …).",
        "Up next songs on the player" to "How many of the coming songs (or videos, on the video player) the player shows under its controls (0–20). Tap one to jump to it; hold its ≡ to move it.",
        "Pop-up opacity" to "How see-through the app's pop-up windows and panels are (songs, radio, settings…). The screen behind is never darkened. The video player has its own: Settings → Video → Pop-up opacity on the video. More see-through shows more of what's behind; fully opaque is easier to read. 50–100 %, default 90 %.",
        "Pop-up opacity on the video" to "How see-through the video player's windows and panels are — Subtitles, Sound, Picture, Download, the queue, the subtitle chooser, \"Which line did you hear?\", the sync panels, Sleep's minutes — apart from the rest of the app (Look → Pop-up opacity), so the picture can be followed through them. Same colour and look as every pop-up; the picture behind is never darkened. 20–100 %, default 50 %. Also changed from the sync panel's own slider.",
        "Floating button size" to "Size of the round play / pause button that floats over the audio and radio players (always, or only once their buttons have scrolled out of view — see Floating play / pause button).\n\n" +
            "Bigger is easier to hit without looking; smaller covers less of the list. Drag the button anywhere on the player — its place is kept. Default: 64 dp.",
        "Lava amplitude" to "Lava flow only: how far the lava blobs wander and how much they swell with the bass, separate from the bars' " +
            "amplitude. Small: the blobs stay near the middle and calm; big: they roam to the edges and swell strongly on the bass. " +
            "From ×0.4 to ×2.5; default ×1. The preview shows it live while you hold the slider still.",
        "Amplitude" to "How much the spectrum and analyser bars jump between the quiet and the loud parts of the music. " +
            "Small: the bars stay near a steady height and only ripple with the music; big: they swing from almost nothing up to the " +
            "full frame on every beat. In Lava flow it's the bars' amplitude (the lava has its own slider). Sensitivity then lifts the whole movement higher or lower. From ×0.4 to ×2.5; default ×1. " +
            "The preview shows it live while you hold the slider still.",
        "Pictures ahead of the sound" to "The visualisation shows the music that will be heard this many milliseconds from now, to bring the pictures in step with what you hear (on Bluetooth the sound comes later than the phone sends it). Only the pictures move — the sound isn't touched. The pictures can be ahead only by as much sound as is already queued in the app's sound engine (shown under the slider); more than that makes no further difference. Kept per output device. Set here or with a sideways swipe on the visualisation in the player's picture place (right = further ahead). App's own sound output only.",
        "Visualisation full-screen brightness" to "How bright the screen is while the visualisation fills the screen. " +
            "Phone's own: the phone's usual brightness. Otherwise the level set here, from 1 % (a dim night light) to 100 %. " +
            "Sliding up or down on the left half of the full-screen visualisation changes it too, and that level is kept for next time (the right half sets the sound volume). " +
            "Leaving full screen always gives the phone its own brightness back. Default: Phone's own.",
        "Sensitivity" to "How strongly the spectrum and analyser pictures react. Higher: the bars, rows, rays and wave reach the edges of " +
            "the frame (fill it) on the loud parts; lower: they stay calmer and rarely touch the edges. Quiet passages are lifted too. " +
            "From ×0.5 to ×3; default ×1.3. The preview shows it live while you hold the slider still.",
        "Bar thickness" to "How thick each bar of the spectrum and analyser pictures is (centred spectrum, LED bars, light bars, radial). The bars always fill the whole width, so thicker bars means fewer " +
            "of them, each covering a wider slice of the sound: thin bars show more detail, thick bars a bolder beat. From 3 to 40 dp; default 10 dp.",
        "OpenSubtitles account" to "Subtitles are searched and downloaded from OpenSubtitles.com. It needs three things from a free account there:\n\n" +
            "1. Account: on opensubtitles.com choose Register, confirm the e-mail it sends, then log in.\n" +
            "2. API key: open your profile → API consumers → New consumer; any name (for example 'prj007'); " +
            "copy the long key it shows and paste it into 'API key' here.\n" +
            "3. Username and password: the ones you log in with on the site (needed to download; searching works with the key alone).\n\n" +
            "The site limits downloads per day (more with a VIP account); when the limit is reached the app says so. " +
            "The key and the password are kept on the phone and left out of exported setups unless you give a passphrase.\n\n" +
            "With 'Auto-download missing subtitles' on, a film with none in your preferred languages gets one by itself a few seconds after it starts.",
        "Video decoding" to "How videos are turned into pictures (engine007).\n\n" +
            "Automatic: the phone's own decoder (fast, saves battery); a codec the phone can't decode (WMV / VC-1, RealVideo, Theora, " +
            "MPEG-2 on many phones, old DivX / Xvid …) goes to FFmpeg inside engine007 by itself, and if the phone's decoder fails on a video, " +
            "it switches to FFmpeg at once and keeps that for the file next time. " +
            "Phone's decoder: the phone first (FFmpeg still takes what the phone can't decode at all). " +
            "FFmpeg: FFmpeg first — try it when a video shows green, grey or garbled pictures, blocks or stripes on this phone; " +
            "it uses more battery and very large videos (4K) may stutter.\n\n" +
            "Changing it reopens the playing video at the same spot. Default: Automatic.",
        "Visualisation instead of album pictures" to "The song and / or radio player show the visualisation, always, in the place of the album picture or station logo — " +
            "with the patterns, colours and frequencies chosen on this page.\n\n" +
            "Off: the album picture as usual (the visualisation still fills the place when no picture is found). Songs: only the song player. " +
            "Radio: only the radio player. All: the two players.\n\n" +
            "It keeps the picture's place and rules: scrolls and hides with the page like the picture, and a long press opens this page. " +
            "The clock, when on, still takes that place. The visualisation uses a little more battery than a still picture. Default: Off.",
        "Floating play / pause button" to "A round play / pause button floating over the audio and radio players, that you can drag anywhere (its place is kept). It's also on the full-screen visualisation and the full-screen clock (unless Off). A smaller ⏭ button is stitched to its lower right (2/3 of its size, same colour): it skips to the next item of the queue; drag either one to move both — the pair always stays whole on the screen.\n\n" +
            "'Always': it's always there, handy when the album picture or clock takes the screen. 'When the buttons scroll away': it appears only while the player's own buttons are out of view. 'Off': never shown.\n\nDefault: Always.",
        "Cover hidden for" to "With the phone upright and the album picture shown on the player, scrolling the player hides the picture completely, so the list and buttons get its room.\n\n" +
            "It comes back this many seconds after your last action; every scroll, touch or button press starts the count again, and it never comes back while a menu, pop-up or settings window is open. Sideways the picture stays on the left. The clock has its own time.\n\nDefault: 10 s.",
        "Floating button colour" to "The colour of the round play / pause button that floats over the players, separate from the accent colour so it stands out over album pictures and lists.\n\n" +
            "'+ Create' opens the colour editor; the ▶ / ❚❚ symbol turns dark or white by itself to stay readable. Default: the accent colour.",
        "Floating button transparency" to "How see-through the floating play / pause button is: 0 % is solid, higher lets the list show through it.\n\n" +
            "It stays fully usable at any transparency. Default: 15 %.",
        "Alarms shown under the clock" to "How many alarm rows the box under the clock on the players shows at once (1–10, default 5). With more alarms, the list scrolls inside the box.\n\n" +
            "The alarms are listed in ringing order: the next one to ring on top (a snoozed one at its snooze time), then the following ones; switched-off alarms come last. So with 2, you always see the next two alarms.",
        "Alarm rows under the clock" to "Height of each alarm row in the list under the clock on the player (and the alarms list), as a share of the original rows.\n\n" +
            "50 % fits twice as many alarms in the same space; the list shows every alarm and scrolls on its own when they don't all fit. Low rows show the name and repetition on one line; from 75 % on two.\n\n" +
            "The wide switch of each row shrinks with it but stays easy to hit. Default: 50 %.",
        "Hide the clock while scrolling" to "Upright player with the clock shown. On: the clock is the top of the page and scrolls up with it; once out of view it's taken away (the page doesn't jump) and comes back after 'Clock hidden for' seconds from your last action.\n\n" +
            "Off: the clock is pinned above the page and always stays; only the page scrolls under it. Sideways the clock always stays on the left. Default: on.",
        "Hide the album picture while scrolling" to "Upright player with the album picture shown. On: the picture scrolls up with the page; once out of view it's taken away (no jump) and comes back after 'Cover hidden for' seconds from your last action.\n\n" +
            "Off: the picture just scrolls with the page and is never taken away. Sideways it always stays on the left. Default: on.",
        "Player rows spacing" to "The empty space between the rows of the song and radio players: title block, VPN-NAS button and badges, position bar and its times, player buttons and the rest.\n\n" +
            "Small gaps keep everything up to the player buttons on screen at once; bigger gaps are airier. The rows themselves stay slim. Default: 4 dp.",
        "Vertical spacing" to "The empty space between and inside the rows of the settings pages, the setup wizard and the help guide: between a setting's title, the text under it and its slider or buttons, between rows, and around section titles and graphical items.\n\n" +
            "Lower fits more settings on screen; higher is airier. Touch areas stay easy to hit. Default: 85 %.",
        "Text size" to "The size of all the text on the settings pages, the setup wizard, the help guide and the helper pop-ups — titles stay a step bigger than the text under them.\n\n" +
            "The players and the clock aren't affected: their text fits itself to the room. Default: 100 %.",
        "Clock on the video" to "The time, digital, in a corner of the video picture — always while a video plays, upright and sideways — full screen it hides while the player buttons are shown, but stays while the controls are locked (not in picture-in-picture either). It follows the clock's 24-hour setting (Clock aspect). Also switched on / off in the video player: Picture → Clock on the picture.\n\n" +
            "Clock size: 50 %–250 % of its normal size. Clock opacity: how solid it is — lower lets the film show through. Clock corner: top left, top right, bottom left or bottom right (bottom corners stay above the position bar). Digits colour: any colour, made in the colour editor (+ Create); White puts back the default. Clock shadow: a grey shadow under the digits, so they stay readable on bright scenes — Shadow intensity (10–100 %: from a faint haze to solid grey) and Shadow width (1–12 dp: how far it falls and spreads).\n\n" +
            "Default: shown, 100 %, 80 %, top left, white digits, grey shadow at 70 % and 3 dp.",
        "List row spacing" to "The space between the items of every list and queue in the app, one value for all: the Queue page, Up next on the song and video players, playlists, phone and network folders, Library → Songs and Videos, the phone's folder list, radio favourites and search results.\n\n" +
            "5 % packs the rows as close as their text allows — the rows' small buttons (✕, ⋮, ≡) and the line spacing of their text shrink too, so the queue and playlists fit many more items; 160 % gives roomy rows that are easier to tap. Text sizes don't change. Default: 70 % (the rows used to be at 100 %).",
        "Order of the player rows" to "The order of the rows on the song player, the radio player and the video player (upright, the rows under the picture), each with its own order. All: the song player's order for the radio player too, and the video player's Title, Play buttons and Up next follow it. The song / radio rows: picture (or clock with alarms), title block, position bar, player buttons, tone sliders, 'Playing from', 'Play next…', extra buttons, and Up next (radio: favourites and search). The video rows: title, play buttons with Sleep, the Subtitles / Sound / Picture tiles, the Speed / Browse / Find tiles, equaliser profile, notifications and Up next.\n\n" +
            "Drag a row by its ≡ (or long-press it) to move it; 'Reset order' puts back the original order. Sideways the picture and title stay on the left side and the other rows keep their order on the right. " +
            "The album picture hides while scrolling only when it's the first row.",
        "Clock hidden for" to "With the phone upright and the clock shown on the player, scrolling the player hides the clock completely, so the list and buttons get its room.\n\n" +
            "The clock comes back this many seconds after your last action; every scroll, touch or button press starts the count again, and it never comes back while a menu, pop-up or settings window is open. Sideways the clock stays on the left.\n\nDefault: 10 s.",
        "Short pop-ups stay for" to "How long short notes that close by themselves stay on screen: an alarm switched on or off, the explanation pop-ups of the alarm pages, and similar confirmations.\n\n" +
            "Longer gives time to read; shorter gets them out of the way sooner. A pop-up you touch stays open until you close it. From 1 to 20 s; default: 3 s.",
        "Switch colour" to "The colour of every switch in the app, one for the on position and one for the off position, so the state shows at a glance as well as by the knob's place. Choose On, Off, or All (the same colour for the two positions — then only the knob's side shows the state).\n\n" +
            "'+ Create' opens the colour editor (hue, saturation, brightness); the new colour replaces the current one. Switches that can't be used stay dark grey.\n\n" +
            "Default: on = your accent colour, off = a muted grey-blue.",
        "Shadow on player buttons" to "A faint grey shadow under the players' buttons and slider knobs, so they stay visible over bright album pictures.",
        "Menu opacity" to "How see-through menus and search results are — set apart from pop-ups, since menus often sit over lists.",
        "Menu row spacing" to "How close the rows of menus and search results are: tighter shows more rows, looser is easier to tap.",
        "Menu text" to "Text size in menus and search results.",
        "Menu text size" to "Text size of every long-press menu (and the search results): Small, Medium, Large, Extra large or Huge. Long entries wrap onto more lines instead of being cut. A long press on an entry of an open menu shows quick S / M / L / XL sizes too.",
        "Menu row height" to "How tall each menu entry is at least: Auto (as tall as its text and spacing need), Compact, Normal, Tall or Extra tall. Taller entries are easier to hit; the text stays centred in them.",
        "Menu vertical spacing" to "The space above and below each menu entry's text, None to Extra large: less brings the entries closer, more spreads them out (the touch area grows with it).",
        "Colour for" to "The app's accent colour: one for files, one for the radio (so you see at a glance what's playing).\n\n" +
            "Tap a circle to use it, long-press to edit it, '+' adds one (up to 5).",
        "Order of the Settings links" to "The order of the links on the main Settings page, for example your most used groups first. Drag a link by its ≡ (or long-press it) to move it; 'Reset order' puts back the original order.",
        "Reset order" to "Puts the links of the main Settings page back in their original order.",
        // ---------------------------------------------------------------- Export
        "Include saved passwords" to "The export file also holds the passwords of your servers, encrypted with the passphrase you type. Without a passphrase, passwords are left out.\n\n" +
            "Keep the file private anyway, and remember the passphrase: it can't be recovered.",
        "Everything" to "Saves the whole setup: settings, NAS, VPN, Internet sources, passwords (with a passphrase), radio favourites and saved radio songs, playlists, alarms and clock, visualisation, subtitles, resume positions, per-video choices, ReplayGain values kept in the app and file associations. Everything the app keeps is in one of these parts.\n\n" +
            "While ticked, the other boxes are greyed — they're all included. Untick it to choose part by part.",
        // ---------------------------------------------------------------- Settings groups (main page links)
        "Audio" to "Start volume, preamp, ReplayGain, loudness and treble, the sound engine and per-output settings (speaker, headphones, each Bluetooth device).",
        "Playback & gestures" to "Gestures in the video player, resuming videos, background playback and its battery setting.",
        "Video" to "Picture (decoding), subtitle format, subtitle languages and downloads, the reaction time for quick sync, on-screen button size, the clock on the video, Bluetooth audio sync, video lists autoscroll and rotation. Format, Rotate, hue, saturation and the clock's on / off are also in the video player's Picture tile; the sound sync in its Sound tile.",
        "Radio" to "Keeping the radio ready to save songs, the buffer, where and how saved songs are stored, free-space limits.",
        "Look" to "Colours, button size, menus and pop-ups, list row spacing, the order of the player rows and of these links.",
        "Library & files" to "Indexing of network folders, scanning, watching folders, album pictures, removed files.",
        "Network & NAS" to "SMB1, Spotify links and how home servers are reached.",
        "VPN" to "Reaching your NAS away from home: VPN status, asking to start it, the VPN app and your servers' VPN addresses.",
        "Alarm clock" to "Alarms, what wakes you and how, snooze, wake check, the clock's look and the screen saver.",
        "Visualisation" to "Patterns and colours shown with the music, and the frequency range they follow.",
        "Export / import" to "Save your setup to one file, or bring one in — whole or part by part.",
        "Logs" to "What the app did and why something failed, page by page; the sound check, collecting error logs to send, and caches.",
        // ---------------------------------------------------------------- Clock aspect
        "24-hour" to "The digital clock shows 0–23 h. Off: 12-hour with AM / PM.",
        "Seconds" to "Shows the seconds hand (analogue) or seconds digits (digital). Off: a calmer clock that changes once a minute — slightly less battery on the screen saver.",
        "Charging dimming" to "How dark the clock screen saver gets while the phone charges, for a bedside phone at night. Only the screen saver dims, never the clock in the player.",
        "Thickness" to "Thickness of the hands and lines of this clock design. Each design keeps its own value.",
        "Circle size" to "Size of the clock's round face inside its square.",
        "Date size" to "Size of the date shown on the clock.",
        "Ring" to "The circle around the clock face: shown or hidden.",
        "Ticks" to "The hour (and minute) marks around the face.",
        "Hands" to "Style of the clock's hands.",
        "Digits size" to "Size of the hour digits around the face or of the digital time.",
        "Bold digits" to "Heavier digits, easier to read from across a room.",
        "Date under the time" to "The date sits under the time instead of inside the face; never covered by the hands.",
        "Dimming" to "How dark the clock gets.",
        "Start date" to "The first day this alarm can ring; the repeat (days or dates) begins from there.",
        "Button" to "A snooze button on the ringing screen: tap the value to choose its snooze time.",
        // ---------------------------------------------------------------- Visualisation
        "Movement" to "How fast the pattern moves and changes shape with the music. Low is calm, for a bedside screen; high is lively.",
        "Colour mixing" to "How much neighbouring colours blend into each other: low keeps clear patches, high gives soft gradients.",
        "Colour speed" to "How fast the colours drift through your chosen colours.",
        "Definition" to "How fine the pattern is drawn: more definition is sharper but uses more battery on long sessions.",
        "Brightness" to "Overall brightness of the visualisation (the full-screen visualisation's own brightness is changed by sliding up / down on the left half of the screen; the right half sets the sound volume).",
        "Frequencies followed" to "The part of the sound the pattern follows, from bass to treble. Narrow it to the bass to move with the beat; widen it for everything.",
        // ---------------------------------------------------------------- Permissions (setup wizard)
        "Notifications" to "Lets the app post notifications: the player's controls in the notification shade and on the lock screen, the alarm notice with Snooze / Stop, and the next alarm.\n\n" +
            "Without it, playback still works inside the app, but there are no controls outside it and alarms ring without their notice.",
        "Music and videos" to "Lets the app read the songs and videos stored on the phone and the SD card (through Android's media index).\n\n" +
            "Without it, the Library only shows NAS and Internet sources.",
        "Nearby devices (Bluetooth)" to "Lets the app see the names of Bluetooth outputs and ask which codec (SBC, AAC, LDAC…) and rate they use; needed for the Bluetooth quality mode.\n\n" +
            "Without it, Bluetooth still plays, but outputs show without names and codec details.",
        "Alarms and reminders" to "Lets alarms ring exactly on the minute, even with the phone asleep (Android's exact alarms).\n\n" +
            "Without it, Android may deliver alarms minutes late, or not at all in deep sleep.",
        "Full-screen notifications" to "Lets the ringing alarm screen open above the lock screen, so you can stop or snooze it without unlocking.\n\n" +
            "Without it, a ringing alarm only shows as a notification.",
        "Battery unrestricted" to "Tells Android not to pause the app in the background, so playlists, radio recordings and alarm preparation keep going with the screen off.\n\n" +
            "The app only works in the background while it plays, records or prepares an alarm.",
        "Calendar" to "Lets the app add your alarms to the phone's calendar (on the calendar you choose), so they show next to your appointments. Nothing else in your calendar is read or changed.",
        "Location (optional)" to "Lets the clock's weather follow where you are. Only a rough location is used, once in a while.\n\nWithout it, the weather is for the city you choose on the Alarm clock page.",
        "Screen saver" to "Android shows a screen saver while the phone charges; choose 'prj007 clock' in Android's screen saver settings to see the app's clock there.\n\nNothing to grant: it's a choice in Android's settings.",
        // ---------------------------------------------------------------- File associations (2026-11-22 08:24)
        "File associations" to "Which media files and radio links open with this app when you open them from another app (file manager, mail, downloads, messages, a web page's icy:// link).\n\n" +
            "Each type has a switch: switched on, Android offers prj007 for that type; switched off, it doesn't (the app still plays those files from its own Library). Web links (http / https) aren't set here.\n\n" +
            "\"Main app\" means Android opens that type with this app without asking. Android doesn't let an app make itself the main app: you choose it in Android's own list (\"Always\"), and when another app is the main one you clear it in that app's settings first. \"Make it the main app…\" under a type walks you through it and checks the result.\n\n" +
            "Uninstalling the app removes all of this by itself: Android deletes every type the app was offered for and every \"Always\" choice made for it, and the types go back to the other apps or to Android's question. An update keeps them as set.",
        "Register for a type" to "The app is now offered for this type: when you open such a file or link from another app, prj007 is in Android's list. To make it open them without asking, use \"Make it the main app…\" under the type.",
        "Deregister a type" to "The app is no longer offered for this type: Android won't list it, and if it was the main app for it, another app (or Android's question) takes over. Its own Library still plays these files.",
        "Register for every type" to "Switches every type on at once: audio and video files, radio playlists and radio links. Android then offers prj007 for all of them; the main app for each stays as it is.",
        "Deregister every type" to "Switches every type off at once: Android no longer offers prj007 for any file or radio link from other apps. Nothing else changes; the app's own Library plays as before.",
        "Any other audio" to "Kept for compatibility: prj007 is offered for every audio type, also rare ones not listed above (and the listed ones too). Switched on (default), a listed type switched off is still offered through it; switch this off too to take the app away from that type completely.",
        "Any other video" to "Kept for compatibility: prj007 is offered for every video type, also rare ones not listed above (and the listed ones too). Switched on (default), a listed type switched off is still offered through it; switch this off too to take the app away from that type completely.",
        "Stop being the main app" to "Every type that opens with prj007 without asking goes back to Android's question (or to another app set as main). The types stay registered, so the app is still offered in the list.",
    ) + Associations.TYPES.filter { !it.isAny }.associate { t ->
        t.label to (if (t.isLink) "Links starting with ${t.exts} (internet radio and streams) " else "${t.label} files (${t.exts}) ") +
            "opened from another app. The switch says whether prj007 is offered for them; the line under it says who opens them now: this app as the main app, Android's question each time, or another app.\n\n" +
            "\"Make it the main app…\" shows the steps Android allows: clear the other app's default if there is one, then open one such " + (if (t.isLink) "link" else "file") +
            " and choose prj007 → \"Always\". Nothing is played during that test."
    }

    /** The setting's own explanation (null when it has only the general one). */
    fun own(title: String): String? = texts[title]

    fun text(title: String, hint: String): String {
        texts[title]?.let { return it }
        texts.entries.firstOrNull { title.startsWith(it.key) }?.let { return it.value }
        return if (hint.isNotEmpty()) hint + "\n\nChanges apply at once and stay until you change them again; the setting is saved with your setup."
            else "This setting applies at once and is saved with your setup."
    }
}
