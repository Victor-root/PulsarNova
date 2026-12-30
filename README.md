<div align="center">

<img src="docs/logo.svg" width="120" height="120" alt="PulsarNova logo">

# PulsarNova

**A free and endlessly customizable home screen for phones, tablets and Android TV.**<br>
**No ads, no tracking, no Google services.**

![Android](https://img.shields.io/badge/Android-9%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)
![Android TV](https://img.shields.io/badge/Android%20TV-included-3DDC84?style=for-the-badge&logo=androidtv&logoColor=white)
![License](https://img.shields.io/badge/license-AGPL%20v3-1976D2?style=for-the-badge)

</div>

---

## 📸 Screenshots

<p align="center"><strong>📱 Mobile</strong></p>
<p align="center">
<picture><source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/phone-dark.webp"><img width="620" alt="Two phones: on the first, the home screen, the app drawer, a folder and the long-press menu; on the second, the theme gallery, then each theme applied" src="docs/screenshots/phone-light.webp"></picture>
</p>

<p align="center"><strong>📺 Android TV</strong></p>
<p align="center"><img width="820" alt="Browsing with the remote on Android TV: the apps, the films to resume, the latest additions, then the list of all apps" src="docs/screenshots/tv.webp"></p>

---

## ✨ Highlights

- **Everything can be adjusted**: grid, icon size, labels, margins, a dock with several pages, animations and scroll effects. Visual settings show live in a preview of **your own home screen**.
- **Theme gallery**: 8 complete looks, wallpaper included, applied in one tap and undone just as easily.
- **Icons**: icon packs, 15 shapes plus your own, themed icons, a glass effect, and your own picture for any app.
- **App drawer** as a grid, pages or a list, with tabs, folders, hidden apps and a separate work profile.
- **Folders**: 7 preview styles, windowed or full screen, and "swipe to open": a tap launches the first app, a swipe opens the folder.
- **Search** through apps, their shortcuts, contacts and folders, with a calculator and conversions.
- **Gestures** with one or two fingers, pinch and double tap, each tied to the action you choose.
- **Long-press menu** in 4 styles, with the app's shortcuts and notifications.
- **Feed**, optional, to the left of the home screen: now playing, calendar, favourite contacts, widgets and your own cards.
- **Backups**, automatic or to a file, and you can bring your home screen over from another launcher's backup.

---

## 📺 Android TV

The same APK holds a real home screen for the TV, designed for the remote. It is strongly inspired by the one in **Android TV 8**, which I thought was brilliant to use: one row per app, everything a few key presses away, and nothing in your way. I kept that spirit, with a good dose of modern polish on top.

- **Your apps as banners**, in the order you want, over a background that takes the colours of whatever you select.
- **Continue watching**, and the rows published by your video apps, such as Jellyfin or [Melyxar](https://github.com/Victor-root/Melyxar). You choose which ones to show.
- **Notifications** in a panel and, if you like, for a few seconds in a corner of the screen, over other apps.
- **Recent apps**: pressing Home twice opens them over the current app, without leaving it, with a picture of each. Switch apps or close one, even on TVs that offer nothing for it. On those that already have their own list, like the Nvidia Shield, it can take its place.
- **Two home styles**, app shortcuts, search, and an option that frees memory on small boxes.

### 🔓 Making it your TV's home screen

> [!IMPORTANT]
> **Google locks the Android TV home screen**: on most TVs, no setting lets you change it. **Install and start Shizuku first**, and everything else becomes easy.

**With [Shizuku](https://github.com/RikkaApps/Shizuku), strongly recommended** (or a compatible equivalent, no root needed)

1. Install Shizuku on the TV and start it by following [its guide](https://shizuku.rikka.app/guide/setup/).
2. In PulsarNova, choose Shizuku to make it the default home, then accept the request.

This is also how PulsarNova gets its other permissions (notifications, recent apps), with no computer and no command to type. And the original home stays installed: you can bring it back whenever you want.

**Without Shizuku**

- **Root**: a single authorization to accept.
- **A computer with ADB**: one command to copy for each permission, PulsarNova shows it.
- **Android's own window**: the few TVs that let you choose the home, such as those running LineageOS, offer it directly.

Only the pictures of the recent apps need Shizuku to be running. Without it, the apps' banners are shown instead.

---

## 🔒 Privacy

- **Nothing is collected**: no account, no statistics, no ads. Everything stays on the device.
- **No Google services**: PulsarNova needs them nowhere, so it feels at home on an Android without Google.
- **The Internet permission has a single use**: showing, on Android TV, the pictures that some apps only provide as web addresses. The option is off by default. On a phone, PulsarNova never connects.

Every permission is detailed in the [privacy policy](PRIVACY.md).

---

## 📥 Download

PulsarNova will **never** be published on the Google Play Store. I don't want to depend on Google, pay for the right to share a free app, or bow to rules that change whenever Google feels like it. To me, that goes against the very spirit of open source.

I recommend installing PulsarNova with **[Omnify](https://github.com/Victor-root/Omnify)**, my app store: an F-Droid client that also installs and updates apps published directly on GitHub, GitLab or Codeberg. You get every update as soon as it is out, without having to go and fetch it by hand.

<p align="center">
  <a href="https://victor-root.github.io/Omnify/add.html?url=https%3A%2F%2Fgithub.com%2FVictor-root%2FPulsarNova"><img src="https://victor-root.github.io/Omnify/assets/get-it-on-omnify.svg" alt="Get it on Omnify"/></a>&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;<a href="https://github.com/Victor-root/PulsarNova/releases"><img src="docs/get-it-on-github.svg" alt="Get it on GitHub"/></a>
</p>

---

## 🤝 Contributing

[Bug reports, ideas and questions](https://github.com/Victor-root/PulsarNova/issues), translations and **pull requests** are welcome. PulsarNova comes in 9 languages: Brazilian Portuguese, English, French, German, Italian, Polish, Russian, Simplified Chinese and Spanish. To improve one or add a new one, everything is explained in [TRANSLATING.md](TRANSLATING.md).

---

## 🔀 Why this fork?

A home screen sees all your apps, and often your notifications. I don't trust closed source apps with that. So I needed two things: a **free equivalent of Nova Launcher** for my phone, and a **real launcher for Android TV**.

**Supernova**, by [tanujnotes](https://github.com/tanujnotes), was the best base to get there. But its author [does not accept pull requests](https://github.com/tanujnotes/Supernova/pull/151): the code is published, yet nobody else can take part in it. To me, that is not real open source.

And even without that, a complete Android TV home and this many changes on mobile don't fit in a pull request. **A fork was the only option.** I still thank its author: without their work, PulsarNova would not exist.

---

## 💜 Supporting the project

PulsarNova is free, and will stay that way. I develop it in my spare time, because I love open source and want a home screen people can trust.

The simplest way to help costs nothing: **⭐ star the repository**. It helps other people discover PulsarNova, and shows me the project is worth the time I put into it. A bug report or a translation helps a lot too.

And if you feel like giving something back, you can, with no obligation whatsoever:

- **Bitcoin (BTC)**: `bc1q0juq85jc0ja56uw6y3vgr027czsw26cam926tn`
- **Monero (XMR)**: `8BwqFRk7ofSLkYq2gtRyWEBQit86C58M6SebpEL7kP5R2vWPsAUGobGDMfR3aKA1jHJ5Qp8qbYyNLZLFv9z6YBdaKixGyPt`

---

## 🙏 Credits

- Original app: [Supernova](https://github.com/tanujnotes/Supernova), formerly Super Launcher, by [tanujnotes](https://tanujnotes.github.io).
- Icons: [Tabler Icons](https://tabler.io/icons), MIT license.
- Fonts of the TV home: [Space Grotesk](https://github.com/floriankarsten/space-grotesk) and [Inter](https://github.com/rsms/inter), SIL Open Font License 1.1.
- Setup as the TV home: [Shizuku API](https://github.com/RikkaApps/Shizuku-API), Apache License 2.0.
- Films seen in the screenshots: [Blender Studio](https://studio.blender.org/films/) and [Pepper & Carrot](https://www.peppercarrot.com/) by David Revoy, Creative Commons Attribution licenses.

---

## 📄 License

AGPL v3, the license of Supernova. See [LICENSE](LICENSE).
