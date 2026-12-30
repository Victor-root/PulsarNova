# Privacy policy

Effective 30 December 2026. Applies to the PulsarNova launcher app
(`fr.vroot.pulsarnova`) wherever it is installed from: F-Droid or GitHub.

## In short

PulsarNova collects no data. It has no analytics, no ads, no accounts and no
tracking. Everything it reads stays on your device, and nothing is sent to
the developer or anyone else.

It has the internet permission for one optional feature of the Android TV
home: showing the pictures that apps like YouTube give only as web addresses.
It is off by default, and PulsarNova makes no connection until you turn it on.
On a phone, PulsarNova never connects to anything.

## What PulsarNova reads locally

Each of these is used only on the device, only for the feature named, and
most are off until you turn the feature on.

| Access | Used for | When it is asked for |
| --- | --- | --- |
| Installed apps (`QUERY_ALL_PACKAGES`) | Showing your apps in the drawer, on the home screen and in search, and the Activities picker | Granted at install; a launcher needs it to work |
| Contacts (`READ_CONTACTS`) | Contacts in search results and the feed's contacts card | Only when you turn on contact search or that card |
| Calendar (`READ_CALENDAR`) | The feed's upcoming events card | Only when you add that card |
| Notification access | Notification badges, notifications in an app's long-press menu, the feed's media card, and on Android TV the notifications panel and popups | Only when you turn on one of these |
| Display over other apps | On Android TV, notifications shown for a few seconds in a corner of the screen | Only when you turn on notifications on screen |
| Rows of the video apps (`READ_TV_LISTINGS`) | On Android TV, showing on the home the films and episodes other apps publish for it | Only when you allow it, in the welcome or in the settings |
| Usage access | On Android TV, which apps were used last, for the list of recent apps | Only when you turn on "Recent apps" |
| Accessibility service | Locking the screen, opening Recent apps and opening Quick settings from a gesture. It reads no screen content and nothing you type | Only after you agree in PulsarNova's dialog and switch it on in Android's settings |
| Accessibility service on Android TV | Only on TVs whose system already opens a list of its own on two presses of Home: taking the second press, to open PulsarNova's list instead. Android passes every key of the remote through it: only the Home key is looked for, nothing is recorded, and it does not read the screen | Only when you turn on "Recent apps" on such a TV. Turning the option off turns the service off |
| Device admin (force lock only) | Locking the screen from a gesture, as an alternative to the accessibility service. It can't wipe data or change passwords | Only if you choose this lock method |
| Shizuku or root | On Android TV, becoming the default home and getting the permissions above without a computer, bringing the TV's own home back, and the pictures and the Close button of the recent apps | Only if you choose one of them |
| Phone (`CALL_PHONE`) | Direct dial shortcuts placed on the home screen | The first time you tap one |
| Post notifications | The "Test notification badge" row in Settings | Only when you tap that row |
| Private space apps (`ACCESS_HIDDEN_PROFILES`) | Showing Android 15+ private space apps while PulsarNova is your home app | Granted at install |
| Set wallpaper, close apps, request uninstall | Setting a wallpaper you picked, the optional Close app row, and uninstalling an app you chose | Granted at install; used only when you take that action |

## What PulsarNova stores locally

Your layout, settings, icons, folders, drawer groups, automatic backups and
a crash log are kept in PulsarNova's private app storage on your phone.
Uninstalling PulsarNova, or clearing its storage, deletes them.

With "Recent apps" on and Shizuku running, PulsarNova also keeps, on Android TV,
a picture of the screen of the last apps you left with the Home key: one per
app, ten at most, in the same private storage, never sent anywhere. Closing an
app from the list deletes its picture, turning the option off deletes them all.

## When something leaves your phone

Only when you do it yourself:

- **Pictures from the Internet (Android TV only, off by default).** Some apps
  publish the pictures of their rows on the TV home as web addresses. This is
  why PulsarNova needs the internet permission. Once you turn the option on, it
  downloads those pictures, over HTTPS only, from the addresses the apps give.
  The server that holds a picture sees your IP address and the name
  PulsarNova, as with any download; no cookies, account or other data are sent.
- **Web search.** Tapping a web search result opens your browser with your
  query on the search engine you picked. From then on that search engine's
  and that browser's privacy policies apply.
- **Sharing.** Export backup and Share crash log hand a file to the app you
  choose. The crash log holds the error, the app version and the device
  model, and is sent only if you share it.
- **Report an issue** opens a new GitHub issue in your browser with the app
  version, Android version and device model filled in. You can edit or
  remove these before posting.
- **Android backup.** If Android's own backup is on, it may back up your
  PulsarNova layout and settings or copy them to a new phone. Search history,
  app usage, automatic snapshots and crash logs stay in local app storage.

## Children

PulsarNova is not aimed at children and collects no data from anyone.

## Changes

Changes to this policy are published in this file in the source repository,
with a new effective date. Its history is public.

## Contact

Questions: open an issue at https://github.com/Victor-root/PulsarNova/issues.
