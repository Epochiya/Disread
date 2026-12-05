# Disread

Private Android app for reading your Discord data package offline, in a Discord-style dark UI.

- Import the package ZIP, the `Messages` folder, or individual `messages.json` / `messages.csv` files.
- DMs and servers in a Discord-like sidebar; chats open at the newest message.
- Search one chat or everything; jump to a date.
- Attachment chips: tap to copy the link, long-press to share to Discord.
- No internet permission. Data stays in the app's private storage.

Built by GitHub Actions; signed APKs are published as Releases when the
`SIGNING_KEYSTORE_B64` and `SIGNING_PASS` secrets are set.
