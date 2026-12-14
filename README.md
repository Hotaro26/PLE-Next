![HEAD](https://socialify.git.ci/Hotaro26/PLE-Next/image?description=1&font=Jost&forks=1&issues=1&logo=https%3A%2F%2Fi.postimg.cc%2FL4c2ZS1x%2FPLEnhanced.png&name=1&owner=1&pattern=Transparent&pulls=1&stargazers=1&theme=Auto)

<p align="center">
<b>PLE-Next</b> is an active feature fork of <a href="https://github.com/Mahmud0808/PixelLauncherEnhanced">Pixel Launcher Enhanced</a>, combining deep Pixel Launcher &amp; Launcher3 customization, a unified <b>Soft Blur / Liquid Glass</b> engine, <b>Smart App Grouping</b>, and full <b>XMorphClock</b> lockscreen &amp; widget integration in one Xposed module.
</p>

## 🚀 Why PLE-Next?

PLE-Next expands on upstream Pixel Launcher Enhanced with cohesive glass/blur rendering, lockscreen clock &amp; shortcut widgets, and smart drawer organization:

- **XMorphClock Integration (Built-In):** Design and customize lockscreen clocks and widgets directly from PLE-Next's Home screen — including Analog/Digital/Word clocks, Calendar Events, Weather, Lyrics, Bluetooth/Battery rings, and **App Icon Shortcut** widgets (with optional password/unlock bypass and Solid, Soft Blur, or Glass styles).
- **Unified WallpaperGlass Engine:** Consistent **Soft Blur** and **Liquid Glass** rendering across Home icons (excluded cleanly from Recents), Dock, Search Bar, Folders, Widgets, Lockscreen Notifications, Lockscreen Shortcuts, and XMorphClock cards — backed by `LruCache` backdrop caching and automatic wallpaper-change tracking.
- **Smart Drawer (Smart App Grouping):** Categorized, auto-sized app group cards (Games, Social, Media, Productivity, News, Other, and custom bags) with drag-and-drop ordering, custom icons/names, pinned apps row, system/hidden apps toggle, and auto-return when deleting custom bags.
- **Safe Portability:** Built-in JSON backup &amp; restore for Smart Drawer groups, order, layouts, and preferences, plus built-in GitHub update checking.

<br>
<p align="center">
  <a href="https://github.com/Hotaro26/PLE-Next/releases"><img src="https://img.shields.io/github/downloads/Hotaro26/PLE-Next/total?color=%233DDC84&logo=android&logoColor=%23fff&style=for-the-badge" alt="Downloads"></a>
  <a href="https://github.com/Hotaro26/PLE-Next"><img alt="Repo Size" src="https://img.shields.io/github/repo-size/Hotaro26/PLE-Next?style=for-the-badge"></a>
  <a href="https://github.com/Hotaro26/PLE-Next/releases/latest"><img alt="Latest Release" src="https://img.shields.io/github/v/release/Hotaro26/PLE-Next?color=%236750A4&style=for-the-badge" alt="Latest Release"></a>
</p>

# ✨ Highlights in PLE-Next

- **XMorphClock Lockscreen &amp; Widget Studio**
  - Integrated directly into PLE-Next's Home tab via a dedicated XMorphClock card and shared Xposed service.
  - **App Icon Widgets:** Place custom app shortcuts on your lockscreen clock face, choose whether tapping requires device unlock or opens directly, and style them with **Solid** (auto-contrast), **Soft Blur**, or **Liquid Glass** using the unified `WallpaperGlass` engine.
  - **Smart Calendar &amp; Live Data:** Chronological upcoming calendar event detection, weather, battery/Bluetooth levels, and music lyrics.
- **Unified Lockscreen &amp; Launcher Glass Engine**
  - Lockscreen notifications and quick shortcuts share the exact same `WallpaperGlass` Soft Blur &amp; Liquid Glass engine as Home icons and Dock (without extra thin borders).
  - Optimized `LruCache` backdrop caching and wallpaper-ID guards prevent stale blur re-application after screen-off intervals.
  - Recents thumbnails retain default/themed colored app icons cleanly when Home icons use Glass/Blur.
- **Smart Drawer (Smart App Grouping)**
  - Categorized app group cards with customizable **Box size** and **Box icon size** sliders, smooth expand/collapse animations, swipe-down to close, and back-gesture navigation without flicker.
  - **Pinned Apps Row &amp; Smart Drawer Manager:** Create, rename, drag-and-drop reorder, reset auto-groups, toggle system/hidden apps, and return apps from deleted bags back to their auto-categories.
  - **Smart Drawer Backup &amp; Restore:** Export and import Smart Drawer configuration as JSON directly in Smart Drawer Settings.

# 🌟 Feature List

> ✅ Fully supported
> ⚠️ Partially supported
> 🚫 Not supported

<details>
<summary>Home screen</summary>

| Feature                     | Pixel Launcher | Launcher3 Launcher |
|-----------------------------|:--------------:|:------------------:|
| Homescreen columns and rows |       ✅        |         ✅          |
| Icon labels on desktop      |       ✅        |         ✅          |
| Page transitions            |       ✅        |         ✅          |
| Endless page scrolling      |       ✅        |         ✅          |
| Hide At A Glance            |       ✅        |         ✅          |
| At A Glance frosted and liquid glass |       ✅        |         🚫          |
| Lock layout                 |       ✅        |         ✅          |
| Wallpaper zooming           |       ✅        |         ✅          |
| Hide statusbar              |       ✅        |         ✅          |
| Hide top shadow             |       ✅        |         ✅          |
| Dark statusbar icon         |       ✅        |         ✅          |
| Hide page indicator         |       ✅        |         ✅          |
| Dark page indicator         |       ✅        |         ✅          |

</details>

<details>
<summary>Dock</summary>

| Feature                             | Pixel Launcher | Launcher3 Launcher |
|-------------------------------------|:--------------:|:------------------:|
| Disable dock                        |       ✅        |         ✅          |
| Hide desktop search bar             |       ✅        |         ✅          |
| Search bar above dock icons         |       ✅        |         ✅          |
| Dock frosted and liquid glass       |       ✅        |         ✅          |
| Dock tint color                     |       ✅        |         ✅          |
| Floating or attached dock           |       ✅        |         ✅          |
| Dock margin, padding and corner     |       ✅        |         ✅          |
| Dock top and bottom spacing         |       ✅        |         ✅          |
| Search bar frosted and liquid glass |       ✅        |         🚫          |

</details>

<details>
<summary>Folders</summary>

| Feature                         | Pixel Launcher | Launcher3 Launcher |
|---------------------------------|:--------------:|:------------------:|
| Folder columns and rows         |       ✅        |         ✅          |
| Tap folder to open first app    |       ✅        |         ✅          |
| Folder cover mode               |       ✅        |         ✅          |
| Folder frosted and liquid glass |       ✅        |         ✅          |
| Folder background tint          |       ✅        |         ✅          |

</details>

<details>
<summary>Widgets</summary>

| Feature                         | Pixel Launcher | Launcher3 Launcher |
|---------------------------------|:--------------:|:------------------:|
| Free widget resizing            |       ✅        |         ✅          |
| Widget frosted and liquid glass |       ✅        |         ✅          |
| Remove widget backgrounds       |       ✅        |         ✅          |

</details>

<details>
<summary>App drawer</summary>

| Feature                                  | Pixel Launcher | Launcher3 Launcher |
|------------------------------------------|:--------------:|:------------------:|
| App drawer columns                       |       ✅        |         ✅          |
| Row height multiplier                    |       ✅        |         ✅          |
| Icon labels in app drawer                |       ✅        |         ✅          |
| Show long app names                      |       ✅        |         ✅          |
| Hide apps from app drawer                |       ✅        |         ✅          |
| Search hidden apps                       |       ✅        |         ✅          |
| Toggle hidden apps from homescreen popup |       ✅        |         ✅          |
| App drawer background opacity            |       ✅        |         ✅          |
| Hide scrollbar                           |       ✅        |         ✅          |
| Hide drag handle                         |       ✅        |         ✅          |
| Scroll fade                              |       ✅        |         ✅          |
| Toggle app search bar                    |       ✅        |         ✅          |
| App search bar frosted and liquid glass  |       ✅        |         ✅          |
| Quick launch                             |       ✅        |         ✅          |
| App drawer tabs                          |       ✅        |         ✅          |
| Tabs at the bottom                       |       ✅        |         ✅          |
| Edit apps in built-in tabs               |       ✅        |         ✅          |
| Disable app drawer                       |       ✅        |         ✅          |
| Smart Drawer (smart app grouping)        |       ✅        |         ✅          |
| Smart Drawer pinned apps row             |       ✅        |         ✅          |
| Custom Smart Drawer group order & icons  |       ✅        |         ✅          |

</details>

<details>
<summary>Icons</summary>

| Feature                        | Pixel Launcher | Launcher3 Launcher |
|--------------------------------|:--------------:|:------------------:|
| Icon packs with fallback order |       ✅        |         ✅          |
| Themed icon packs              |       ✅        |         ✅          |
| Per-app icons                  |       ✅        |         ✅          |
| Per-app themed icons           |       ✅        |         ✅          |
| Separate home screen icons     |       ✅        |         ✅          |
| Rename apps and shortcuts      |       ✅        |         ✅          |
| Home screen shortcut icons     |       ✅        |         ✅          |
| Custom icon shape              |       ✅        |         ✅          |
| Icon size                      |       ✅        |         ✅          |
| Text size                      |       ✅        |         ✅          |
| Remove shortcut icon badge     |       ✅        |         ✅          |
| Themed icons                   |       ✅        |         ✅          |
| Themed icons in app drawer     |       ✅        |         ✅          |
| Force themed icons             |       ✅        |         ✅          |
| Frosted and liquid glass icons |       ✅        |         ✅          |
| Custom themed icon color       |       ✅        |         ✅          |
| Notification dot count         |       ✅        |         ✅          |
| Hide notification dots per app |       ✅        |         ✅          |
| Edit app in app popup          |       ✅        |         ✅          |
| Kill app in app popup          |       ✅        |         ✅          |
| Uninstall in app popup         |       ✅        |         ✅          |

</details>

<details>
<summary>Gestures</summary>

| Feature                        | Pixel Launcher | Launcher3 Launcher |
|--------------------------------|:--------------:|:------------------:|
| Double tap actions             |       ✅        |         ✅          |
| Pinch in and out actions       |       ✅        |         ✅          |
| Icon swipe up and down actions |       ✅        |         ✅          |
| Hide gesture indicator         |       ✅        |         ✅          |
| Hide navigation bar space      |       ✅        |         ✅          |

</details>

<details>
<summary>Recents</summary>

| Feature                    | Pixel Launcher | Launcher3 Launcher |
|----------------------------|:--------------:|:------------------:|
| Disable recents live tile  |       ✅        |         ✅          |
| Kill app in recents        |       ✅        |         ✅          |
| Uninstall in recents       |       ✅        |         ✅          |
| Lock apps in recents       |       ✅        |         ✅          |
| Freeform mode gesture      |       ✅        |         ✅          |
| Clear all button           |       ✅        |         ✅          |
| Fixed button width         |       ✅        |         ✅          |
| Remove screenshot button   |       ✅        |         ✅          |
| Disable selection          |       ✅        |         🚫          |
| Memory info in recents     |       ✅        |         ✅          |
| Recents background opacity |       ✅        |         ✅          |

</details>

<details>
<summary>Backup & restore</summary>

| Feature                    | Pixel Launcher | Launcher3 Launcher |
|----------------------------|:--------------:|:------------------:|
| Back up home screen layout |       ✅        |         ✅          |
| Restore home screen layout |       ✅        |         ✅          |
| Back up app drawer layout  |       ✅        |         ✅          |
| Restore app drawer layout  |       ✅        |         ✅          |
| Back up Smart Drawer       |       ✅        |         ✅          |
| Restore Smart Drawer       |       ✅        |         ✅          |
| Back up settings           |       ✅        |         ✅          |
| Restore settings           |       ✅        |         ✅          |

</details>

<details>
<summary>Advanced</summary>

| Feature                                  | Pixel Launcher | Launcher3 Launcher |
|------------------------------------------|:--------------:|:------------------:|
| Prevent wallpaper dimming caused restart |       ✅        |         ✅          |
| Developer options                        |       ✅        |         🚫          |
| Show entry in launcher settings          |       ✅        |         ✅          |
| Show entry in homescreen popup           |       ✅        |         ✅          |

</details>

# 🛠 Requirements

- **Root access:** A few features require root to function properly.

- **Xposed Framework:** Make sure you have the Xposed framework installed.

- **Android version:** Android 12 or newer is required.

# 🔧 Installation

1. Download and install the latest [PLE-Next APK](https://github.com/Hotaro26/PLE-Next/releases).

2. Grant root access for the PLE-Next app.

3. Enable **PLE-Next** in your Xposed manager (LSPosed / Vector) and scope **Pixel Launcher** (or **Launcher3**) and **System UI** (required for XMorphClock, Lockscreen Notifications, and Lockscreen Shortcut blur).

4. Restart System UI / force close your launcher.

5. Enjoy your new launcher &amp; lockscreen features! 🎉

# 📝 Notes

This module is compatible with devices using:

- Pixel Launcher `(com.google.android.apps.nexuslauncher)`

- Launcher3 Launcher `(com.android.launcher3)`

- System UI `(com.android.systemui)` — for XMorphClock, Lockscreen Notifications, and Lockscreen Shortcuts blur/glass

Root access is a requirement for the following features:

- Home screen gesture actions that turn off the screen, open the notifications, quick settings, recent apps or assistant, or take a screenshot

- Kill app

- Home screen layout backup and restore

- Restart launcher

# 🌍 Translations

Want to help translate Pixel Launcher Enhanced into your language? You can contribute translations on
our [Crowdin platform](https://crowdin.com/project/pixellauncher-enhanced).
