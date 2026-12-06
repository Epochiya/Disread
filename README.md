# Disread

**Read your Discord message history offline, in a Discord-style app.**

Disread is a private Android viewer for the data package Discord lets you download. It opens your DMs and server
messages the way Discord shows them: server rail, DM list, swipeable panels, date dividers and formatting.
It's read-only: there's no sending, replying or reacting.

> Disread has **no internet permission**. Your messages are copied into the app's private storage and never leave your phone.

---

## 1. Get your Discord data

1. In Discord, open **User Settings → Data & Privacy → Request all of my data**.
2. Tick **Messages** (and **Account** if you want friends' display names), then submit.
3. Discord emails you a download link, which can take a few days. Download the ZIP to your phone.

## 2. Install Disread

1. Open the latest release in **Releases** and download `Disread.apk`.
2. Open it on your phone. If Android asks, allow installs from your browser or file app.
3. Every new release installs over the old one and keeps your data.

## 3. Import

When you open Disread for the first time, choose one of two ways:

| | What you pick | What happens |
|---|---|---|
| **Drop everything** | The whole package: the ZIP, or the unzipped folder | Names, friends and every chat are imported. "Replace everything" (on by default) rebuilds the profile from the package. |
| **Select & drop** | `index.json` first, then single conversations (`channel.json` + `messages.json`) | Only the chats you choose are added, with their real names. |

There are three ways to choose the files:

- **Browse phone storage (recommended):** Disread's own file browser. Tap a `.zip` to import it, or open a folder and tap
  **Use this folder** (folders of any depth work). Use the search bar to find your export. Android asks for file access once.
- **Open with a file app:** pick with Files, My Files or any file manager you have.
- **Android picker:** the standard system picker, for a ZIP or a folder.

A progress bar shows how far an import has got. If nothing could be read, an import report says what was found.

**Names:** `index.json` gives each chat its name. Add `Account/user.json` too, for friends' display names and @usernames.
You can load several indexes (for example from older exports) and update any of them later in
**You → Data**.

## 4. Using it

- **Home:** the server rail is on the left, with DMs at the top. Each DM shows the last message and how long ago it was.
- **Chats:** they open at your newest message. Swipe right for the sidebar and swipe left for the profile panel (user ID, message count,
  first and last message, attachment counts). Long-press a DM to copy that person's Discord user ID.
- **Search:** works like Discord's, with chat suggestions as you type and filters such as
  `has:image`, `has:link`, `has:spoiler`, `in:name`, `before:2024-05-01`, `after:2023`, `during:2024-06`.
  Search inside one chat with 🔍. Its ↑/↓ arrows step through matches and wrap around.
- **Tabs in a chat:** Messages, Attachments and Spoilers. Each attachment has a "Jump to message" button.
- **Media tab:** every attachment and spoiler across all chats.
- **Attachments:** tap to copy the link, long-press to share it to Discord. Choose a photo folder in **You → Data**
  and photos with matching filenames show inline. Tap one to view it full screen.
- **Jump to date** is in the ⋮ menu of a chat. Disread reopens the chat and the spot you were last reading.

## 5. Profiles

Long-press the **You** tab, or use **You → Switch Profiles**, to keep separate archives, for example for two accounts. Each
profile has its own chats, indexes, name and avatar. You can add, switch and delete profiles.

## 6. Settings (You tab)

- **Appearance:** Same as Device Theme; themes (Dark, Ash, Onyx, Sunset, Midnight Blue, Forest, Light); zoom level;
  classic chat text size; 24-hour time; compact layout; DM list previews.
- **Accessibility:** contrast and saturation (Android 12+), always underline links, on/off indicators on switches,
  reduced motion (or follow your device).
- **Privacy & App Lock:** lock Disread with a **PIN** or **PIN + fingerprint**. Choose how long you can be away before it
  locks again. A separate **Block screenshots** switch also hides the app in the recent-apps screen.
- **Data:** imports, name indexes, photo folder and "Delete imported data".

## Privacy

- No internet permission, no accounts, no analytics.
- Data is stored in the app's private storage and removed when you delete it or uninstall the app.
- File access is only used to read the export you choose.

## Disclaimer

Disread is an independent, unofficial project. It is not affiliated with, endorsed by, sponsored by or approved by
Discord Inc. "Discord" and all related names, logos and trademarks belong to Discord Inc. Disread uses none of Discord's
code, logos or fonts. It only reads the data package that Discord lets you download for yourself.

If you represent Discord Inc. and have a concern about this project, please open an issue and it will be addressed.
