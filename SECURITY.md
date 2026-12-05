# Disread security and privacy

Disread handles private message history, so it's built to keep that history on your phone and nowhere else.

## No network, no servers

- The app requests **no internet or network permission**. The manifest actively removes `INTERNET` and
  `ACCESS_NETWORK_STATE`, even if a library tried to add them, and cleartext traffic is disabled.
- There is **no server, account, sync, analytics or crash reporting**. Nothing is uploaded, so nobody else, including
  other Disread users or the developer, can see your imports. Every install is completely separate.
- Links inside messages only open if you tap them, in your browser. Sharing an attachment link only happens when you
  long-press and choose to share it.

## Where your data lives

- Imports are copied into the app's **private storage** (an SQLite database). Other apps can't read it, and Android
  deletes it when the app is uninstalled.
- **Backups are disabled.** That covers `allowBackup`, Google cloud backup and device-to-device transfer (Android 12+), so
  your history isn't copied into backups or onto a new phone.
- **Secure delete** is on: rows removed by "Delete imported data", deleting a chat or deleting a profile are overwritten
  on disk, not just unlinked.
- Profiles each have their own database and settings. Deleting a profile deletes its database, settings and avatar.
- Your original export files are only read, never changed or copied anywhere else.

## App lock

- You can lock the app with a **PIN** or **PIN + fingerprint** (You → Privacy & App Lock).
- The PIN is never stored. Only a **PBKDF2 hash** (120,000 rounds, random salt) is kept, in private storage.
- **Wrong-PIN throttling:** after 5 wrong tries you have to wait 30 seconds. The wait doubles with each further miss, up
  to 15 minutes, and still applies after a restart.
- Fingerprint uses Android's own BiometricPrompt. Disread never sees fingerprint data.
- **Block screenshots** (Privacy & App Lock) is a separate switch. When it's on, screenshots and screen recordings come
  out black and Disread is blanked in the recent-apps screen (`FLAG_SECURE`).
- The lock comes back after you leave the app (immediately, or after 1, 5 or 30 minutes), or, if you prefer, only when
  the app is closed (backed out of or swiped away from recents).
- Taps are ignored while another app draws on top of Disread, which protects against tapjacking.

## Permissions

| Permission | Why |
|---|---|
| All-files access / read storage | Only so the built-in file browser can open the data package you choose. Disread doesn't scan or send anything else. You can revoke it after importing. |

There are no other permissions: no internet, contacts, location, camera or microphone.

## Clipboard

Copied user IDs, message text and attachment links are marked **sensitive**, so Android 13+ hides them in its clipboard
preview.

## Source and builds

- The repository is private. Commits use a GitHub noreply address, and no personal data or secrets are committed.
  Keystores (`*.jks`, `*.keystore`) and `local.properties` are git-ignored.
- Release APKs are built by GitHub Actions and signed with Disread's own key, which is held only in encrypted
  repository secrets. Before publishing, the workflow checks the signing certificate's fingerprint, so a release
  signed with any other key is refused.
- Release builds are minified with R8.

## Your part

- Keep the signing key backup (`reader.jks` and its password) somewhere safe and offline. Anyone holding it could sign
  an update.
- Use the app lock if other people use your phone.
- After importing, you can delete the downloaded package from your Downloads folder and revoke file access in Android
  settings. Disread keeps its own copy.
