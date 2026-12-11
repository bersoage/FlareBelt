<p align="center"><img src="design/portada/portada.png" alt="FlareBelt: your movie and TV show library for Android TV and phones"></p>

<p align="center"><b>English</b> · <a href="README.es.md">Español</a></p>

<p align="center"><video src="design/promo/flarebelt-promo-en.mp4" controls muted width="100%"></video></p>
<p align="center">▶ <a href="design/promo/flarebelt-promo-en.mp4">Watch the 53-second promo</a> (with sound)</p>


# FlareBelt

**Your library of local movies and TV shows for Android TV and phones, synced with [Simkl](https://simkl.com).** It indexes what you have on the TV, on a USB flash drive or hard drive, and on your PC over the network (SMB), matches it with TMDb and shows it with backdrops, posters and full details pages. It's *NOVA Video Player's library without its flaws*.

Recommended player: **[JustAnotherPlayer](https://github.com/bersoage/JustAnotherPlayer)**, by the same author. FlareBelt installs it, hands it the video and knows how far you watched. If the video has no subtitles in your language, Just translates the ones inside the file. You can also pick another player.

> Status: **beta**, under development and used every day. Betas are published in [Releases](https://github.com/bersoage/FlareBelt/releases) and the app tells you when a new one is out.

## 🌍 In 13 languages

English, Español, Português (Brasil), 简体中文, 日本語, 한국어, Deutsch, Français, Italiano, Русский, Türkçe, Bahasa Indonesia and हिन्दी. It follows your device's language, or pick one in **Settings › Language** — look for the translate icon (two speech bubbles, 文 and A), so you can find it even if the menus are in a language you can't read. Spotted a bad translation? [Open an issue](https://github.com/bersoage/FlareBelt/issues) with the original phrase and how it should read.

## 🌐 Subtitles in your language, always

No video is left without subtitles in your language:

1. **If the video has them**, they're picked automatically.
2. **If it doesn't**, FlareBelt finds them on OpenSubtitles and saves them next to the video.
3. **And if there are none there either**, JustAnotherPlayer **automatically translates** the subtitles inside the file while you watch. It runs on the device with Google ML Kit, **offline** once the language is downloaded, and can show the original in small type underneath.

The “Subtitles” filter in Movies and TV Shows tells you which videos don't have them in your language.

## ✨ What it does

### 📚 A library that doesn't break
- **Sources:** device storage, USB drives, hard drives or SD cards, and Windows shared folders over the network (IP or name, username and password).
- **File fingerprint:** rename or move a video and it's recognized, not duplicated.
- **Never deletes what it can't see:** if the PC is off or the USB drive unplugged, the source shows as “offline” and comes back on its own when it responds.
- **Plug-in alert** for a new USB drive, hard drive or SD card: “Find my videos” indexes it all in one step.
- **3-step welcome** the first time: your videos, your network PC and Simkl.
- **“From where?”:** each location with its icon, size, free space and usage bar.
- **Backup and restore** of the index, also from another folder, a USB drive or the PC.

### 🎬 Recognizes everything
- Matching with **TMDb**, including localized and alternative titles.
- Movies and TV shows apart, **collections**, genres, cast and images of your choice.
- **Manual fixes:** fix one episode and every episode of that show is fixed, including the ones that arrive later.
- What it can't recognize goes to “Other videos” and is retried automatically.

### 🔄 Real Simkl sync
- Sign in with a code from a browser, no passwords typed on the TV.
- **Two-way sync**, queued when offline: saved on the device first, uploaded afterwards.
- Watched at 90%, **In progress** (“Continue watching”) and **Upcoming**, with the episodes on the way.
- Bulk marking: season watched, “up to here”, watched or unwatched.
- **Personal rankings:** your 1–10 star ratings, with genres and filters. Rate from the details page and it goes up to Simkl. **My favorites** filter in Movies and TV Shows.

### 🖥️ Built for the remote
- Icon side menu that expands with focus, rotating featured banner with full-screen backdrops, and details pages with technical badges: 4K, HDR10, HDR10+, Dolby Vision, audio and subtitles.
- Focus never gets lost or jumps to the menu on its own.
- Search with an alphabet bar, quality, HDR and format filters, and **online subtitles** (OpenSubtitles) saved next to the video.
- Intro animation with sound, which can be turned off or muted.

### 📱 Also on phones
- Header with the logo, shortcuts to Movies, TV Shows, In progress and Upcoming, and a bar with Home, Collections, Index and Settings.
- **Four widgets:** Up next, Upcoming episodes, Unwatched movies and Coming soon.

## 📸 Real screenshots (Android TV)

| | |
|---|---|
| ![Home](design/capturas/fb-01-inicio.png) | ![Movies](design/capturas/fb-02-pelis.png) |
| **Home:** continue watching, featured and sources | **Movies:** featured, recently added and genres |
| ![Movie details](design/capturas/fb-03-ficha.png) | ![TV show details](design/capturas/fb-05-serie.png) |
| **Details:** versions, technical badges and your rating | **TV show:** seasons, resume and stars |
| ![Filters](design/capturas/fb-02c-grilla.png) | ![Rankings](design/capturas/fb-06-rankings.png) |
| **Filters:** quality, HDR, audio, subtitles and favorites | **Personal rankings** by stars and genres |
| ![JustAnotherPlayer](design/capturas/jap-01-reproduciendo.png) | ![Subtitles](design/capturas/jap-02-subtitulos.png) |
| **JustAnotherPlayer**, opened from FlareBelt | **Subtitles in your language**, translated on the fly if the video doesn't have them |

<sub>Screenshots taken with the interface in Spanish.</sub>

## 📥 Install

1. Download the latest beta from this fixed link: [`FlareBelt.apk`](https://github.com/bersoage/FlareBelt/releases/latest/download/FlareBelt.apk).
2. Install it on the TV (with a flash drive or an app like Downloader) or on your phone.
3. Follow the welcome: choose where your videos are and, if you like, connect Simkl.

## Why it exists

NOVA Video Player has a great library, but it disconnects from Trakt and loses everything, wipes the index if the PC is off when it opens, rebuilds the library when the IP changes, treats a renamed file as new and doesn't sort by exact release date. FlareBelt does the same job without those flaws.

## Documentation (in Spanish)

| Document | Contents |
|---|---|
| [docs/REQUISITOS.md](docs/REQUISITOS.md) | Full functional specification |
| [docs/UI.md](docs/UI.md) | Screens, mockups and style |
| [docs/ARQUITECTURA.md](docs/ARQUITECTURA.md) | Stack and technical design |
| [docs/NOVA-REFERENCIA.md](docs/NOVA-REFERENCIA.md) | What NOVA does and which flaws to avoid |
| [docs/PENDIENTES.md](docs/PENDIENTES.md) | Open decisions |
| [CLAUDE.md](CLAUDE.md) | Instructions for working on the project with Claude Code |

## Help FlareBelt keep growing

FlareBelt is free and ad-free. Your support helps us maintain the project, keep improving it and build new features.

<p>
  <a href="https://paypal.me/bersoage"><img src="docs/apoyo/paypal.svg" height="44" alt="PayPal"></a>&nbsp;
  <a href="https://cafecito.app/bersoage"><img src="docs/apoyo/cafecito.svg" height="44" alt="Cafecito"></a>
</p>

**PayPal:** from any country, with a card or PayPal account · **Cafecito:** from Argentina, with Mercado Pago

## 📄 License

FlareBelt is free software under the **[GNU GPL v3](LICENSE)**: use it, study it, change it and share it, as long as your changes stay free too.

---

Made by **@Sr.BernS - Bernardo Soage - Corrientes Argentina**
