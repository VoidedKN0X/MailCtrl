# MailCtrl

**Your email, private and Google-free.**

[![Latest release](https://img.shields.io/github/v/release/VoidedKN0X/MailCtrl?label=download)](https://github.com/VoidedKN0X/MailCtrl/releases/latest) ![Android 15+](https://img.shields.io/badge/Android-15%2B-3DDC84?logo=android&logoColor=white) [![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue)](LICENSE) ![Telemetry-free](https://img.shields.io/badge/telemetry-none-brightgreen) [![Sponsor](https://img.shields.io/badge/sponsor-GitHub-ea4aaa?logo=githubsponsors&logoColor=white)](https://github.com/sponsors/VoidedKN0X)

MailCtrl is an email app for Android, in the spirit of Thunderbird: several accounts, folders, search and attachments, talking straight to your own mail servers over IMAP and SMTP. No MailCtrl server sits in between, nothing is tracked, and nothing comes from Google.

Part of the [Ctrl series](#the-ctrl-series) by VKNXWorks.

<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/VoidedKN0X/MailCtrl"><img src=".github/assets/badge_obtainium.png" alt="Get it on Obtainium" height="80"></a> <a href="https://voidedkn0x.github.io/CtrlF-Droid/"><img src=".github/assets/badge_ctrlf-droid.png" alt="Get it from our F-Droid repo" height="80"></a>

## Screenshots

<p>
<img src=".github/assets/screenshots/1-inbox.png" width="200" alt="Inbox">
<img src=".github/assets/screenshots/2-message.png" width="200" alt="Message">
<img src=".github/assets/screenshots/3-conversation.png" width="200" alt="Conversation">
<img src=".github/assets/screenshots/4-folders.png" width="200" alt="Folders">
</p>

## Features

- **Several accounts**, each with its own name, colour, signature and notifications
- **Identities and aliases**: other addresses to send from with the same account, each with its own name and signature
- **All inboxes**: every account's inbox together, newest first, each message tagged with its account's name and colour; or one account at a time. Each account chooses whether it's in it
- **OpenPGP encryption built in**: read and send encrypted and signed mail (PGP/MIME), make or import your own keys, import your contacts' keys from files, attachments or Autocrypt, no other app needed (see [Encrypted mail (OpenPGP)](#encrypted-mail-openpgp))
- **S/MIME too**: read, check and send S/MIME signed and encrypted mail with your certificate from a .p12/.pfx file, as Outlook, Apple Mail and Thunderbird send it (see [Encrypted mail (S/MIME)](#encrypted-mail-smime))
- **All your folders**, with unread counts; Sent, Drafts, Archive, Junk and Trash are found by themselves
- **Conversations**: a message and its answers show as one row; tap it to see them all
- **Read mail safely**: HTML messages are shown without scripts, and pictures from the internet stay blocked until you tap **Load**, or **Always from this sender** for senders you pick (see [Reading mail](#reading-mail))
- **Dark messages**: HTML mail is shown dark while the app is dark
- **Write, reply, reply all and forward**, with Cc and Bcc, attachments from any app, and the original attachments when forwarding
- **Recipient suggestions** from the addresses you've mailed before, with no contacts permission
- **Drafts** kept on the phone, encrypted, with copies of their attachments, so a message you started is never lost
- **Send later** at a time you pick, and **Undo send** for a few seconds after you tap Send (see [Send later, Undo send and Snooze](#send-later-undo-send-and-snooze))
- **Snooze** a message until later
- **Attachments**: open them in another app, share them or save them wherever you like
- **Archive, delete, flag, mark read or unread and move** messages; select several at once with a long press
- **Swipe actions** you choose for left and right, with **Undo** for archive and delete
- **Search on the server**: in the inbox, Sent, Archive or every folder, so it finds all your mail, not just what's on the phone
- **New-mail notifications** with **Mark as read** and **Delete**, checked in the background, **instantly with ntfy**, or instantly over an **open connection (IMAP IDLE)** without ntfy (see [Notifications](#notifications))
- **Any IMAP provider**: known addresses only need a password; anything else takes a server address
- **Proton Mail** through hydroxide or Proton Mail Bridge on your own server (see [Proton Mail](#proton-mail))
- **Self-signed certificates** you choose to trust, matched by their exact fingerprint
- **mailto: links** and **Share to MailCtrl** from any app
- **Back up and restore** your settings and account details (never passwords) to a file
- **App lock** with its own PIN and optional fingerprint unlock (see [App lock](#app-lock))
- **Hide in screenshots** and **Hide in recent apps**, two separate switches, on their own or with the app lock
- The **Ctrl Tonal** look shared by every Ctrl app: **dark and light** modes that follow your phone's setting, one accent colour per app (or your wallpaper's)
- **Short vibrations** when you switch tabs, flip a switch or type your PIN; a firmer one when a swipe on a message does its action and after a wrong PIN. They are Android's own touch feedback, which has its setting in Android
- **English, Dutch, French and German**, following your phone's language

## Requirements

- Android 15 or newer, on a 64-bit ARM phone (nearly every phone from the last several years)
- A mail account with IMAP and SMTP access
- **Google-free and de-Googled:** no Google Play services, Firebase or other Google services, and the app never contacts Google. It works the same on de-Googled phones (GrapheneOS, CalyxOS, /e/OS, LineageOS without Google apps).

## Install

1. Download the latest `.apk` file from the [Releases page](https://github.com/VoidedKN0X/MailCtrl/releases/latest).
2. Open it on your phone. Android may ask you to allow installing apps from your browser or file manager.
3. Updates install over the old version. Your settings are kept.

**Automatic updates:** on your phone, tap one of the buttons below.

- **Obtainium:** install [Obtainium](https://github.com/ImranR98/Obtainium) first. The button adds MailCtrl and installs every new release for you.
- **F-Droid:** adds the [CtrlF-Droid repo](https://voidedkn0x.github.io/CtrlF-Droid/) to F-Droid, Droid-ify or Neo Store, with every Ctrl app and automatic updates.

<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/VoidedKN0X/MailCtrl"><img src=".github/assets/badge_obtainium.png" alt="Get it on Obtainium" height="80"></a> <a href="https://voidedkn0x.github.io/CtrlF-Droid/"><img src=".github/assets/badge_ctrlf-droid.png" alt="Get it from our F-Droid repo" height="80"></a>

If the Obtainium button doesn't open the app, add `https://github.com/VoidedKN0X/MailCtrl` in Obtainium by hand.

## Check a download

Every release is built from this repo by [the build workflow](.github/workflows/build.yml) on GitHub Actions and signed with the same release key. Android refuses an update signed with a different key, and the CtrlF-Droid repo only accepts APKs signed with this one. The signing key is kept away from the build: one job builds the APK without any secrets, and a separate job that runs no code from this repo signs it and checks the signature against the fingerprint below. Its SHA-256 certificate fingerprint is:

```
E8:0F:B6:89:51:93:44:E1:DB:C9:67:55:55:E4:92:6D:8F:78:1A:D9:CC:48:0C:B9:25:83:5B:4D:F4:9F:50:65
```

Advanced users can compare it with [AppVerifier](https://github.com/soupslurpr/AppVerifier).

- The APK's SHA-256 checksum is at the bottom of each release's notes. Compare it with `sha256sum MailCtrl-vX.Y.Z.apk` (or `Get-FileHash` on Windows).
- Each release also has a signed build provenance attestation. With the [GitHub CLI](https://cli.github.com/), `gh attestation verify MailCtrl-vX.Y.Z.apk -R VoidedKN0X/MailCtrl` proves the APK was built by this repo's build workflow from the tagged commit, not uploaded by hand.

## Getting started

1. Open MailCtrl, type your address and password, and tap **Sign in**. MailCtrl checks both servers before saving anything.
2. For addresses it knows, that's all. For others it guesses the servers (`imap.` and `smtp.` plus your domain); if that doesn't work, it shows the server settings to check or fill in.
3. Add more accounts under your profile picture › **Add account**, or at the bottom of the Folders tab.

Settings, notifications and your accounts are behind the profile picture at the top right.

### App passwords

Most big providers don't let mail apps in with your normal password once two-step sign-in is on. Make an **app password** in your account's security settings and use that in MailCtrl instead. MailCtrl only signs in with a password over IMAP and SMTP; there's no sign-in through a web page, so nothing from the provider's own sign-in system ends up in the app.

- **Gmail:** turn on 2-Step Verification, then create an app password at myaccount.google.com › Security › App passwords (the **Make an app password** button under the password field opens that page). MailCtrl fills in the servers by itself.
- **Yahoo, iCloud, Fastmail, GMX and others:** the same idea, under their own security settings. For Yahoo and iCloud the button opens their page too.

### Proton Mail

Proton Mail has no public way for mail apps to read your mailbox, so MailCtrl reads it through a small server that translates Proton into normal IMAP and SMTP, running on your own machine:

- **[hydroxide](https://github.com/emersion/hydroxide)** (open source, works with free Proton accounts), or
- **Proton Mail Bridge** (Proton's own, needs a paid plan; it runs headless in Docker, for example `shenxn/protonmail-bridge`).

Then:

1. Run hydroxide or Bridge on your server and sign it in to Proton. It gives you a **bridge password**.
2. Make that server reachable from your phone over a **VPN** (Tailscale or WireGuard), not by opening ports to the internet.
3. In MailCtrl, type your Proton address. MailCtrl asks for the server's address (its LAN or VPN address) and fills in ports **1143** (IMAP) and **1025** (SMTP).
4. Use the **bridge password**, not your Proton password.
5. hydroxide has no encryption of its own: leave security on **None** (your VPN encrypts the connection). Bridge uses STARTTLS with its own certificate: choose **STARTTLS**, and MailCtrl asks whether to trust Bridge's certificate.

**Put sent mail in Sent** is off for Proton, because Proton files sent mail itself.

## Reading mail

- **HTML messages** are shown in a locked-down viewer: no JavaScript, no frames, no forms, no access to files on the phone, and a strict content policy on top. Links never open by themselves: tapping one shows where it really goes and asks before opening it in your browser.
- **Pictures from the internet** are blocked, because loading them tells the sender when and where you opened the message (that's how tracking pixels work). Tap **Load** to show them for that message, **Always from this sender** to load that sender's pictures by themselves from then on (nobody is on that list until you add them; Settings › Reading › **Senders whose pictures always load** shows and edits it), or choose **Always load** in Settings for all mail. Pictures sent inside the message always show.
- **Dark messages:** while MailCtrl is dark, HTML messages are shown with their colours turned around (light text on a dark page) and their pictures left as they are. A message that looks wrong that way can be switched back from its menu (**Show original colours**); Settings › Reading › **Dark messages** turns it off.
- **Plain-text messages** show as text, with links and addresses you can tap (they ask first too).
- **Unsubscribe**: when a newsletter offers it, it's in the message's menu.
- MailCtrl keeps a **list of your messages** on the phone (sender, subject, date, flags) so it opens instantly, and refreshes it by downloading only what changed, in as few requests as possible. Sender, recipients and subject are encrypted in that list (AES-256-GCM, with a key protected by the phone's secure hardware); folder names, dates and flags are not, because the list is sorted and filtered by them.
- Like Thunderbird, it **downloads messages ahead**: after each refresh, the newest 50 messages of the folder (up to 256 KB each, so attachments mostly stay on the server) come down in a few batched requests and are **kept on the phone, encrypted** (AES-256-GCM, with a key protected by the phone's secure hardware). They open instantly, even without a connection. Up to 300 MB in all; the ones you haven't opened in the longest time go first. Turn off Settings › Reading › **Keep messages on this phone** to keep messages in memory only (the saved copies are removed at once).

## Send later, Undo send and Snooze

Mail servers have no standard way to send a message later or to snooze one, so MailCtrl does all three on the phone.

- **Send later:** under the text of a message, **Send later** picks a time. The message is put together at once (signed or encrypted then, with its attachments) and waits on the phone until Android's WorkManager sends it. The phone has to be on and online at that time, and Android may run it a few minutes late while the phone sleeps.
- **Undo send:** Settings › Writing › **Undo send** (off by default) holds every message for 5 to 30 seconds. A bar at the bottom offers **Undo** until then; after that the message is sent in the background, also when MailCtrl was closed meanwhile.
- **Waiting messages** are encrypted on the phone (AES-256-GCM, with a key protected by the phone's secure hardware). They aren't sealed with the app PIN, so they can go out while MailCtrl is locked. Only when your account passwords are sealed with the PIN (app lock on and notifications off) does a message wait until you unlock.
- **Send goes the same way:** every message is kept encrypted on the phone until the server has taken it. Without a connection it waits under profile picture › **Scheduled and snoozed** and goes out by itself; you can cancel it there.
- **When the connection breaks at the very end,** nobody can know whether the message arrived. MailCtrl then says so, keeps it in that list, and never sends it again by itself. It only does that when the server certainly didn't have all of it.
- **When the server refuses a message,** it's a draft again (or stays in that list, when it was sent later) with the reason.
- **Snooze:** a message's menu (and the menu of selected messages) has **Snooze**. The message is hidden from the lists on this phone until the time you pick, then shows again with a notification. Nothing changes on the server: other mail apps and webmail keep showing it.
- **Scheduled and snoozed** lists both: send a waiting message now or cancel it (it becomes a draft again, with its attachments), and show a snoozed message again now.

## Encrypted mail (OpenPGP)

MailCtrl encrypts, decrypts, signs and checks signatures itself (with [Bouncy Castle](https://www.bouncycastle.org/)), so you don't need OpenKeychain or any other app. It works with GnuPG, Thunderbird, Proton and other OpenPGP programs.

- **Your key:** under your profile picture › **OpenPGP keys**, make one (Curve25519, or RSA 4096 for very old software) or import the one you already use. Pick it for an account in the account's settings. Secret keys never leave the phone: they're encrypted with its secure hardware and still protected by their own passphrase inside that. Only public keys can be shared or saved.
- **Passphrase:** remembered in memory only, for 5 minutes by default (Settings › OpenPGP › **Remember passphrase**, from "Don't remember" to "Until MailCtrl locks or closes"), and always forgotten when the app lock locks.
- **Reading:** encrypted messages (PGP/MIME, or an inline `-----BEGIN PGP MESSAGE-----` block) are decrypted on the phone, attachments included. Messages encrypted without an integrity check are refused, because they can be tampered with. Signatures show as **Signed by …** (valid), **Signed with an unknown key** (you don't have the signer's key), or **Bad signature** (changed after signing, or forged), with a warning when the key is for another address or has expired.
- **Writing:** the **Encrypt** and **Sign** switches under the subject work per message, and send PGP/MIME. Encrypting needs a key for every recipient; MailCtrl says which are missing and never falls back to sending unencrypted. Everything is encrypted to your own key too, so you can read it in Sent. The subject is encrypted too (Settings › OpenPGP › **Encrypt the subject too**, on by default): the real subject travels inside the encrypted part, in the "protected headers" format Thunderbird and K-9 Mail also use, and the outside of the message only says "...". Lists show "..." for such a message until you open it.
- **Contacts' keys:** import them from a file, from a key attached to a message, or from the sender's Autocrypt header (MailCtrl offers it; you tap **Import**). Compare the fingerprint with the person before relying on a key.
- **Look up a key:** when a key is missing, **Look up** asks the person's own mail domain for it ([Web Key Directory](https://wiki.gnupg.org/WKD)). Only when you tap it, after MailCtrl tells you which domain it will contact. Turn the button off in Settings › OpenPGP.
- **Autocrypt:** turn on **Send my key** in an account's settings to put your public key in every message you send, so people can write back encrypted. Off until you turn it on.

## Encrypted mail (S/MIME)

S/MIME is the other standard for signed and encrypted mail, common at work and with certificate authorities. MailCtrl does it itself too, with the Bouncy Castle it already has for OpenPGP: no other app, no extra library.

- **Your certificate:** Settings › **S/MIME certificates** › **Import your certificate** takes the .p12 or .pfx file you got from your certificate provider (or exported from Windows, macOS, Firefox or Thunderbird), with its password. It becomes the S/MIME certificate of every account whose address it's for; the certificate's page has switches per account. The private key is kept on the phone encrypted with its secure hardware, like your OpenPGP keys, but **without the file's password**: signing and decrypting don't ask for it. Delete the certificate on its page to remove the key.
- **Reading:** S/MIME signed messages (`smime.p7s`, and "opaque" signed `smime.p7m` from some Outlook setups) show **S/MIME signed by …**, with who issued the certificate. It's a warning instead when your phone doesn't trust who issued it (Android's list of certificate authorities, plus any you installed yourself in Android's settings), when the certificate is for another address than the sender's, or when it has expired; **Bad signature** when the message was changed. Encrypted messages (`smime.p7m`) are decrypted on the phone with your certificate, attachments included, and a signature inside is checked too. Revocation lists (CRL, OCSP) aren't checked: that would contact the certificate authority.
- **Contacts' certificates:** S/MIME has no key servers: someone's certificate comes with a signed message from them. When the signature checks out, your phone trusts who issued it and it's for the sender's address, MailCtrl keeps it by itself; otherwise the signature line has a **Keep** button. You can also import a .cer, .crt or .pem file under Settings › S/MIME certificates.
- **Writing:** an account with an S/MIME certificate uses the same **Encrypt** and **Sign** switches; with both an OpenPGP key and an S/MIME certificate, an **S/MIME** chip next to them picks S/MIME. Messages are signed with SHA-256 and encrypted with AES-256 to every recipient's certificate and to yours (so you can read them in Sent); MailCtrl says whose certificate is missing and never falls back to sending unencrypted. Answering an S/MIME encrypted message uses S/MIME. The subject isn't encrypted with S/MIME.
- **Not supported:** encrypting to elliptic-curve (ECC) certificates and the newer AES-GCM format (such messages say so). Signing with an ECC certificate works. RSA certificates, by far the most common for S/MIME, work for everything.

## Notifications

MailCtrl checks your inboxes itself, by default every 15 minutes, and notifies you about new mail. There's no push service from Google or anyone else.

For **instant notifications**, MailCtrl can be woken through the **[ntfy](https://ntfy.sh) app** (UnifiedPush):

1. Install ntfy on your phone (from F-Droid) and set its Battery to Unrestricted.
2. In MailCtrl, open your profile picture › **Notifications** and turn on **Instant with ntfy**. Copy the **push address** it shows.
3. Have something on your server watch your mailbox and post to that address when mail arrives. For example, **[goimapnotify](https://gitlab.com/shackra/goimapnotify)** next to hydroxide or Bridge:

   ```yaml
   configurations:
     - host: 127.0.0.1
       port: 1143
       tls: false
       username: you@proton.me
       password: your-bridge-password
       boxes:
         - mailbox: INBOX
           onNewMail: 'curl -s -d wake https://ntfy.example.org/upYourTopic'
   ```

   (Check goimapnotify's own documentation for the exact format of your version.)

For **instant notifications without ntfy**, turn on **Instant with an open connection** on the same screen (off until you do). MailCtrl then keeps one connection to each notifying account's inbox open, and the mail server itself says so the moment a message arrives (IMAP IDLE); MailCtrl runs its normal check and notifies you. Things to know:

- Android only lets a connection stay open in the background from a foreground service, so it shows a notification, **Waiting for new mail**, while this is on. You can hide that notification in Android's settings (channel **Open connection**).
- It uses more battery than the scheduled check: the connection is asked for a sign of life every ten minutes, and made again when the network changes.
- Set MailCtrl's Battery to **Unrestricted** (the **Battery** row on that screen), otherwise Android may stop it while the phone sleeps. It starts again after a restart of the phone, and when you open MailCtrl.
- The screen shows per account whether it's connected. A server without IMAP IDLE is only checked on the schedule; whether hydroxide offers it depends on its version.
- While account passwords are sealed with the app PIN (app lock on and notifications off) there are no notifications at all, so this doesn't run either.

A wake-up carries no mail at all: MailCtrl ignores what's in it and checks your servers itself, so the push address can't be used to show you fake mail. Background checks keep running as a fallback.

**Notification content** (under Settings) chooses what notifications show: sender and subject, the sender only, or just "New mail". Until you pick one yourself, notifications show the sender and subject, or just "New mail" while the [app lock](#app-lock) is on, so a locked MailCtrl doesn't show your mail in the notification shade. Once you pick one, your choice is used whether the app lock is on or off. The lock screen only shows "New mail" unless Android is set to show everything there.

Tapping a notification opens that message. Other apps can't use this to open a message: only MailCtrl's own notifications can, and anything else just opens the inbox.

## Back up and restore

Settings › **Back up and restore** writes a small file to a place you pick, and reads one back.

- **In the file:** MailCtrl's settings, and for each account its address, names, signature, identities, colour, switches and server addresses.
- **Never in the file:** passwords, trusted certificates, OpenPGP keys, S/MIME certificates and keys, the app lock and its PIN, the ntfy push address, mail, drafts, or the lists kept encrypted on the phone (addresses you've mailed, picture senders, snoozed and scheduled messages).
- **Restoring asks first** and shows which accounts are added and which are changed. An added account arrives without a password and without trusted certificates: open it and sign in, and MailCtrl checks the servers as for any new account. An account that's already on the phone keeps its server settings, password and certificates. Accounts with an unencrypted connection need a second yes.
- **Left as they are on the phone:** everything under Privacy and security (app lock, hiding, notification content), how long passphrases are remembered, subject encryption, ntfy and the open connection.
- **Only ever stricter:** a file can block **Pictures from the internet** or turn off **Look up keys (WKD)**, but never set pictures to always load or turn key lookups on. Set those by hand.

## App lock

Turn it on under your profile picture › **Settings > Privacy and security > App lock**. It's off until you turn it on.

- **Its own app PIN** of at least 6 digits, separate from your phone's screen lock. Very obvious PINs such as 111111 or 123456 are refused.
- **Unlock with fingerprint** (optional) only accepts strong biometrics, such as the fingerprint sensor, checked by the phone's secure hardware. Turning it on asks for your app PIN first. The PIN is still needed after the phone restarts and at least every 72 hours, and adding a new fingerprint to the phone turns fingerprint unlock off until you turn it on again.
- **Drafts are encrypted with the PIN while MailCtrl is locked.** The key only exists in memory while the app is unlocked and is wiped the moment it locks. The PIN itself is never stored: it's stretched with 600,000 rounds of PBKDF2 and mixed with a key held in the phone's secure hardware.
- **Passwords:** with notifications **off**, your account passwords are sealed with the PIN too, so nothing can sign in to your mail while MailCtrl is locked. With notifications **on**, background checks need them while the app is locked, so they're encrypted with the phone's secure hardware only (as without the app lock). Settings shows which applies.
- **Wrong PINs:** after 5 tries you wait 30 seconds, doubling up to 15 minutes. Restarting the app or the phone, or changing the clock, doesn't skip the wait.
- **Notifications** just say "New mail" while the app lock is on, unless you chose a **Notification content** yourself (see [Notifications](#notifications)).
- **Lock again:** as soon as you leave the app (the default), after 1, 5 or 15 minutes or 1 hour away, or only when the app restarts. Picking files to attach, sharing and opening an attachment don't count as leaving, unless you stay away for more than 5 minutes.
- **Forgot your PIN?** It can't be recovered. The lock screen lets you reset the app lock after confirming it's you with your phone's own screen lock (its PIN, pattern or password, or a strong fingerprint); drafts encrypted with the old PIN are deleted, and accounts whose password was sealed with it ask for it again. Your mail stays on your servers.
- **With the app lock on**, the recent-apps screen always shows a blank card.

Two more switches in the same section work with or without the app lock, and are both off until you turn them on:

- **Hide in screenshots**: screenshots and screen recordings show a blank screen (and so does the recent-apps view).
- **Hide in recent apps**: the recent-apps view shows a blank card instead of MailCtrl. Screenshots still work.

The lock, PIN and sign-in screens are always kept out of screenshots and recordings, whatever these switches say.

**Nothing can be drawn over the lock screen or PIN pad.** While the lock screen, a PIN screen or a confirmation (delete a message, discard a draft, empty a folder, remove an account, trust a certificate, **Forgot PIN?**) is showing, other apps' floating windows such as chat heads are hidden, so they can't cover a button to trick you into tapping it. Apps that aren't real accessibility tools also can't read the lock and PIN screens; screen readers such as TalkBack still work. Floating windows show again as soon as those screens close.

## Permissions

Every permission MailCtrl has, and what it's for:

| Permission | What MailCtrl uses it for |
| --- | --- |
| Internet (`INTERNET`) | Connecting to your own mail servers (IMAP and SMTP), to your own ntfy address when you tap **Send a test wake-up**, and to a recipient's mail domain when you tap **Look up** for their OpenPGP key |
| Network state (`ACCESS_NETWORK_STATE`) | Only running background mail checks when the phone is online |
| Notifications (`POST_NOTIFICATIONS`) | New-mail notifications; asked for when you turn notifications on |
| Run at startup (`RECEIVE_BOOT_COMPLETED`) | Setting the background mail checks up again after the phone restarts (through Android's WorkManager), and the open connection when **Instant with an open connection** is on |
| Prevent phone from sleeping (`WAKE_LOCK`) | Keeping the phone awake for the few seconds a mail check, a message sent later or a snooze wake-up takes (added by WorkManager) |
| Ignore battery optimisations (`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`) | The **Battery** row under profile picture › **Notifications**: when you tap it, Android asks whether MailCtrl may run unrestricted, so checks aren't delayed while the phone sleeps. Nothing changes unless you tap it and say yes |
| Foreground service (`FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`) | Only for **Instant with an open connection** (IMAP IDLE), off until you turn it on: the service that keeps a connection to your own mail servers open, with its notification. Mail checks never run as a foreground service |
| Biometrics (`USE_BIOMETRIC`) | Optional fingerprint unlock for the app lock |
| Hide other apps' floating windows (`HIDE_OVERLAY_WINDOWS`) | Hide other apps' floating windows over the PIN screen, the lock screen and confirmations, so nothing can be drawn over them to trick a tap |

Android also lists a "dynamic receiver" permission (`DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`) that AndroidX adds to every app so only MailCtrl itself can send it internal broadcasts; it gives the app no access to anything. MailCtrl has no contacts, location, camera, microphone, storage or phone permissions: attachments come in through Android's file picker or "Share to MailCtrl", and recipient suggestions come only from addresses you've sent mail to from MailCtrl.

## Privacy

**Telemetry-free.** MailCtrl has no analytics, crash reporting, usage stats or tracking of any kind.

- **Only your own servers.** MailCtrl connects to the IMAP and SMTP servers of your accounts and nothing else (and, when you test it, your own ntfy address). There's no MailCtrl server, and no online look-up of server settings: known providers are a list inside the app.
- **OpenPGP key lookup (optional, on tap only).** When you tap **Look up** for a missing key, MailCtrl asks that person's mail domain for it over HTTPS (Web Key Directory: `openpgpkey.<domain>`, then `<domain>`), after telling you which domain. That domain learns that someone looked the address up, from your connection. Nothing is looked up by itself; turn the button off under Settings › OpenPGP › **Look up keys (WKD)**.
- **S/MIME certificates** (yours with its private key, and your contacts') are kept on the phone, encrypted with its secure hardware. Checking a signature uses only what's in the message and your phone's own list of certificate authorities: nothing is looked up online.
- **OpenPGP keys** are kept on the phone, encrypted with its secure hardware; secret keys are also protected by their passphrase, which is only ever kept in memory. Your public key is only sent when you turn on **Send my key (Autocrypt)** for an account, or share it yourself.
- **Passwords** are encrypted with a key in the phone's secure hardware (Android Keystore) and only ever sent to your own mail servers. They're never shown again after you save them. MailCtrl no longer makes keys in the separate security chip that some phones have (StrongBox). A key that an earlier version may have made there is still used to open what it encrypted, until MailCtrl has encrypted that again with a newer key.
- **Gmail** goes through Google's standard mail servers only (imap.gmail.com and smtp.gmail.com) with an app password: no Google app, library or sign-in service is built in.
- **Encrypted connections** (SSL/TLS or STARTTLS) are checked like a browser does. A server whose certificate the phone doesn't trust is refused unless you trust that exact certificate yourself. STARTTLS is required, never optional: a server that suddenly stops offering it is refused rather than used unencrypted. "None" is only for servers on your own network or over a VPN.
- **No tracking pixels:** pictures from the internet stay blocked unless you load them, and the message viewer never looks links up online.
- **The phone's name stays private:** MailCtrl greets mail servers with a neutral address instead of your phone's name, makes Message-IDs without the app's name in them, and adds no "sent with" header.
- **On the phone:** your accounts, settings, drafts (encrypted, their attachments too: copies that go when the message is sent or deleted), the addresses you've mailed (for suggestions) and the senders whose pictures always load (both encrypted), messages waiting to be sent later and the list of snoozed messages (encrypted), the list of your messages (senders, recipients and subjects encrypted; folder names, dates and flags not), and copies of recent messages (encrypted; turn off **Keep messages on this phone** to keep them in memory only). Downloaded attachments (including decrypted ones from OpenPGP and S/MIME messages) are cleared when MailCtrl starts again, and when the app lock locks, apart from the ones opened in the last 5 minutes (so an app you just handed one to can still open it). Decrypted OpenPGP messages are kept in memory only, never written to storage, and forgotten when MailCtrl locks or closes.
- **Links:** the **Make an app password** button opens your provider's own page (myaccount.google.com, login.yahoo.com or account.apple.com) in your browser, the **Install ntfy** button (when ntfy is missing) opens ntfy's page on f-droid.org, and the Support, Report a bug, Source code and Licence rows open GitHub or gnu.org. Only when you tap them; MailCtrl itself never contacts these sites.
- **Message viewer:** HTML mail is shown in a locked-down web view with no scripts, forms or frames and no online link checks or usage reports. Links in a message ask before they open in your browser.
- **No automatic backups:** Android doesn't back up MailCtrl's data or move it to a new phone. Your mail stays on your servers; on a new phone you just sign in again.

## Security

Found a security problem? Please don't open a public issue: [report it privately](https://github.com/VoidedKN0X/MailCtrl/security/advisories/new). [SECURITY.md](SECURITY.md) says what counts, which versions get fixes and how releases are built and protected.

**Certificate authorities:** MailCtrl checks your mail server's certificate with Android's own list and the ones you installed yourself in Android's settings, so a server with its own certificate authority works too. Only install a certificate authority you trust.

## Build from source

You need [Android Studio](https://developer.android.com/studio), or JDK 17 and the Android SDK.

1. Clone the repo:
   ```bash
   git clone https://github.com/VoidedKN0X/MailCtrl.git
   cd MailCtrl
   ```
2. Build the app:
   ```bash
   ./gradlew assembleDebug
   ```
   On Windows, use `gradlew.bat assembleDebug`.
3. The APK is in `app/build/outputs/apk/debug/`. Copy it to your phone and install it.

Or open the folder in Android Studio and press **Run** with your phone connected.

Every library and Gradle plugin download is checked against the SHA-256 checksums in `gradle/verification-metadata.xml`; the build stops if anything doesn't match. When a dependency or plugin changes, run the **Dependency verification metadata** workflow (Actions tab), check the diff of the file it prints, and commit the new file in the same push. On Windows or macOS, Android's `aapt2` tool is a different download that isn't listed, so add `--dependency-verification=lenient` to local builds there.

## Support the project

MailCtrl is free and open source. If it's useful to you, tap **Support MailCtrl** on the You page (tap your profile picture) to sponsor development on [GitHub Sponsors](https://github.com/sponsors/VoidedKN0X). Found a problem or have an idea? Tap **Report a bug** in the same place, or [open an issue](https://github.com/VoidedKN0X/MailCtrl/issues). Starring the repo helps too.

## The Ctrl series

Native apps for self-hosted services and everyday tools, all with the same Material You design. Most of them exist for Android and for Linux phones (postmarketOS / Phosh). The Android apps install from their Releases page or the [CtrlF-Droid](https://github.com/VoidedKN0X/CtrlF-Droid) F-Droid repo, the Linux apps with apk from the [Ctrl apk repository](https://github.com/VoidedKN0X/ctrl-apk).

| App | What it's for | Android | Linux |
| --- | --- | --- | --- |
| AdCtrl | Control your AdGuard Home DNS server | [AdCtrl](https://github.com/VoidedKN0X/AdCtrl) | [AdCtrl-Linux](https://github.com/VoidedKN0X/AdCtrl-Linux) |
| ArrCtrl | Radarr, Sonarr, Prowlarr, Bazarr, qBittorrent, autobrr and Cleanuparr in one app | [ArrCtrl](https://github.com/VoidedKN0X/ArrCtrl) | [ArrCtrl-Linux](https://github.com/VoidedKN0X/ArrCtrl-Linux) |
| AskCtrl | Chat with Claude, OpenAI and your own AI servers, with your own keys | [AskCtrl](https://github.com/VoidedKN0X/AskCtrl) | [AskCtrl-Linux](https://github.com/VoidedKN0X/AskCtrl-Linux) |
| AuthCtrl | Offline two-factor authenticator with an encrypted vault | [AuthCtrl](https://github.com/VoidedKN0X/AuthCtrl) | [AuthCtrl-Linux](https://github.com/VoidedKN0X/AuthCtrl-Linux) |
| BeamCtrl | TV remote for phones with an IR blaster | [BeamCtrl](https://github.com/VoidedKN0X/BeamCtrl) | – |
| BinCtrl | Waste collection calendar for Belgium, with reminders | [BinCtrl](https://github.com/VoidedKN0X/BinCtrl) | [BinCtrl-Linux](https://github.com/VoidedKN0X/BinCtrl-Linux) |
| CallCtrl | Phone app: dialer, call history and in-call screen | [CallCtrl](https://github.com/VoidedKN0X/CallCtrl) | – |
| CameraCtrl | Private camera with RAW (DNG) on every lens | [CameraCtrl](https://github.com/VoidedKN0X/CameraCtrl) | [CameraCtrl-Linux](https://github.com/VoidedKN0X/CameraCtrl-Linux) |
| ChatCtrl | Matrix chat client for matrix.org and self-hosted Synapse | [ChatCtrl](https://github.com/VoidedKN0X/ChatCtrl) | [ChatCtrl-Linux](https://github.com/VoidedKN0X/ChatCtrl-Linux) |
| ClockCtrl | Alarms, timers, stopwatch and world clock | [ClockCtrl](https://github.com/VoidedKN0X/ClockCtrl) | [ClockCtrl-Linux](https://github.com/VoidedKN0X/ClockCtrl-Linux) |
| ContactCtrl | Contacts: browse, edit, import and export | [ContactCtrl](https://github.com/VoidedKN0X/ContactCtrl) | – |
| CordCtrl | Unofficial, native Discord client | [CordCtrl](https://github.com/VoidedKN0X/CordCtrl) | [CordCtrl-Linux](https://github.com/VoidedKN0X/CordCtrl-Linux) |
| CraftyCtrl | Manage Minecraft servers on Crafty Controller | [CraftyCtrl](https://github.com/VoidedKN0X/CraftyCtrl) | [CraftyCtrl-Linux](https://github.com/VoidedKN0X/CraftyCtrl-Linux) |
| DateCtrl | Calendar for the calendars on your phone and your accounts | [DateCtrl](https://github.com/VoidedKN0X/DateCtrl) | [DateCtrl-Linux](https://github.com/VoidedKN0X/DateCtrl-Linux) |
| DiagCtrl | Offline phone tests and reports | [DiagCtrl](https://github.com/VoidedKN0X/DiagCtrl) | – |
| DocCtrl | Private, offline viewer for PDFs, e-books and comics | [DocCtrl](https://github.com/VoidedKN0X/DocCtrl) | [DocCtrl-Linux](https://github.com/VoidedKN0X/DocCtrl-Linux) |
| FilesCtrl | File manager with NFS, SMB, SFTP, FTP and WebDAV | [FilesCtrl](https://github.com/VoidedKN0X/FilesCtrl) | [FilesCtrl-Linux](https://github.com/VoidedKN0X/FilesCtrl-Linux) |
| FluxCtrl | Native Fluxer chat client with voice and video calls | [FluxCtrl](https://github.com/VoidedKN0X/FluxCtrl) | [FluxCtrl-Linux](https://github.com/VoidedKN0X/FluxCtrl-Linux) |
| FrigateCtrl | Watch and review your Frigate NVR cameras | [FrigateCtrl](https://github.com/VoidedKN0X/FrigateCtrl) | [FrigateCtrl-Linux](https://github.com/VoidedKN0X/FrigateCtrl-Linux) |
| GalleryCtrl | Private, offline gallery with an encrypted vault | [GalleryCtrl](https://github.com/VoidedKN0X/GalleryCtrl) | [GalleryCtrl-Linux](https://github.com/VoidedKN0X/GalleryCtrl-Linux) |
| HomeCtrl | Native app for your Home Assistant | [HomeCtrl](https://github.com/VoidedKN0X/HomeCtrl) | [HomeCtrl-Linux](https://github.com/VoidedKN0X/HomeCtrl-Linux) |
| ImmichCtrl | Photos and backup for your Immich server | [ImmichCtrl](https://github.com/VoidedKN0X/ImmichCtrl) | [ImmichCtrl-Linux](https://github.com/VoidedKN0X/ImmichCtrl-Linux) |
| JellyCtrl | Movies, shows, music and Live TV from Jellyfin | [JellyCtrl](https://github.com/VoidedKN0X/JellyCtrl) | [JellyCtrl-Linux](https://github.com/VoidedKN0X/JellyCtrl-Linux) |
| LijnCtrl | Live De Lijn bus and tram departures | [LijnCtrl](https://github.com/VoidedKN0X/LijnCtrl) | [LijnCtrl-Linux](https://github.com/VoidedKN0X/LijnCtrl-Linux) |
| LinkCtrl | Connect your phone and computer (KDE Connect) | [LinkCtrl](https://github.com/VoidedKN0X/LinkCtrl) | [LinkCtrl-Linux](https://github.com/VoidedKN0X/LinkCtrl-Linux) |
| LumenCtrl | Private, offline photo and video editor | [LumenCtrl](https://github.com/VoidedKN0X/LumenCtrl) | [LumenCtrl-Linux](https://github.com/VoidedKN0X/LumenCtrl-Linux) |
| **MailCtrl** (this app) | Email for Gmail and Proton Mail | [MailCtrl](https://github.com/VoidedKN0X/MailCtrl) | [MailCtrl-Linux](https://github.com/VoidedKN0X/MailCtrl-Linux) |
| MapsCtrl | Private, offline maps and navigation | [MapsCtrl](https://github.com/VoidedKN0X/MapsCtrl) | [MapsCtrl-Linux](https://github.com/VoidedKN0X/MapsCtrl-Linux) |
| MemoCtrl | Notes on your Memos server | [MemoCtrl](https://github.com/VoidedKN0X/MemoCtrl) | [MemoCtrl-Linux](https://github.com/VoidedKN0X/MemoCtrl-Linux) |
| NaviCtrl | Music player for Navidrome servers | [NaviCtrl](https://github.com/VoidedKN0X/NaviCtrl) | [NaviCtrl-Linux](https://github.com/VoidedKN0X/NaviCtrl-Linux) |
| NtfyCtrl | Shared ntfy push service for the Ctrl apps, with topics and history | – | [NtfyCtrl-Linux](https://github.com/VoidedKN0X/NtfyCtrl-Linux) |
| PaperCtrl | Scan and browse documents on Paperless-ngx | [PaperCtrl](https://github.com/VoidedKN0X/PaperCtrl) | [PaperCtrl-Linux](https://github.com/VoidedKN0X/PaperCtrl-Linux) |
| PrintCtrl | Bambu Lab printers through Bambuddy, and Spoolman spools | [PrintCtrl](https://github.com/VoidedKN0X/PrintCtrl) | [PrintCtrl-Linux](https://github.com/VoidedKN0X/PrintCtrl-Linux) |
| ProxCtrl | Manage your Proxmox VE server | [ProxCtrl](https://github.com/VoidedKN0X/ProxCtrl) | [ProxCtrl-Linux](https://github.com/VoidedKN0X/ProxCtrl-Linux) |
| RecorderCtrl | Private, offline voice recorder | [RecorderCtrl](https://github.com/VoidedKN0X/RecorderCtrl) | [RecorderCtrl-Linux](https://github.com/VoidedKN0X/RecorderCtrl-Linux) |
| ReelCtrl | Video and music player for the files on your phone and network streams | [ReelCtrl](https://github.com/VoidedKN0X/ReelCtrl) | [ReelCtrl-Linux](https://github.com/VoidedKN0X/ReelCtrl-Linux) |
| RideCtrl | Offline maintenance, fuel and mod log for your vehicles | [RideCtrl](https://github.com/VoidedKN0X/RideCtrl) | [RideCtrl-Linux](https://github.com/VoidedKN0X/RideCtrl-Linux) |
| SeerrCtrl | Request movies and shows on Seerr / Jellyseerr | [SeerrCtrl](https://github.com/VoidedKN0X/SeerrCtrl) | [SeerrCtrl-Linux](https://github.com/VoidedKN0X/SeerrCtrl-Linux) |
| SendCtrl | Send files and text to nearby devices with LocalSend | [SendCtrl](https://github.com/VoidedKN0X/SendCtrl) | [SendCtrl-Linux](https://github.com/VoidedKN0X/SendCtrl-Linux) |
| ShutterCtrl | Remote control and photo transfer for Canon cameras | [ShutterCtrl](https://github.com/VoidedKN0X/ShutterCtrl) | – |
| SkyCtrl | Weather, air quality, pollen and warnings for your places | [SkyCtrl](https://github.com/VoidedKN0X/SkyCtrl) | [SkyCtrl-Linux](https://github.com/VoidedKN0X/SkyCtrl-Linux) |
| SoundCtrl | JBL headphones and speakers, without the account | [SoundCtrl](https://github.com/VoidedKN0X/SoundCtrl) | – |
| SumCtrl | Offline calculator, unit converter and work tools | [SumCtrl](https://github.com/VoidedKN0X/SumCtrl) | [SumCtrl-Linux](https://github.com/VoidedKN0X/SumCtrl-Linux) |
| SynapseCtrl | Administer your Matrix Synapse server | [SynapseCtrl](https://github.com/VoidedKN0X/SynapseCtrl) | [SynapseCtrl-Linux](https://github.com/VoidedKN0X/SynapseCtrl-Linux) |
| TalkCtrl | Cardo intercom settings, radio and updates | [TalkCtrl](https://github.com/VoidedKN0X/TalkCtrl) | – |
| TapoCtrl | Tapo plugs, bulbs and cameras on your home network | [TapoCtrl](https://github.com/VoidedKN0X/TapoCtrl) | [TapoCtrl-Linux](https://github.com/VoidedKN0X/TapoCtrl-Linux) |
| TextCtrl | Private SMS and MMS messaging | [TextCtrl](https://github.com/VoidedKN0X/TextCtrl) | – |
| TrueCtrl | Monitor and manage your TrueNAS server | [TrueCtrl](https://github.com/VoidedKN0X/TrueCtrl) | [TrueCtrl-Linux](https://github.com/VoidedKN0X/TrueCtrl-Linux) |
| TubeCtrl | YouTube without ads, with SponsorBlock, Return YouTube Dislike and DeArrow | [TubeCtrl](https://github.com/VoidedKN0X/TubeCtrl) | [TubeCtrl-Linux](https://github.com/VoidedKN0X/TubeCtrl-Linux) |
| VaultCtrl | Bitwarden and Vaultwarden password manager | [VaultCtrl](https://github.com/VoidedKN0X/VaultCtrl) | [VaultCtrl-Linux](https://github.com/VoidedKN0X/VaultCtrl-Linux) |
| WakeCtrl | Keep the screen awake, per app or while charging | [WakeCtrl](https://github.com/VoidedKN0X/WakeCtrl) | – |
| WrtCtrl | Manage your OpenWrt router | [WrtCtrl](https://github.com/VoidedKN0X/WrtCtrl) | [WrtCtrl-Linux](https://github.com/VoidedKN0X/WrtCtrl-Linux) |

## License

MailCtrl is licensed under the [GNU General Public License v3.0](LICENSE). © VKNXWorks

MailCtrl uses JavaMail for Android (Eclipse Distribution License 1.0 / GPLv2 with Classpath Exception) and Bouncy Castle for OpenPGP and S/MIME (Bouncy Castle Licence, an MIT-style licence). MailCtrl bundles no fonts: it uses your phone's own fonts.
