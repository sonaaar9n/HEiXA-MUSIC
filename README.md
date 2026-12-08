# HEiXA MUSIC

Offline, lite, Nothing-OS styled (dot-matrix) local music player. Playback is the Android platform
`MediaPlayer` only (no ExoPlayer / mpv), made smooth with:

- gapless transitions (`setNextMediaPlayer` preload), skip without silent gap, soft fade in/out
- one fixed audio session: Equalizer + Bass + Loudness stay on across tracks
- audio focus, ducking, headset-unplug pause, MediaSession (Bluetooth / lockscreen controls)
- queue (play next / add / reorder), shuffle, repeat, sleep timer (minutes / end of track)
- restores last queue + position, skips unplayable files
- dot-matrix "HEiXA MUSIC" intro on every launch, dot font, stepped (cheap) dot animations

## Build (GitHub)
1. Upload this folder to a GitHub repo.
2. Actions > "HEiXA MUSIC - Android Build" > Run workflow.
3. Download the `HEiXA-MUSIC-apk-*` artifact (debug + release APK; both installable).

Optional own signing key: add secrets `HEIXA_KEYSTORE_BASE64`, `HEIXA_KEYSTORE_PASSWORD`,
`HEIXA_KEY_ALIAS`, `HEIXA_KEY_PASSWORD`. Without them release is signed with the debug key.

Local: `./gradlew :app:assembleDebug` (JDK 17, Android SDK 36).
