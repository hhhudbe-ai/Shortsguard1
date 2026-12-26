# ShortsGuard

An Android app that limits YouTube Shorts, Instagram Reels, TikTok and other short-video feeds.

## How a day works (limits are fixed)

1. From 00:00 you get 5 minutes of free short-video time. The clock only runs while a short-video screen is visible.
2. When the 5 minutes are used up you get a buzzing notification: "Still scrolling? Are you sure?"
3. After 5 more minutes of scrolling, the ShortsGuard window pops up: Shorts are blocked for 2 h 30 min.
4. While blocked, tapping a Shorts/Reels icon walks you straight back out.
5. When the block ends a fresh round starts. At 00:00 everything resets.

## Get an APK

### Option A - Android Studio (easiest)
1. Install Android Studio and choose **Open** on this folder. Let Gradle sync.
2. Plug in your phone (USB debugging on) and press **Run**, or use **Build > Build APK(s)**.
   The file is at `app/build/outputs/apk/debug/app-debug.apk`.

### Option B - GitHub Actions (no installs)
1. Create a new GitHub repository and upload this folder.
2. Open the **Actions** tab > **Build APK** > **Run workflow**.
3. When it finishes, download the `ShortsGuard-debug-apk` artifact and unzip it.

## First launch on your phone

1. Install the APK (allow "Install unknown apps" if asked).
2. Open ShortsGuard and follow **Finish setup**:
   - **Accessibility**: Settings > Accessibility > ShortsGuard > On.
     On Android 13+ the switch is greyed out for apps installed from a file. Open
     **App info > (three dots) > Allow restricted settings**, then try again.
   - **Notifications**: tap Allow.
   - **Battery**: set ShortsGuard to Not optimised.
3. Go to **Settings > Demo timers** (20 s free, 30 s warning, 2 min block), open YouTube Shorts, and watch the whole flow in about a minute.
   Switch Demo timers off afterwards.

## Good to know

- Short-video screens are recognised from view ids / the selected tab. Apps rename these now and then,
  so if a future update stops being detected, edit `data/SupportedApps.kt` (one file). The "Last short-video
  screen seen" line in Settings shows what the app detected, which helps when adjusting.
- TikTok, Likee, Kwai and Triller are blocked as whole apps. Facebook Reels detection is experimental.
- The accessibility service reads the screen only to detect short-video screens. Nothing is stored or sent anywhere (the app has no internet permission).

## v2 changes

- Protected-app switches and the "Reset today" button are gone.
- While blocked, the block window offers "Read a book" (opens an installed reader, e.g. Play Books or Kindle)
  and "Play Blackjack" (opens Blackjack 21 by Kama Games, package `com.kamagames.blackjack`, showing its real icon).
- Uninstall / switch-off gate: opening ShortsGuard's uninstall dialog, its App info page or its Accessibility
  service page sends you to a questionnaire (a "why" question + 15 answers of at least 100 characters, no pasting).
  Completing it unlocks those screens for 10 minutes. Wording of system screens differs per phone, so detection
  is best effort (English / Russian / Uzbek keywords). Edit `service/GateGuard.kt` to add more.

## v3 change

- Check-in popup: after every 30 minutes of active screen time (a screen-off gap of 5+ minutes counts as a break
  and restarts the count) a full-screen popup asks "What the fuck are we doing right now?" with a 5-second pause
  before you can answer. It waits if you are on a call or on the lock screen. Wording is one line in `ui/CheckInActivity.kt`.
  Demo timers shrink the interval to 1 minute for testing.

## v4 changes

- Gate no longer fires on battery / notification pages (only on uninstall / stop / switch-off wording).
- Battery button now opens the small "always run in background" dialog.
- Fixed signing key (app/debug.keystore): new builds install over old ones without uninstalling.

## v5 changes

- Settings screens never trigger anything. Only the system uninstall confirmation opens the questionnaire (installing updates is not blocked).
- Free scrolling is fixed at 10 min per round and the extra time after the warning at 5 min.

## v6 change

- The check-in popup is always every 30 minutes of active use; Demo timers no longer shorten it.

## v7 changes

- Check-in: you must write what you are doing before the buttons work. Leaving without writing brings it back. The text is not saved.
- Long YouTube videos: more than 40 minutes in a row blocks YouTube for 4 hours (a 5-minute break restarts the count).
- Free scrolling 5 min, extra time 5 min, block 2 h 30 min. The "Your limits" settings card is removed.
- Sleep time 23:00 to 06:30: warnings 30/20/10/5 minutes before, social media, Google, browsers and Blackjack blocked,
  colour inversion, and a 15-minute STOP lock after 1 minute of use. Calls and the Clock alarm keep working.
- No network permission; the APK is no longer debuggable.

### One-time step for colour inversion (needs a computer with adb)

    adb shell pm grant com.shortsguard.app android.permission.WRITE_SECURE_SETTINGS

Turn USB debugging off again afterwards.

## v8: what the check-in buttons do

"Social" means YouTube, Instagram and X, both the apps and their websites.

- Something that matters: if you spent 30 minutes on social (adds up across check-ins until a 5-minute break), all three are blocked for 6 hours.
- Resting on purpose: before 19:00 YouTube is blocked for 3.5 hours. From 19:00 you get 1 hour of long videos, then YouTube is blocked until 23:00.
- Wasting time: all three are blocked for 2 hours.
- After a block you get 30 minutes (long videos, Instagram, X), then the check-in comes back. Resets at 06:30.

## v10: night mode blocks every app

From 23:00 to 06:30 only banking and sign-in apps, Telegram, alarm apps, calls, the home screen, ShortsGuard and
system apps open. Warnings now come 30, 20, 10, 5 and 1 minute before. Lists are in SleepMode.kt.
