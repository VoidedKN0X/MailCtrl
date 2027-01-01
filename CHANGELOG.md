# Changelog

What changed in each MailCtrl release. Every release on the [Releases page](https://github.com/VoidedKN0X/MailCtrl/releases) also lists the exact changes in that build.

To publish a new version: bump `versionCode` and `versionName` in `app/build.gradle.kts`, add a section here, and push to `main`. Pushes without a version bump only build; they don't make a release.

## v0.15.9 (2027-01-01)

Checked before this release was published, with a made-up mail server, with builds shrunk like the released one, and without a crash. **On a Samsung Galaxy S9:** updated from 0.15.8 with the app lock on, where a wrong PIN was refused and the right one opened the app. **On an Android emulator:** the actions of an open message, in six text sizes on its side and in three upright: opened, an entry tapped, scrolled to its last line and closed with Back. Not tried: a real mail server and a real fingerprint.

### Fixed
- In the light theme, a switch that is on is easier to see: it has a darker colour.
- **A panel that fills almost the whole screen reacts to taps.** In two of the Ctrl apps, such a panel took no tap and didn't close with Back, with the phone on its side or with large text. MailCtrl has the same kind of panel; a narrow strip above it stays free now.

## v0.15.8 (2026-12-31)

Checked before this release was published, with a made-up mail server on a computer, with builds shrunk like the released one that could reach nothing else, and without a crash. **On a Samsung Galaxy S9:** updated from 0.15.7 with the app lock on, where a wrong PIN was refused, the right one opened the app, and the account and its messages were still there; a message opened; "Forgot PIN?" read to its end in German with the largest text, upright and on its side, and left with "Cancel"; and the app lock turned off and on again, with a restart after each. **On an Android emulator:** a word typed in the search on its side with the keyboard open, in English and in German and French with the largest text, where it could be read; in 0.15.7 the keyboard covered it. A name typed for a new folder, in English and in German with the largest text, upright and on its side; "Create" was reached and the folder was made. "Forgot PIN?" in German, English, Dutch and French with the largest text, upright and on its side, to its last word, in a copy that allows pictures of that page. Every switch and choice of the settings page changed (18), and all still so after a restart; the settings saved to a file and restored from it in a new installation, where what stays as it is on the phone stayed so. Also there: an account's names, signature, "Put sent mail in Sent" and its notifications changed, saved and still so after a restart; how often new mail is looked for; and a message written and sent, which arrived at the made-up server. An account's server, port, security, user name and password changed for reading and for sending: a wrong password was refused with the server's reason and the old values stayed; with the right one MailCtrl signed in to the other made-up server, also after a restart, and a message went out through it. OpenPGP: a key made, a public key saved and imported, a secret key imported; a signed and encrypted message sent, which another program could open and check, and one read; a wrong passphrase was refused. S/MIME: a certificate opened with its password, a wrong one refused, a signed and encrypted message sent, which another program could open and check, and one read. A certificate, a public key and an attachment shared from MailCtrl to MailCtrl, and a file from Android's files: all four arrived at the made-up server with the same bytes. Links to files of MailCtrl that it hadn't shared itself, made up with a test command, were refused and named, in a copy without Android's own check; so was an old link after a restart. **Not tried:** a real mail provider, and the fingerprint.

### Fixed
- **With the phone on its side, what you type in the search field stays in sight.** It stood behind the keyboard. The title makes room for it while the keyboard is open.
- **While you type in a question, the buttons come right after the field.** Before, they were behind the keyboard, with large text and with the phone on its side.
- **Your certificate, your public key or an attachment that you share from MailCtrl to MailCtrl itself is attached to the new message.** The message opened without it, and said nothing. When a shared file can't be attached, MailCtrl says so.
- **A text file that you attach arrives exactly as it is.** The ends of its lines were changed on the way, so a key, a script or a table wasn't the same file any more.
- While a list is open at the bottom of the screen, the letters of the status bar follow a change between light and dark.

## v0.15.7 (2026-12-30)

Checked before this release was published, with test builds shrunk like the released ones, made-up mail on a stand-in mail server on a computer, and without a crash. **On a Samsung Galaxy S9:** updating from 0.15.6 with a PIN, a wrong PIN refused and the right one accepted, a message read and answered, and the PIN again after a restart. A made-up message that never ends: after about 20 seconds its text and "Retry" stood there, with the list and the next message working. In conversations of five parts with one or two such parts, the good parts showed, and the page stayed where it was being read. The same with a drawing loaded from the internet. "Load" for one message and "Always from this sender", switched on and off again; nothing was asked for before the tap, and a picture that took 15 seconds still came. A large newsletter, four photos, and the list, a message, Notifications and Settings in German with the largest text. **On an Android emulator:** the same kinds of messages again, with the bad part first, in the middle and last; "Always load" in Settings switched on and off; dark and light messages, without a white flash before they appeared; selecting text, a reply with its quote; drawings and styles that are left out. And with a test build and the largest text, the pages, lists and questions in German and French, upright and on their side, and in English on its side. **Not tried again,** because nothing in them changed: encryption, the fingerprint, and turning the lock off and on. **Not tried:** real mail servers and real newsletters. Seen but not changed: in dark mode the words in place of a missing picture are dark on black, as in 0.15.6.

### Changed
- **Drawings (SVG) in a message are left out**, and so are a few styles that can keep a phone busy for minutes. Ordinary pictures, colours and layout stay.
- A message that takes far too long to lay out, or is far too large for it, is shown as text, with a line that says so.

### Fixed
- **A message made to keep the phone busy no longer blocks MailCtrl.** One message could keep the page, and every other message, from showing. MailCtrl now stops it after about 20 seconds, shows its text and offers "Retry"; the other parts of the same message stay, and so does the place you were reading.
- On a phone on its side, or with large text, the accounts and notices above the inbox, and what you choose above the search results, scroll along with the messages. They could take the room of the list.
- With large text, more of the names and explanations in the settings is shown, and page titles and buttons take a second line instead of being cut off.

## v0.15.6 (2026-12-29)

Checked before this release was published, on a Samsung Galaxy S9 with test builds shrunk like the released ones, made-up mail on a stand-in mail server on a computer, and without a crash. **Update:** from 0.15.5 with the app lock on; the PIN and the mail stayed, and a wrong PIN was refused. **The password:** an address and a password were typed for a new account and Android closed MailCtrl in the background. 0.15.5 opened again with the password in its field; 0.15.6 kept the address and asks for the password again. **Notices:** a German one with the largest text ended in dots in 0.15.5 and stands whole in a window in 0.15.6; with ordinary text it looks as before, and "Sent" stays a short notice. **Questions:** "Forgot PIN?" with the largest text in German and English could be read to its last letter, upright and on its side. **Mail:** signing in, a message opened, and one sent. **The privacy text** was seen to its last word in English, Dutch, French and German with the largest text. **Not tried again,** because nothing in them changed: turning the lock off and on, the fingerprint, encryption and the light theme. **Not tried:** real mail servers, and the password while changing an account that is already there, which uses the same page.

### Changed
- The privacy text in Settings names everything MailCtrl connects to: your own mail servers, other websites when a message's pictures are loaded, a contact's mail domain when you look up their key, and your ntfy address when you test it.

### Fixed
- **The password you type while adding or changing an account** is no longer part of what Android keeps to reopen MailCtrl where you left it. If Android closes MailCtrl in the meantime, you type it again.
- With large text, a question's title and words scroll together, so the end can be reached.
- With large text, longer short notices are shown in a window, where they aren't cut off.

## v0.15.5 (2026-12-29)

Checked before this release was published, with a made-up mail server and test builds shrunk like the released one, without a crash of MailCtrl.

On a Samsung Galaxy S9: the update from 0.15.4 with the app lock on, where the PIN and the account were kept, also after a restart; a wrong PIN, the PIN page on its side, Cancel and Back while the lock is saved, and the lock off and on again. A password that the server refused: asked once, then not again by itself. Attachments and the settings file: saved, refused by a made-up storage app, written over an older and a longer file, and saved after Android ended MailCtrl behind its file page. When the message couldn't be loaded any more after that, because there was no connection, it was deleted on the server meanwhile, or an encrypted one was locked again, no empty file stayed.

Messages with a file, plain and then encrypted and signed: GnuPG on a computer opened them, with the file unchanged, and a message made with GnuPG opened in MailCtrl. With German, the largest text and the phone on its side: the calendar for hiding a message up to its last week, and a time typed in the two fields. The keyboard covers "OK" there until you close it.

On an Android emulator: fingerprint unlock with Android's own prompt and the emulator's made-up finger: on after the PIN, a finger that isn't saved refused, and the PIN asked again after a finger was added; "Forgot PIN?" in German and French with the largest text and the phone on its side, with a screen lock on the phone; saving an attachment with the app lock on, written only after the PIN; and partly with a test build that isn't shrunk: the lock and a setting that couldn't be saved, long questions and one with a typed name over a turn, settings that can't be read, with "Try again" and "Start over", and the pages in English, German, French and Dutch, light and dark, also with the largest text.

**Not tried:** a real mail provider, a real fingerprint reader, and a phone that is really full.

### Fixed
- **Saving an attachment or a key over an older, longer file** no longer leaves the end of the old file in it.
- An attachment, a key or a settings backup that can't be written no longer leaves an empty or half file behind.
- **A password that a mail server refused isn't sent again by itself.** The inbox, the background check and waiting messages kept signing in with it, and many servers block you after a few tries. Now MailCtrl stops and says what the server answered; a tap opens the page to sign in again. Pulling a list down, "Retry" and opening the app each ask once more. When it happens while MailCtrl is closed, one notification says so. An answer that is only about now (a busy server, an SMTP answer that starts with 4) doesn't count as a refused password.
- **Turning on fingerprint unlock asks for your app PIN first.** Before, somebody who got hold of the unlocked phone and could add a fingerprint to it could keep a way into MailCtrl.
- **The PIN page fits a phone on its side**, with the digits next to the dots. The keys no longer lose their background after a wrong PIN, and a long message that goes away doesn't move them. While a PIN is being saved the page says so, and Cancel and Back wait for it.
- A long name of a setting isn't cut off after two lines any more with large text.
- An attachment or a public key is saved also when Android ends MailCtrl behind its file page, which it does when memory is short. That left an empty file. When the message can't be loaded again then, for example without a connection, MailCtrl says why and the empty file goes. An attachment of an encrypted message has to be saved again then, after unlocking the message.
- A setting that can't be saved, for example on a full phone, says so in your language. It showed Android's own technical words.
- A question whose words don't fit on the screen, with large text or the phone on its side, scrolls. The end of it was cut off. With the phone on its side its title scrolls along with the words, and the question is wider. Long buttons stand under each other.
- With the phone on its side, the calendar for sending later and for hiding a message scrolls. Its last weeks were behind the buttons.

## v0.15.4 (2026-12-26)

Checked before this release was published, on a Galaxy S9 with made-up mail and a stand-in mail server whose folder list had no Trash. In 0.15.3 an ordinary Delete removed the message on the server for good. In 0.15.4, after updating from 0.15.3 with the app lock on, the question "Delete for good?" came and nothing had been deleted; Cancel left the message; with the app lock coming on, the question was gone behind the PIN page and back after it; "Delete for good" removed only that message. "Delete" on a notification and a message deleted without a connection came back in the list, with the reason, and stayed on the server. With a Trash folder the message went there. The update, the question with Cancel and with "Delete for good", the message deleted without a connection and the one that went to Trash were seen in a test copy built like the release (minified), which also saved the settings to a file and read that file back; the rest, and 0.15.3's fault, in debug builds. Only with automatic tests on a PC: moving on a server that can only copy and delete, answers with something missing, and the line about accounts from before "Start over". Not tried: a restore of the settings to its end, real mail providers.

### Fixed
- **Deleting a message never deletes it for good by itself any more.** When the server's list of folders came back empty or without Trash, MailCtrl took the account for one that has no Trash and deleted the message on the server for good. The same could happen with "Delete" on a notification, and with a message deleted without a connection. Now a message goes to Trash or stays where it is. It's only deleted for good when you do that in Trash, or after the new question "Delete for good?".
- **Messages you deleted without a connection** come back in their list when the account turns out to have no Trash, and MailCtrl says how many.
- **An answer from the server with something missing** no longer empties a list or removes messages on the phone. Moving a message on a server that can only copy and delete removes the original only when the server has confirmed the copy.
- **Settings saved to a file** say so when accounts from before "Start over" aren't in it.

## v0.15.3 (2026-12-25)

Checked before this release was published, on a Galaxy S9 with made-up mail and a stand-in mail server that got its Trash folder only after signing in: the same tap on Delete removed the message for good in 0.15.2 and put it in Trash in 0.15.3; a message deleted without a connection stayed on the server and went to Trash once there was one; the page of OpenPGP keys said that they can't be read, and "Try again" asked again; after removing the only account, its number and folder names were no longer in the database files; and a wrong address was explained in a window. Only with automatic tests on a PC: the test wake-up that is sent on to another address. Not tried: the copy in Sent and deleting a folder with such a server, the page of S/MIME certificates, removing one of several accounts, and an account whose list can't be erased.

### Fixed
- **A deleted message goes to Trash, also when MailCtrl doesn't know that folder yet.** When the server got its Trash folder after you added the account, a message you deleted was gone for good until you had opened Folders. MailCtrl now asks the server first, and deletes for good only when you're in Trash or the server has none. Without a connection the deletion waits. The same goes for the copy in Sent and for deleting a folder with mail in it.
- **OpenPGP keys and S/MIME certificates that can't be read** are said on their own page too, with "Try again". It said "No keys yet" after "Not now".
- **Removing an account** also takes its folder names, dates and numbers out of the free parts of the file they were in.
- **"Send a test wake-up"** goes to your push address only. When that sends it on to another address, MailCtrl says so instead of following it.
- **A long reason why something wasn't done** is shown in a window you close yourself in more places: when a message isn't sent, a draft can't be saved, or a key or certificate is missing. Android cut it off after two lines.

## v0.15.2 (2026-12-25)

Checked before this release was published, with test builds on a Galaxy S9 (Android 16), a made-up account and made-up mail, against a test server on a PC. No crash in MailCtrl:
- Updating from 0.15.1 with the app lock on, in a test build made like the release: the PIN still works, a wrong one doesn't, and a draft is intact. Turning the app lock off and on again and choosing another PIN.
- With damaged files, in a copy of the app that can be debugged: drafts, OpenPGP keys, S/MIME certificates, accounts and settings that can't be read are each said, "Try again" brought drafts and accounts back once they could be read, and "Start over" only happened after asking. The damaged files were kept.
- With unreadable settings an account was changed and its page left at once: the change was saved.
- "Forgot PIN?" on a phone without a screen lock, in the same copy: accounts, mail, drafts and keys were gone from MailCtrl's files, and it started without a PIN at the sign-in page.
- Not tried on a phone: full storage (only in automatic tests), the notice after a restart of the phone, the fingerprint, "Forgot PIN?" with the phone's screen lock, real mail providers.

### Fixed
- **Settings that can't be read no longer turn into the standard ones.** MailCtrl says so and keeps the file; you choose between trying again and starting over. Until then everything that hides or asks first is on: notifications say "New mail" and nothing more, pictures from the internet stay blocked, a swipe does nothing, and nothing is deleted or changed because of it.
- **Accounts, drafts, OpenPGP keys and S/MIME certificates are kept twice.** When one copy is damaged the other is used. When both are, MailCtrl says so instead of showing nothing, and doesn't write over them.
- **The app lock's own file is kept twice as well,** and a damaged one doesn't open the app.
- **What can't be saved, because the phone is full for example, is said,** and isn't shown as if it was saved. An account, a draft or a key you remove only counts as removed once it's gone from the phone's storage.
- **"Instant with an open connection" says it when it can't start** after a restart of the phone because the settings can't be read, and whether MailCtrl still looks for mail on the schedule.
- **Saving an account goes on when you leave its page,** and says so when that didn't work.
- **Turning the app lock off** only happens when every draft and password could be opened first. Otherwise the lock stays on, and MailCtrl says so.
- **"Forgot PIN?" without the phone's screen lock** erases everything first (accounts, mail, drafts, waiting messages) and takes the lock off last, also when it's interrupted.

### Changed
- **The notification that a message couldn't be sent** follows "Notification content" too: with "Just New mail" it names no subject, account or reason.

## v0.15.1 (2026-12-25)

Checked before this release was published, with test builds on a Galaxy S9 (Android 16), a made-up account and made-up mail, against a test server on a PC. No crash in MailCtrl:
- Updating from 0.15.0 with the app lock on: the PIN still works, a draft is intact, and something deleted without a connection in 0.15.0 is still carried out.
- Emptying Trash while the connection breaks halfway and a message arrives, and emptying Junk right after moving a message out of it without a connection. 0.15.0 lost a message for good in both; now both messages are kept.
- A server that refuses a deletion or a move made without a connection, also for a message more than 350 places down, and a server where another app had marked mail as deleted.
- Sending a 20 MB attachment: it arrives whole.
- Not tried on a phone: the changes for secure storage that doesn't answer or loses its key (only in automatic tests), real mail providers.

### Fixed
- **Emptying Trash or Junk only deletes what was in it when you asked.** When the connection broke halfway, mail that arrived in between was deleted for good as well. So was mail you had just moved out of the folder without a connection.
- **What another app marked as deleted is left alone.** On a server that can only delete everything that is marked at once, MailCtrl now changes nothing and says why.
- **When your mail server refuses something you did without a connection, the message comes back in the list, however far down, and MailCtrl says so.** Far down a long list it stayed away, though it was still on the server.
- **A long reason why something wasn't done** is shown in a window you close yourself. Android cut it off after two lines.
- **What you snooze while the phone's secure storage doesn't answer** is kept with what you had snoozed before.
- **A list you cleared** (senders whose pictures load, addresses you mailed) can't come back from a copy an earlier version left behind.
- **Sending a big attachment** no longer copies the message in memory more often than needed.

## v0.15.0 (2026-12-25)

Checked before this release was published, with test builds on a Galaxy S9 (Android 16), a made-up account and made-up mail, against test servers on a PC. No crash in MailCtrl:
- Updating from 0.14.6 with the app lock on: a waiting message with an attachment goes out once, and a draft keeps its text (0.14.6 never kept attachments with a draft).
- Sending with the connection cut before the text, right after it and after the server's answer, with MailCtrl ended while sending, without a connection, with battery saver on, and locked right after Send. Each time, what arrived on the server was counted. Attachments of 20 and 24 MB arrive whole.
- Drafts, waiting mail and message lists while the phone's secure storage doesn't answer, and after its key is lost (both made to fail on purpose in a test build).
- Changes made without a connection, also when another device changed the same message.
- OpenPGP keys with a passphrase, forwarding with an attachment, turning the phone, the light theme.
- Not tried on a phone: a connection that breaks in the middle of the text (only in automatic tests), S/MIME (also only in automatic tests), a fingerprint, real mail providers.

### Security
- **What was encrypted can't get out through what stands around it.** Pictures and links around an encrypted part could give away the decrypted text. Now nothing from the internet loads next to decrypted text, and in a decrypted mail only when you tap for it. If you use OpenPGP or S/MIME, update.
- **Only what was signed stands under "Signed by", and only what was encrypted is called encrypted.** Text, files or pictures that somebody put around it are left out with a line that says so; "Show everything" shows them.
- **Copies of messages, waiting mail and drafts are never written to the phone unencrypted,** also when the phone's secure storage doesn't work.

### Added
- **Send waits for a connection.** Without one, a message stays under your profile picture › Scheduled and snoozed and goes out by itself. You can cancel it there.
- **Reading, flagging, archiving, moving and deleting without a connection.** It shows at once and is done on the server later. What another device did meanwhile is respected.
- **Drafts keep their attachments,** as encrypted copies that go when the message is sent or thrown away.
- **Make, rename and delete your own folders.** What is in a deleted folder goes to Trash.

### Fixed
- **A message isn't sent twice, and doesn't get lost,** when the connection breaks or MailCtrl is ended while sending. When it breaks at the very end, nobody can know whether it arrived: MailCtrl then says so and doesn't send it again by itself. The copy in Sent is saved later when that fails, without sending again.
- **A phone update that breaks the secure key no longer locks you out.** With a fingerprint you can choose a PIN again. Nothing that can't be opened is thrown away; MailCtrl says how much there is and tries again at every start.
- **Turning the phone keeps the message you're writing, its attachments, and your place in a mail.** In 0.14.6 the page looked empty after turning: the text was in your drafts, but the attachments were lost.
- **All text of a message is shown,** also with several text parts, unusual character sets or damaged mail. Very long mail opens without MailCtrl closing.
- **A folder that can't be reached is no longer shown as empty,** and neither is a list the phone can't open for the moment. A list whose key is lost is read from the server again.
- **What you write is saved while you type,** and a draft that can't be written to the phone stays in the list and is tried again.

Waiting messages from 0.14.6 still go out. Cancel one and it becomes a draft without its attachments; new ones keep them.

## v0.14.6 (2026-12-23)

Checked before this release was published, with test builds on a Samsung Galaxy S9, a made-up account and a stand-in mail server: updating from 0.14.5 with the app lock on keeps the account and the messages, and tapping Inbox after scrolling down goes back to the top (Folders and Search had too little on them to scroll; the side rail was not tried).

### Fixed
- **Tap the tab you're on to go back to the top** of its page, in the bar at the bottom and in the side rail in landscape. Until now that did nothing.

## v0.14.5 (2026-12-23)

Checked before this release was published, on a Galaxy S9 (Android 16) with made-up accounts and mail, against a test server (Dovecot) and a stand-in:
- "Forgot PIN?" without a linked screen lock: both questions, everything erased, also when MailCtrl was ended right after confirming, and a reset that was cut off being finished at the next start.
- The four mail fixes below. No crash.
- Not tried on a phone: resetting with the phone's own PIN, because the test phone has no screen lock. Only automatic tests cover that part.

### Fixed
- **"Forgot PIN?" can no longer be passed with a screen lock somebody else just set.** Whoever held a phone without a screen lock could set one and then use it to turn the app lock off. The app lock is now linked to the screen lock the phone has while you enter the app PIN. Removing that screen lock breaks the link; changing it doesn't.
- **Without such a link, the app lock can only go together with everything MailCtrl keeps on the phone:** accounts, mail, drafts, messages waiting to be sent, and your OpenPGP keys and S/MIME certificates. MailCtrl first says exactly what is erased and what stays, asks twice, and then lets Android clear its storage. Mail on your servers stays. Nothing is ever erased by itself.
- **A reset that is cut off is finished at the next start**, before anything is shown.
- **Messages that arrived in the last minute can be opened, deleted and flagged.** MailCtrl could list a new message and then say it wasn't on the server any more, or skip a delete without telling you.
- **Messages deleted on another device also disappear further down a long folder.** Only the newest 300 were compared.
- **"Too many connections" is no longer taken for a wrong password.** MailCtrl now says that the server doesn't let it in for the moment. "Instant with an open connection" tries again by itself; before, it stopped until you turned it off and on.
- **"Instant with an open connection" also notices new mail when another message was removed at the same moment.**

Already using the app lock? The link is made the next time you unlock with your PIN. Resetting asks for the phone's PIN, pattern or password; a fingerprint isn't enough. Keep a copy of your OpenPGP private key somewhere safe: erasing MailCtrl deletes it here for good.

## v0.14.4 (2026-12-21)

No change to the app itself.

### Security
- **Releases are now really signed with APK Signature Scheme v3 as well as v2**, with the same key: updates install as before. The notes of 0.14.3 said so already, but that build was still signed with v2 only.
- Every release build is now checked for new permissions, for libraries with known vulnerabilities, and for leftover logging.

## v0.14.3 (2026-12-18)

Checked on a test phone (Galaxy S9, Android 16) against a local test mail server, updating from 0.14.2 with an account signed in.

### Security
- **Security "None" is only accepted for a mail server on your own network or VPN** (such as a local bridge). A new account, or a changed server, on the internet needs SSL/TLS or STARTTLS, and MailCtrl says which server it means. An account that already uses "None" for its server keeps working.
- The copied push address is marked sensitive and leaves the clipboard after a minute.
- The keyboard is asked not to learn from what you type in MailCtrl, messages included. Words it already knows are still suggested.
- Releases are signed with APK Signature Scheme v3 as well as v2, with the same key: updates install as before.

### Fixed
- **Undo was hidden behind the Write button** after archiving or deleting from the list: the bar now sits above it.
- **An open message shows its date and time whole**: the date and under it the time, and with large text both go under the sender's name instead of squeezing it. Before, long weekday and month names pushed the time out of sight.
- **CC/BCC** in a new message is on one line instead of being squeezed into a round button.
- A setting with its own button (like "ntfy isn't installed") shows its whole explanation.
- Screen readers say "Write" for the Write button.
- Single-line texts end in an ellipsis instead of being cut off.

## v0.14.2 (2026-12-16)

Checked on a phone (Android 17): the first-run setup screen at large text and display size and in landscape. Without a test server for it, the rest was checked against the code and with the unit tests, not on the phone.

### Fixed
- **No "save password?" prompts for key passphrases.** Other apps' autofill services are no longer offered an OpenPGP key's or an S/MIME certificate's passphrase to save as if it were a login.
- **A notification, shortcut or link works after Android closed the app in the background.** Opening MailCtrl that way after Android had ended it to free memory could ignore what it was opened for; an intent the app already handled is never taken twice.
- **Large text and display size: every tab fits.** The selected tab's label now gives way (it is left out when it doesn't fit whole) instead of pushing the last tab out of the bar; the bar no longer adds a second side margin. The tab keeps its name for TalkBack.
- **Settings switches show their whole explanation** instead of cutting it after three lines.
- **Empty and error messages stay clear of the tab bar** and scroll when they don't fit (large text, landscape).
- **Landscape: nothing sits under the navigation buttons or the camera cutout.** The background still runs edge to edge.

### Documentation
- README: MailCtrl bundles no fonts (it uses your phone's), so the font licence note and the unused licence files are gone.

## v0.14.1 (2026-12-15)

Built and checked by CI only: nothing in this release had been run on a phone when it was published.

### Changed
- **The floating tab bar sits lower.** It is now 12 dp above the navigation bar instead of 28 dp, so it sits closer to the bottom edge and covers less of the screen. Everything that floats above it (buttons and pop-up messages) and the room left at the end of lists move down with it, so the gaps stay the same.

### Documentation
- README: the Ctrl series table now lists DiagCtrl, the new offline phone test and report app. Docs only; the app itself is unchanged.
- README: the Ctrl series table now lists AuthCtrl, the new offline two-factor authenticator (TOTP, HOTP, Steam, Yandex and mOTP codes in an encrypted vault, with Aegis-compatible backups). Docs only; the app itself is unchanged.

## v0.14.0 (2026-12-04)

Built and checked by CI only: nothing in this release had been run on a phone when it was published.

### New
- **A hidden easter egg.** An empty inbox is now "Inbox zero" with a small bobbing island instead of a plain icon.

### Changed
- **System fonts only.** The app no longer bundles its own fonts: numbers, IDs and other fixed-width text now use your phone's built-in monospace font, and everything else uses the system font as before. The app is a little smaller too.

## v0.13.0 (2026-12-04)

Built and checked by CI only: nothing in this release had been run on a phone when it was published.

### Changed
- **New look: Ctrl Tonal.** The background glows are gone. Every screen is built from deep, dark tones in one colour family (soft light ones in light mode), with cards as solid rounded blocks one tone above the background instead of glass.
- **Colours follow your wallpaper.** With "Colour from wallpaper" on (the default), the background, cards, text tones and accent all come from your wallpaper. Turn it off in Settings and the same tones are worked out from the app's own colour instead.
- **Buttons and the selected tab** use the accent: main buttons are filled with it, and the selected tab sits on a soft pill of a deeper accent tone instead of a white (or black) pill.
- **Stronger blur** on the floating tab bar: what scrolls under it is blurred more, and the bar is more see-through. "Reduce transparency" in Settings still makes it solid.
- **Switches** are one solid accent colour when on (no more two-colour gradient).

## v0.12.0 (2026-12-03)

Built and checked by CI only: nothing in this release had been run on a phone when it was published.

### New
- **New look: Ctrl Island.** Cards and settings lists now sit in frosted-glass islands with rounded corners and a thin edge, over a true-black (or light) background with soft glows in two colours. Text inside cards keeps clear of the edges.
- **New app icon.** A drawn envelope on blue on a tile that follows your phone's theme: light in light mode, dark graphite in dark mode. With themed icons turned on, it takes your system colours like the other icons.
- **Reduce transparency** (Settings): turns the glass into solid panels and switches off the blur, if you find it easier to read or want to save a little battery.

### Changed
- **Colours from your wallpaper are now on by default.** The accent and the second glow colour come from your wallpaper (Material You). To keep the app's own indigo, turn off "Colour from wallpaper" in Settings; if you had turned it off before, it stays off.
- **Switches** run from the accent into the second colour when on, the knob is white and springs across, and the phone gives a light tick when you flip one.
- **Tab bar**: the floating tab bar is frosted glass that blurs whatever scrolls under it, and the selected tab is a soft tint of the accent instead of a solid white (or black) pill.

## v0.11.2 (2026-12-03)

Built and checked by CI only: nothing in this release had been run on a phone when it was published.

### Fixed

- **Text and icons are readable again.** The previous version made screen backgrounds see-through to show the glow, and on those screens text and icons without their own colour, such as screen titles, list names and top-bar icons, fell back to black on the dark background. They use the theme's text colour again.
- **No more bright blocks in lists.** Every row drew its glow past its own edges, so the rows stacked their glow on top of each other and the top of a list showed a bright, hard-edged block of colour. Each row now draws only its own part of the glow, so the glow looks the same as on the rest of the screen.

## v0.11.1 (2026-12-02)

Built and checked by CI only: nothing in this release had been run on a phone when it was published.

### Fixed

- **The glow on every screen.** Screens, top bars, tab rows and the lock screen used to paint a plain background over the accent glow, so it only showed on some screens, or only behind the status bar. They now draw the same glow, lined up with the rest of the app, so it looks the same everywhere and nothing shows through when a list scrolls under a top bar.
- **A softer status bar over pictures.** The layer behind the clock is now slightly see-through (92%), so over a backdrop or artwork it reads as a soft shade rather than a solid band, while text that scrolls under it stays hidden.

## v0.11.0 (2026-12-02)

Built and checked by CI only: nothing in this release had been run on a phone when it was published.

### Changed

- **The Pulse ring on the main screen.** The inbox opens with your unread mail inside a glowing ring, lit for its share of the messages shown, with the inbox's name under it. It scrolls away with the list.
- **The status bar follows the theme.** The strip behind the clock and icons now shows the app's soft accent glow over its background instead of plain black (or white), and lists scroll softly under it instead of stopping at a hard edge.

## v0.10.0 (2026-12-02)

Built and checked by CI only: nothing in this release had been run on a phone when it was published.

### Changed

- **Your phone's own font.** All text now uses your phone's system font (Roboto, or the font your phone maker uses) instead of the bundled Instrument Sans, so the app matches the rest of your phone. Numbers and code keep JetBrains Mono. The app is a little smaller because it no longer carries its own font.
- **A floating tab bar.** The tab bar at the bottom is now a rounded pill only as wide as its tabs, centred, slightly see-through with a soft shadow and no outline. The selected tab is a round white pill (black in light mode) with its name; the others show just their icon.
- **A smaller tab title.** Each tab's title is now 24-point semibold instead of the big bold heading, and sits right under "MailCtrl", so lists start higher on the screen.
- **Icons in small tiles.** Icons in lists and settings sit in small rounded grey tiles, and grey icons are drawn in the text colour so they're easier to see.

## v0.9.1 (2026-12-02)

Built and checked by CI only: not yet run on a phone when it was published.

### Fixed

- **"Colour from wallpaper" now reaches every control.** With the switch on, standard controls such as loading spinners, text cursors and selections, sliders and date or time pickers also take your wallpaper's colour instead of staying in MailCtrl's own colour.

## v0.9.0 (2026-12-02)

Built and checked by CI only: nothing in this release had been run on a phone when it was published.

### New

- **Colour from wallpaper.** A new switch in Settings, "Colour from wallpaper", lets MailCtrl use your wallpaper's colour (Material You) as its accent instead of its own, for the glow, switches, highlights and anything else in the accent colour. It's off by default; black, white and the rest of the look stay the same.

### Changed

- **No more boxes.** Lists, settings groups, cards and stat tiles no longer sit in grey boxes: everything is straight on the background, separated by spacing and thin lines, like AdCtrl.
- **The big card at the top is no longer a coloured box.** Its big number and text now sit straight on the background in white (black in light mode), with the accent kept for highlights.
- **A simpler header.** The top of each tab shows "MailCtrl" small and grey instead of the capitalised wordmark.
- **Main buttons are white pills** (black in light mode), like in the other Ctrl apps.

## v0.8.0 (2026-12-02)

Built and checked by CI only: nothing in this release had been run on a phone when it was published.

### Changed

- **A new look: Pulse.** MailCtrl gets the calmer, more modern design that AdCtrl got first, replacing the violet "Signal" look. Dark mode is now pure black with deeper, borderless cards; light mode is a soft cool white. Dark or light still follows your phone.
- **A colour of its own.** MailCtrl's accent is now indigo instead of violet, so each Ctrl app is easy to tell apart while they all share the same look.
- **A soft glow.** A faint indigo glow sits behind the top of the screen.
- **The selected tab is a white pill** (black in light mode) in the tab bar, instead of a violet one.
- **Selected chips are white pills** (black in light mode) instead of violet.
- **Rounder controls.** Switches, chips, small buttons and the profile picture are now fully round.
- **A new font.** Text uses Instrument Sans instead of Space Grotesk, and small labels use it too instead of a monospaced font, so the app reads more calmly.
- **Cards no longer have outlines**; they stand out from the background by their colour alone.

## v0.7.1 (2026-11-22)

Built and checked by CI only: nothing in this release had been run on a phone when it was published.

### Changed

- **Restoring a settings file can no longer make privacy looser.** **Pictures from the internet** and **Look up keys (WKD)** were taken from the file whichever way they went, so restoring an old file could set pictures to always load (senders then see when and where you open their mail) or turn key lookups back on. Now a file can only make them stricter: it can block pictures or turn lookups off, but never the other way round. If you want them on, set them by hand after restoring. The warning "The file sets pictures from the internet to always load" is gone, because that can't happen any more.

### Security

- **Opened attachments are cleaned up when the app locks.** To open, share or save an attachment, MailCtrl writes it to a file in its own cache, and for an OpenPGP or S/MIME encrypted message that file is the decrypted attachment. Those files were only removed the next time MailCtrl started, and with "Instant with an open connection" on MailCtrl can keep running for days, so a decrypted attachment could stay on the phone unencrypted that long. Now every attachment file older than 5 minutes is deleted as soon as the app lock locks (and all of them at start, as before). The 5 minutes give the app you just opened it in time to read it; an attachment opened in another app earlier than that can't be read again by that app after the lock: open it again from MailCtrl.
- **"Forgot PIN?" only accepts a strong fingerprint or your screen lock.** The confirmation before resetting the app lock already asked for your phone's own screen lock; it no longer accepts weak face unlock (which a photo can fool), only your phone's PIN, pattern, password or a strong fingerprint. Cancelling the prompt now just takes you back to the lock screen without an error message.

## v0.7.0 (2026-11-21)

Built and checked by CI only: nothing in this release had been run on a phone when it was published.

### New

- **MailCtrl in French and German, following the phone's language.** Next to English and Dutch, every screen, message and notification of MailCtrl now also exists in French and German, so all three Belgian languages are covered. Android picks the language from the phone's settings, and the app's own language setting in Android (Settings > Apps > MailCtrl > Language) now offers English, Dutch, French and German. Translated by Claude and checked by script (every string present, placeholders identical); not yet reviewed by a native speaker or run on a phone.

## v0.6.0 (2026-11-21)

Built and checked by CI only: nothing in this release had been run on a phone when it was published.

### New

- **S/MIME: signed and encrypted mail with a certificate.** Next to OpenPGP, MailCtrl now reads and sends S/MIME, the standard Outlook, Apple Mail and Thunderbird use with certificates from a certificate authority. It's done with the Bouncy Castle MailCtrl already had for OpenPGP; no library was added (its CMS part, which came with it, is now named in the build file). Nothing in it was run on a phone yet: it was checked on a computer against files made by OpenSSL (signatures, encryption and .p12 files both ways), and built by CI.
  - **Your certificate:** Settings › **S/MIME certificates** › **Import your certificate** reads a .p12 or .pfx file with its password (current and older formats from OpenSSL, Windows, macOS and Firefox). After you confirm what's in it (name, address, issuer, fingerprint), it's kept on the phone encrypted with the phone's secure hardware, and becomes the S/MIME certificate of the accounts whose address it's for; its page has a switch per account, **Share certificate** and **Delete certificate**. The private key is kept **without the file's password**, so signing and decrypting never ask for it. The password itself isn't kept.
  - **Reading:** messages signed with S/MIME show **S/MIME signed by …** with the address and who issued the certificate. It's shown as a warning when your phone doesn't trust that issuer (Android's own list of certificate authorities and any you installed in Android's settings count), when the certificate is for another address than the sender's, or when it has expired; a changed message shows **Bad signature**. "Opaque" signed messages (the message inside the signature, from some Outlook setups) are shown too. Encrypted messages (`smime.p7m`) are decrypted with your certificate, attachments included, and a signature inside them is checked. Revocation isn't checked (that would contact the certificate authority).
  - **Contacts' certificates:** when someone's signature checks out, your phone trusts who issued their certificate and it's for their own address, MailCtrl keeps it to encrypt to them later; otherwise the signature line has a **Keep** button. You can also import .cer, .crt or .pem files. They're kept encrypted on the phone.
  - **Writing:** an account with an S/MIME certificate uses the **Encrypt** and **Sign** switches for S/MIME. When an account has both an OpenPGP key and an S/MIME certificate, an **S/MIME** chip next to the switches picks S/MIME (OpenPGP otherwise). Messages are signed with SHA-256 and encrypted with AES-256 to each recipient's certificate and to yours, so you can read them in Sent; MailCtrl names the recipients whose certificate is missing and never sends unencrypted instead. An S/MIME encrypted message is answered with S/MIME. The subject isn't encrypted with S/MIME (unlike OpenPGP's "Encrypt the subject too"). Send later and Undo send work the same way: the message is signed and encrypted when you tap Send.
  - **Not supported:** encrypting to elliptic-curve certificates and the newer AES-GCM format; such messages say so. Signing with an elliptic-curve certificate works.
  - S/MIME certificates are never part of a settings backup.

## v0.5.0 (2026-11-21)

Built and checked by CI only: nothing in this release had been run on a phone when it was published.

### New

- **Always load pictures, per sender.** The bar that says pictures from the internet are blocked has a second button, **Always from this sender**. Tap it and that sender's pictures load by themselves from then on; everyone else's stay blocked as before. Nobody is on the list until you add them. Settings › Reading › **Senders whose pictures always load** shows the list and removes senders, and a message's menu has **Stop always loading this sender's pictures**. The list is kept encrypted on the phone and isn't part of any backup.
- **Dark messages.** While MailCtrl is dark, HTML messages are shown dark too (light text on a dark page) instead of a white page in a dark app. Pictures keep their own colours. It's done with a style inside the locked-down viewer, so there are still no scripts. A message that looks wrong that way can be switched back from its menu (**Show original colours**), and Settings › Reading › **Dark messages** turns it off for all mail.
- **Recipient suggestions from addresses you've mailed.** While you type in To, Cc or Bcc, up to four addresses you have sent mail to before are offered under the field; tap one to fill it in, or its cross to forget it. The list only ever grows from messages you send from MailCtrl: there is still no contacts permission and the phone's contacts are never read. It's kept encrypted on the phone. Settings › Writing has **Suggest recipients** (on) and **Forget remembered addresses**.
- **Identities and aliases.** An account can have other addresses to send from (account settings › **Identities**), each with its own name and signature if you like. When writing, **From** lists every account's own address and its identities, and the signature follows the one you pick. A message that was sent to one of your identities is answered from that address by itself. Mail still goes out through the account's own server, which has to allow the address (Gmail: add it under "Send mail as" first; Proton through hydroxide: an address of your Proton account). The Autocrypt key is only attached when you send from the account's own address.
- **Encrypted subjects.** When you send an OpenPGP-encrypted message, the subject is now encrypted with it: the real subject travels inside the encrypted part (the "protected headers" format that Thunderbird and K-9 Mail use), and mail servers, and the copy in your Sent folder until it's opened, only show "..." as the subject. MailCtrl already showed the real subject of such messages once decrypted. It's on by default; Settings › OpenPGP › **Encrypt the subject too** turns it off, and the note under the Encrypt switch says which applies. Signed-only messages are unchanged. Recipients with a mail program that doesn't know this format see "..." as the subject.
- **Conversations.** In the inbox and in folders, a message and its answers now show as one row: the newest message, with the number of messages in the conversation next to the sender. It's unread while any message in it is. Tap it to see every message of the conversation (your own answers from the Sent folder are added when the phone has them) and tap one to open it; swiping the row or selecting it archives, deletes, flags or marks the whole conversation. Messages are put together by the Message-IDs they name (References and In-Reply-To), and by subject for an answer ("Re:", "Fwd:") when the server doesn't hand those out; two messages that merely share a subject are not joined, and accounts are never mixed. Lists already on the phone learn the Message-IDs only for mail that arrives from now on, so older messages are joined by subject. Settings › Message lists › **Conversations** turns it off. Search results stay one row per message.
- **Send later.** Under the text of a message you're writing, **Send later** picks a time: later today, this evening, tomorrow morning, next week, or a date and time of your own. The message is put together straight away (signed or encrypted then, attachments included) and waits on the phone, encrypted with the phone's secure hardware, until Android's WorkManager sends it at that time. The phone has to be on and online then; Android may run it a few minutes late while the phone sleeps. It isn't sealed with the app PIN, so it can go out while MailCtrl is locked; only when account passwords are sealed with the PIN (app lock on, notifications off) does it wait until you unlock. If sending fails, the message stays in the list with the reason and you get a notification; it's only tried again by itself when the server was never reached, so nothing is sent twice.
- **Undo send.** Settings › Writing › **Undo send** makes every message wait 5, 10, 20 or 30 seconds before it goes out (off by default). A bar at the bottom of the screen counts down and offers **Undo**, which takes the message back and opens it again with its text and attachments. When the time is up it's sent in the background, also if you've closed MailCtrl meanwhile.
- **Snooze.** A message's menu, and the menu of selected messages in a list, have **Snooze**: pick a time and the message disappears from the lists on this phone until then, when it shows again with a notification (as much as your Notification content setting shows). Nothing changes on the mail server, so other mail apps keep showing it. The list of snoozed messages is kept encrypted on the phone.
- **Scheduled and snoozed** (profile picture). Lists the messages waiting to be sent, each with **Send now** and **Cancel sending** (it becomes a draft again, without its attachments), and the snoozed messages, each with **Show again now**.
- **Instant mail without ntfy (IMAP IDLE), optional and off by default.** Profile picture › Notifications › **Instant with an open connection** keeps one connection to each notifying account's inbox open, and the mail server says so the moment a message arrives; MailCtrl then runs its normal check and shows the notification. No ntfy and no other server is involved. Android only allows this from a foreground service, so it shows a **Waiting for new mail** notification while it's on (its own channel, **Open connection**, which you can hide), and it uses more battery than the scheduled check. The screen shows per account whether it is connected, signing in, retrying, refused, or on a server without IMAP IDLE. The connection is asked for a sign of life every ten minutes, made again with growing pauses when it drops and at once when the network changes, and set up again after the phone restarts. The scheduled check and ntfy keep working next to it.
- **Two new permissions, for that setting only:** `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_SPECIAL_USE`. They're install-time permissions (no prompt) and nothing uses them until you turn **Instant with an open connection** on. `RECEIVE_BOOT_COMPLETED`, which MailCtrl already had, is now also used to set the open connection up again after a restart.
- **Back up and restore settings.** Settings › **Back up and restore** saves MailCtrl's settings and your accounts' addresses, names, signatures, identities and server addresses to a file you choose, and restores such a file. The file never holds passwords, trusted certificates, OpenPGP keys, the app lock or its PIN, the ntfy push address, mail or drafts. Restoring first shows which accounts will be added and which will have their names and signature replaced, and asks. An added account has no password and trusts no certificate, so it asks for both when you first open it; an account that is already on the phone keeps its server, password and certificates whatever the file says; accounts with an unencrypted connection need a second yes; and everything under Privacy and security (app lock, hiding, notification content), subject encryption and the open connection stay as they are on the phone.
- **MailCtrl in Dutch.** The whole app is translated into Dutch (Belgian Dutch, informal) and follows the phone's language: with the phone set to Nederlands, MailCtrl is in Dutch; in any other language it stays English. There's no language picker in the app. Names of things (MailCtrl, OpenPGP, IMAP, STARTTLS, ntfy and so on) and units aren't translated. Folder names that come from your mail server show as the server names them.


### Project

- **Checksum list regenerated without the old entries.** `gradle/verification-metadata.xml` was regenerated on CI with the fixed workflow and committed exactly as printed (its SHA-256 matches the log). It now lists only the 444 components the build downloads today; the leftovers from earlier library and build-tool versions are gone.
- **The checksum list no longer collects old entries.** The hand-started workflow that regenerates `gradle/verification-metadata.xml` used to add the new checksums to the existing file, so entries for library versions that are no longer used stayed in it. It now clears the old entries first and writes only what the build uses, and prints the file's SHA-256 so the copy that gets committed can be checked against the log. Nothing in the app changes.
## v0.4.0 (2026-11-21)

Built and checked by CI only: nothing in this release had been run on a phone when it was published. It is the first release built with the new build tools (Android Gradle Plugin 9, stricter code shrinking), so update over your installed version and check that your data and settings are still there.

### Changed

- **A lighter start.** The list of your accounts (a small file, and decoding it) was read on the main thread before anything else could happen, at every start of MailCtrl, also the background ones for a mail check or a push. It is now read on a separate thread while the rest of the app starts. Everything that uses the list waits until it has been read, so MailCtrl can never mistake "not read yet" for "no accounts" and show the welcome screen.
- **Smoother message lists.** On every redraw of a list MailCtrl made a copy of the swiped-away messages and went through the whole list again to find the selected ones. Both are now only worked out when the list, the swiped-away messages or the selection actually change, and rows tell Android what kind of row they are so they are reused while scrolling. What you see is the same.
- **Long folders don't slow the lists down any more.** MailCtrl keeps the list of every message it has ever loaded for a folder, and until now a list on screen read all of it again (and, since 0.3.0, decrypted every entry) after any change to any folder of any account. A folder's list now reads its newest 200 messages at first, and 200 more of what's already on the phone each time you scroll to its end; once that has run out, older mail is fetched from the server as before ("scroll to load more" works the same, it just doesn't need the server for what the phone already has). New mail doesn't push older messages out of the list while you're in it. A list also only reads again when its own folder changed, not for changes elsewhere. "All inboxes" was already limited to the newest 600 and is unchanged, apart from reading again only when one of its inboxes changed. The unread count and the "mark all as read" button still count the whole folder.
- **Less reading behind the scenes.** After a refresh MailCtrl read a folder's whole list just to pick the few messages to download ahead, and "load more" read it all to find the oldest message. Both now ask the database for exactly that. The unread numbers on the account chips come from one query instead of one per account.
- **Lists stay responsive during a refresh.** The database behind the message lists now uses SQLite's write-ahead log, so a list on screen can be read while a refresh is writing instead of waiting for it. It is the same database with the same contents (and the same encryption of senders, recipients and subjects); SQLite keeps two extra files next to it (`mailcache.db-wal` and `-shm`), which are excluded from backups like the database itself. An older MailCtrl opens the database as before.
- **Newer build tools and libraries; nothing changes in how MailCtrl looks or works.** MailCtrl is now built with the current stable toolchain: Android Gradle Plugin 8.11.1 → 9.5.1, Gradle 8.14.3 → 9.9.2, Kotlin 2.2.0 → 2.4.21 (with its Compose and serialization compiler plugins) and Compose BOM 2025.07.00 → 2026.09.00 (Compose 1.12.1, Material 3 1.4.0). The libraries move to the versions the newest Ctrl apps use: activity-compose 1.10.1 → 1.13.0, core-ktx 1.16.0 → 1.18.0, lifecycle 2.9.1 → 2.10.0, navigation-compose 2.9.1 → 2.9.8, datastore-preferences 1.1.7 → 1.3.0, kotlinx-serialization-json 1.9.0 → 1.13.0 and kotlinx-coroutines-android 1.10.2 → 1.11.0. Every other library stays at the version it had. No library was added, and CI still checks that no Google Play services, Firebase, ML Kit, Play Core or Tink is in the app.
- **Compiled against the Android 17 SDK.** Compose 1.12 needs `compileSdk` 37, so that goes from 36 to 37. The Android versions MailCtrl runs on and targets are unchanged (`minSdk` 35, `targetSdk` 36), so Android treats the app exactly as before.
- **The app is shrunk by a newer R8.** Android Gradle Plugin 9 compiles Kotlin itself (the separate Kotlin Android plugin is gone from the build files) and brings the R8 version that understands Kotlin 2.4. MailCtrl's own keep rules are unchanged. The newer R8 has stricter defaults than the old one, so the release build needs a check on a phone before the next version is published.
- The checksums Gradle verifies every download against (`gradle/verification-metadata.xml`) were regenerated on CI for the new versions. Built and checked by CI only; not yet run on a phone.

### Fixed

- **Fixed before release: the app would have crashed at start with the new build tools.** MailCtrl uses WorkManager for its background work, and WorkManager stores its jobs in a small Room database that is created by name when the app starts. The shrinker (R8) in Android Gradle Plugin 9 is stricter than the old one and removed the constructor that needs, which makes the app stop right at launch (a known problem with Room 2.6.1 under Android Gradle Plugin 9). A keep rule for that constructor, the same one newer Room versions ship themselves, is now in `app/proguard-rules.pro`. No released version was affected: the new build tools have not been in any release. Built by CI only; not yet run on a phone.
- **"Mark as read" and "Delete" on a notification are more reliable on a slow connection.** Tapping one of them used to sign in to the mail server and do the work inside the few seconds Android gives a notification button; on a slow or unreachable server Android could stop MailCtrl first and the action was lost. The notification still disappears at once, and the work is now handed to a short background job (the same kind that checks for new mail), which starts right away and isn't cut off. Nothing else changes: if the server can't be reached the action isn't repeated later, as before. The job's details (account, folder and message number) are kept by Android's job queue in MailCtrl's private storage until it has run.

### Security

- **The signing key is no longer available to the build.** Until now the release key and its passwords were present in the same GitHub Actions job that runs Gradle, so any build plugin or library could in principle have read them. The build job now has no secrets at all and produces an unsigned APK. A separate job, which checks out no code and runs no Gradle, signs it with `apksigner`, and then refuses to hand it on unless it is signed by exactly the certificate published in SECURITY.md and README.md and its contents are identical to what the build job made. Releases are signed with the same key and the same signature scheme (v2) as before, so updates install as usual. The app itself is unchanged by this. The release step of the new workflow has not run yet for MailCtrl: it runs for the first time with the next version.
- **The build checks that the published fingerprint and the enforced one are the same.** If `build.yml`, SECURITY.md and README.md ever disagree about the signing certificate, the build fails.

### Project

- **Builds no longer use a saved Gradle cache, and the Gradle plugin portal is no longer a plugin source.** Other Ctrl apps had builds fail with "Dependency verification failed ... from repository Gradle Central Plugin Repository", and keep failing until the caches were deleted by hand. The cause (found on DateCtrl): with a restored cache Gradle still fetches the plugin files from Maven Central on every build; when Maven Central can't be reached for a moment, Gradle takes the Kotlin plugin "marker" file from the Gradle plugin portal instead, the portal serves a different file under the same name, verification rightly refuses it, and the failed run then saved that state as the cache for every later run. Now every build and the code scan start from a clean Gradle home (a build takes a minute or two longer), and `settings.gradle.kts` lists only Google's Maven and Maven Central for plugins. Dependency verification itself is unchanged and as strict as before. Nothing in the app changed.

## v0.3.0 (2026-11-20)

**This release encrypts some of what the app stores on the phone. An older version cannot read it afterwards, so export or back up anything you need before you update (details below).** Built and checked by CI only: nothing in this release had been run on a phone when it was published.

### Security

- **The list of your messages is now encrypted on the phone.** MailCtrl keeps a list of your messages (who each one is from and to, and its subject) on the phone so it opens instantly. Until now that list was stored as ordinary text in MailCtrl's private storage (`mailcache.db`), while the messages themselves, your drafts and your passwords were already encrypted. Now the sender, the recipients and the subject of every listed message are encrypted together (AES-256-GCM) with a new random key, the "data key". That key is stored in `data.key` in MailCtrl's private storage, itself encrypted by the same key in the phone's secure hardware (Android Keystore) that already protects your passwords; it needs no fingerprint or PIN, so background mail checks keep working while the phone or MailCtrl is locked. Someone who copies MailCtrl's files off the phone can no longer read who you write with or what about from the list. It doesn't protect against something that can already run as MailCtrl on an unlocked phone: the key is in memory while the app runs. It works the same with or without the app lock.
- **What is deliberately not encrypted, and why.** The list is a database, and MailCtrl sorts and filters it by account, folder, message number, date and read/flagged state, so those stay readable: a copy of the files still shows your folder names, how many messages each has, their dates and sizes, and which are read, flagged or have attachments. The database file as a whole isn't encrypted (that would need an extra library, SQLCipher, which the Ctrl apps don't take on). Your account settings (address, server names, sender name, signature; never the password, which was already encrypted) are read the moment the app starts, before any key could be loaded off the main thread, so they stay as they were. Attachments you open or share are written as ordinary files in the cache for the other app to read, and are removed the next time MailCtrl starts, as before. Settings and the notification bookkeeping (the number of the newest message seen per account) stay as they were. Drafts, kept messages, passwords and OpenPGP keys were already encrypted and are untouched.
- **Your existing list is converted by itself, in the background.** The first time the list is used after the update, MailCtrl encrypts the entries that are still ordinary text, 200 at a time. Each entry is encrypted, decrypted again to check it, and only then written, and each batch is saved as a whole or not at all, so being interrupted (the app closed, the battery empty) just leaves the rest for the next start. Until an entry is converted it's read as before, so the list looks the same throughout. When everything is converted the database file is rewritten once, so the old text doesn't stay behind in its unused parts. Storage chips can still hold old copies until they reuse that space; that's outside what an app can control.
- **If the key is ever lost, nothing of yours is lost.** The list is only a copy of what's on your mail servers. If an encrypted entry can't be opened (the key in the secure hardware is gone, for example after the phone's Keystore was reset), that entry is removed from the list and downloaded again with the next refresh; older pages come back with "Load more". There is no message to tap and nothing to restore. While no key can be had, MailCtrl keeps the list as ordinary text, exactly as before this change; an existing `data.key` is never replaced by a new one.
- **Going back to an older version.** A version of MailCtrl from before this change can't read the encrypted entries and would fail to show the list. Android doesn't install an older version over a newer one anyway; to go back you'd uninstall first, which removes the list, and the older version downloads it again. There's nothing to export first: your mail stays on your servers.

## v0.2.4 (2026-11-20)

Built and checked by CI only: nothing in this release had been run on a phone when it was published.

### Security

- **The mail library is updated to the version with the fix for CVE-2025-7962.** MailCtrl sends and reads mail with JavaMail for Android (`com.sun.mail:android-mail` and `android-activation`), which moves from 1.6.7 to 1.6.8. The older version could be tricked into sending extra SMTP commands when a line break was hidden in a message's addressing; 1.6.8 closes that in the library itself, on top of MailCtrl's own check below. Nothing else about sending or reading mail changes. The checksums Gradle verifies every download against (`gradle/verification-metadata.xml`) were regenerated on CI for the new version.
- **Line breaks and other hidden control characters are refused in everything that becomes a mail header.** MailCtrl now refuses to send when a recipient's address or name, your own sender name or address, the subject or an attachment's name contains a line break or another control character, and tells you why. Such characters could come in through a `mailto:` link, another app's share, or a crafted message you reply to, and would let whoever wrote them add headers or recipients of their own to your message.
- **Text arriving from outside is cleaned first, so you aren't stopped by something you can't see.** A subject handed over by a `mailto:` link or a share, the subject of a message you reply to or forward, and the names filled into To and Cc when you reply have any control character replaced by a space. The hidden Message-ID and References of a reply are put on one clean line.
- **A message that crashes the HTML viewer no longer closes the app.** When Android's web engine crashes on a message or is stopped for using too much memory (a huge or broken HTML mail), Android used to close MailCtrl, and again every time that message was opened. MailCtrl now shows "This message couldn't be displayed." with a Retry button in place of the message, and everything else keeps working.

### Changed

- **Less work for the phone's secure hardware.** The key that protects saved passwords and drafts is looked up once per app start instead of on every read and write. The key itself still never leaves the secure hardware; if the remembered handle stops working, MailCtrl looks the key up again and retries.

## v0.2.3 (2026-11-20)

MailCtrl now loads mail the way Thunderbird does. Thunderbird downloads messages ahead in batches while it refreshes and keeps them on the phone, so opening one needs no connection at all, while MailCtrl fetched each message when you tapped it, with three or four separate requests, and forgot it when the app closed or locked. Every request waits for the network and the server, which is slow over a VPN and with hydroxide (Proton).

### New

- **Messages are downloaded ahead and kept on the phone.** After each refresh, the newest 50 messages of the folder you're looking at come down in the background, many at once in a single request (in batches of up to 2 MB). Messages over 256 KB are skipped, so big attachments stay on the server until you open them. Opening one of these messages is then instant, with no waiting for the server and even without a connection. Messages you open yourself are kept too, up to 1 MB each. "Load more" downloads the older page ahead as well.
- **New mail is ready before you tap the notification.** When a background check finds new mail, those messages are downloaded straight away, so tapping the notification opens the message at once.
- **"Keep messages on this phone" switch** (Settings › Reading, on by default). The copies are encrypted (AES-256-GCM) with a key that is itself protected by the phone's secure hardware and never leaves the phone. They take up to 300 MB in all, and the ones you haven't opened in the longest time are removed first. A message deleted or moved on the server (or from another device) disappears from the phone with the next refresh, and removing an account removes its copies. Turning the switch off removes every copy at once; then only the few newest unread inbox messages are kept in memory, as before.

### Changed

- **Opening a message the phone doesn't have yet takes one request instead of three or four.** The message and its read/flagged state now come in one go. It's also no longer held back until the server has marked it read: it shows straight away, and the read mark goes to the server in the background (if that fails, the message shows as unread again after the next refresh).
- **Refreshing a folder takes fewer requests.** Checking what changed (new messages, removed ones, read and flagged elsewhere) is now one request instead of two. The folder also stays open between refreshes instead of being opened and closed every time, which saved another two. On a quick connection you won't notice, but on mobile data, over a VPN or with hydroxide it's the difference between a refresh that's done at once and one that visibly loads.
- **Downloading ahead is much quicker.** It used to fetch each message on its own, with two requests per message. It now fetches up to 40 messages in one request.
- **Attachments of messages kept on the phone open without downloading them again,** as long as the message was small enough to be kept.

### Privacy

- Until now, messages were only ever kept in memory. With "Keep messages on this phone" on, recent messages are saved on the phone, encrypted as described above, in MailCtrl's private storage, which isn't included in backups. The list of your messages (sender, subject, date) was already kept on the phone. Decrypted OpenPGP messages are still never written to storage. Turn the switch off for the old behaviour.

## v0.2.2 (2026-11-20)

### Changed

- **Signing in is quicker after the first time.** Every new connection to your mail server used to start a brand-new secure session, with the full back-and-forth that takes. MailCtrl now resumes the secure session it already made with that server, which skips most of that exchange. It's kept per server and per set of certificates you trusted, so a certificate you trusted for one server is never reused for another.
- **Less data over the network.** When your mail server offers compression (Gmail does), MailCtrl turns it on, so message lists and messages arrive compressed. This helps most on slow mobile data and over a VPN.
- **MailCtrl signs in before you need it.** As soon as you open MailCtrl, it signs in to your accounts in the background, so the first folder or message you tap doesn't have to wait for a sign-in. After switching networks (Wi-Fi to mobile data, or the other way round) while MailCtrl is open, it drops the old connections and signs in again straight away, instead of waiting for the old ones to time out.

### New

- **Test connection speed.** In an account's settings (tap the profile picture, then the account), "Test connection speed" measures each step with your mail server on a fresh connection: finding the server, signing in, one round trip, opening the inbox, listing the newest 25 messages and downloading the newest one. It also shows whether compression is on. When something is slow it tells you where: a slow round trip means the network (for example a VPN that goes through a relay instead of connecting directly), while a quick round trip with slow listing or downloading means the server itself (for Proton through hydroxide, which fetches and decrypts every message from Proton when it's asked for). The test changes nothing and marks nothing as read.

## v0.2.1 (2026-11-20)

### Changed

- **The app icon matches the other Ctrl apps.** MailCtrl's icon was drawn in a darker set of greys than the rest of the series: a near-black background, a darker keycap and a front bar you could hardly see. It now uses the same background, keycap and bar colours as the other Ctrl apps, so the icons look like one family side by side. The purple symbol and the themed (monochrome) icon are unchanged.

## Project updates (2026-11-19)

### Project

- **The weekly code scan no longer fails at random.** CodeQL has to watch the app being compiled, but its build could take the compiled code from Gradle's build cache instead, and then the scan stopped with "CodeQL detected code written in Java/Kotlin but this run didn't build any of it" (and GitHub mailed a failed run). The scan's build now runs with `--no-build-cache`, so the code is always compiled. No app changes, so no new version.

## v0.2.0 (2026-11-13)

MailCtrl now does OpenPGP itself: encrypted and signed mail, with your own keys, no extra app needed. And "All inboxes" shows every account's mail together, each message tagged with its account's colour.

### New

- **Encrypted mail (OpenPGP), built in.** Read and send encrypted and signed mail without OpenKeychain or any other app. It works with GnuPG, Thunderbird, Proton and other OpenPGP programs (PGP/MIME, and the older inline style for reading).
- **Your own keys.** Make a key under your profile picture › **OpenPGP keys** (Curve25519, or RSA 4096 for very old software), with an expiry date if you like, or import one you already have (a public or secret key file, armored or binary). Every key shows its fingerprint and when it expires. Secret keys never leave the phone: they're encrypted with its secure hardware, and still protected by their own passphrase inside that.
- **Passphrase remembered for a while.** After you type a key's passphrase, MailCtrl remembers it (in memory only) for 5 minutes by default; choose from "Don't remember" to "Until MailCtrl locks or closes" in Settings › OpenPGP. It's always forgotten when the app lock locks.
- **Reading encrypted mail.** Encrypted messages are decrypted on the phone, attachments included; tap **Unlock** to enter your passphrase when it isn't remembered. Messages encrypted without an integrity check are refused, so nobody can tamper with them unnoticed.
- **Signatures you can trust at a glance.** A signed message says **Signed by** who signed it, **Signed with an unknown key** when you don't have the signer's key yet, or **Bad signature** in red when it was changed after signing. It also warns when the key belongs to a different address than the sender's, or has expired.
- **Writing encrypted mail.** **Encrypt** and **Sign** switches under the subject, for each message. MailCtrl tells you which recipients have no key, and never sends a message unencrypted when you asked for encryption. Everything you encrypt is encrypted to your own key too, so you can still read it in Sent. Answering an encrypted message starts with encryption on.
- **Your contacts' keys.** Import them from a file, from a key attached to a message (the key button next to the attachment), or from the sender's **Autocrypt** header (MailCtrl offers it; nothing is imported without your tap). Each key shows its fingerprint to compare with the person.
- **Look up a key (optional).** When someone's key is missing, **Look up** asks their own mail domain for it (Web Key Directory). It only happens when you tap it, and MailCtrl tells you which domain it will contact first. You can turn the button off in Settings.
- **Send your key with Autocrypt (optional).** Turn it on per account, and every message you send carries your public key, so people with Autocrypt-capable apps can write back encrypted.
- **All inboxes.** The Inbox tab shows every account's inbox together, newest first, each message tagged with its account's name and colour. Each chip shows its unread count. Actions (read, flag, archive, delete, move) always happen on the message's own account.
- **Account colours, and which accounts are in All inboxes.** In an account's settings, pick its colour and whether it's part of All inboxes. The unread counts follow that choice, and with several accounts each account's notifications carry its colour as well as its name.
- **All inboxes in the Folders tab,** with its unread count, one tap away.

### Changed

- The "Combined inbox" setting is now called **All inboxes**.

## v0.1.9 (2026-11-13)

### Security

- **Passwords and drafts can use the phone's security chip.** On a new install, the key that encrypts your passwords and drafts is made in the phone's separate security chip (StrongBox) when it has one, and in its regular secure hardware otherwise. If you already use MailCtrl, your existing key stays where it is and nothing changes for you.
- **Wake-ups from ntfy are checked more strictly.** The secret that proves a wake-up really comes from ntfy is now compared in a way that gives nothing away about it, however many fake wake-ups another app sends.
- **The build tool download is checked.** The exact Gradle version used to build MailCtrl is now verified against its published checksum before it's used.

### Performance

- **Starts a little lighter.** The message cache, drafts and the mail connection are only opened when they're first needed, instead of all at once when MailCtrl starts (for example for a background check).

## v0.1.8 (2026-11-12)

### Changed

- **Slightly smaller download.** The bundled JetBrains Mono font (numbers, readouts and labels) no longer carries the Cyrillic, Vietnamese and maths-alphabet letters MailCtrl never shows itself, which takes about 0.1 MB off the download and 0.2 MB off the installed app. Everything looks the same; if a name or a log line shown in that font uses one of those scripts, those letters are now drawn with your phone's own font.

## v0.1.7 (2026-11-12)

MailCtrl is much faster: lists refresh in a fraction of the time, messages open quicker, and switching tabs no longer waits for the server.

### Changed

- **Stays signed in between actions.** MailCtrl used to sign in to your mail server again after 45 seconds without use, so almost everything you did started with a new secure connection and sign-in. The connection is now kept for 5 minutes, so most actions go straight to the server.
- **Refreshing only downloads what changed.** A refresh used to download the details of up to 200 messages again every time. It now asks only for new messages, plus which of the messages already on the phone were read, flagged, answered or removed. An unchanged inbox refreshes almost instantly, even on mobile data.
- **Opening a message never waits for a refresh.** Each account now has a second connection just for what you do yourself, so a refresh running in the background no longer holds up opening, flagging or moving a message.
- **Messages open in one go.** A message (up to about 900 KB, which is most mail) is now downloaded whole in a single request instead of part by part, including the pictures inside it. Its attachments then open without downloading again.
- **Subject and sender show straight away** when you open a message, while the rest loads.
- **Opening a message again is instant.** The messages you opened lately are kept in memory (never on storage) and forgotten as soon as MailCtrl locks or closes.
- **The newest unread messages are read ahead.** After the inbox refreshes, up to 5 small unread messages are downloaded in the background so they open instantly. They stay unread, and nothing from the internet is loaded for them.
- **Switching tabs doesn't refresh again.** Coming back to the Inbox or a folder within 30 seconds of the last refresh (2 minutes for the Folders tab) shows what's there without asking the server. Pull down to refresh at any time.
- **Folders tab loads faster.** Unread and total counts now take one request per folder instead of two, and Gmail's All Mail (slow to count) is no longer counted.
- **Staying in the same folder is quicker.** The folder you're working in stays open between actions, so the next message, flag or move in it needs one request fewer.
- **The message viewer is ready sooner.** Its engine is started in the background shortly after MailCtrl opens, so the first message you open doesn't wait for it.

### Fixed

- **No more long hangs after switching networks.** When the phone moves between Wi-Fi and mobile data, or your VPN goes up or down, MailCtrl now drops its old connections at once instead of waiting up to a minute for them to time out.
- **Shorter waits on a dead connection.** A server that stops answering now times out after 30 seconds instead of 60.

## v0.1.6 (2026-11-05)

MailCtrl now needs Android 15 or newer.

### Changed

- **Needs Android 15 or newer.** Android 13 no longer gets security updates and Android 14's end early 2027, so MailCtrl now supports Android 15, 16 and 17 only. On older phones the version you have keeps working, but it won't get updates.

## v0.1.5 (2026-11-05)

Floating windows from other apps can no longer cover the lock screen, PIN screens or confirmations, and files shared to MailCtrl must really belong to the app that shares them.

### Security

- **No floating windows over the lock screen, PIN screens and confirmations.** While the lock screen, choosing or changing your PIN, turning the lock off, **Forgot PIN?**, or a confirmation is showing, other apps' floating windows, such as chat heads and screen overlays, are hidden. A malicious app can then no longer lay something over a button to trick you into tapping it. This covers deleting a message, discarding a draft, emptying a folder, removing an account and trusting a server's certificate. Floating windows show again as soon as that screen closes; reading and writing mail are never affected. This uses a new permission, "Hide other apps' floating windows", which Android grants at install without asking.
- **Lock and PIN screens are hidden from apps that misuse accessibility** (Android 14 and newer). Only real accessibility tools, such as TalkBack and other screen readers, can read the lock screen and PIN pad; other apps with accessibility access can't see what's on them. Screen readers work exactly as before.
- **Shared files must belong to the app that shares them** (Android 15 and newer). When another app shares a file to MailCtrl, Android now checks that the sharing app can read that file itself, so no app can make MailCtrl attach something it isn't allowed to see. Sharing from your gallery, file manager and other apps works as before.
- **Stricter handling of requests from other apps** (Android 16 and newer). Other apps can only open MailCtrl the way it expects: the home-screen icon and its **Write** shortcut, mailto: links, sharing and ntfy's wake-ups keep working, and anything else is refused by Android.

### Project

- **Every library and Gradle plugin download is checked.** The build now refuses any library or plugin whose SHA-256 checksum doesn't match the list in the repo, so a changed or swapped download can't end up in the app.
- README: a new **Check a download** section (the signing-key fingerprint, the SHA-256 in the release notes and `gh attestation verify`), the new permission in the permissions table, and how to update the checksum list when a dependency changes.

## Project updates (2026-11-05)

### Project

- **Releases can be checked against this repo.** Each release now carries a signed build provenance attestation (made by GitHub with Sigstore) that ties the APK to this repo's build workflow and the tagged commit, and the release notes list the APK's SHA-256 checksum.
- **Tighter build workflows.** Every workflow starts with no permissions and each job gets only what it needs; only the release job can write, and only to publish the release and its attestation.
- **New security checks on GitHub:** zizmor checks the workflows for security problems on every workflow change, and CodeQL scans the app's code every week and on every app change (results in the Security tab; it never blocks a release).
- **New manual workflow** that records the SHA-256 of every library and Gradle plugin the build downloads, so the build can refuse anything that has been changed or swapped. No app changes, so no new version.

## v0.1.4 (2026-11-05)

Other apps can no longer open your messages through MailCtrl, and with the app lock on, notifications no longer show your mail unless you want them to.

### Security

- **Only MailCtrl's own notifications can open a message.** Tapping a new-mail notification opens that message. Before, any other app on the phone could ask MailCtrl to open a message the same way, by account, folder and message number. MailCtrl's notifications now carry a secret that's made once on your phone, and a request to open a message without it just opens the inbox. Notifications open their message as before, and the **Compose** shortcut on the app icon, mailto: links and sharing to MailCtrl work as before.

### Changed

- **With the app lock on, notifications just say "New mail" by default.** Before, new-mail notifications showed the sender and subject even while MailCtrl was locked, so anyone holding the unlocked phone could read who wrote to you and about what without the PIN. Now, if you never picked a **Notification content** yourself, notifications only say "New mail" while the app lock is on (and still show the sender and subject when it's off). If you did pick one under **Settings > Privacy and security > Notification content**, MailCtrl keeps using your choice. If you had picked "Sender only" or "Just New mail" before this update, that choice is kept; if you want sender and subject while the app lock is on, pick **Sender and subject** there.

## v0.1.3 (2026-11-05)

An unused permission is gone, release builds no longer keep library debug logging, and there's now a security policy and a full permission list.

### Privacy

- **The foreground-service permission is gone.** Android's background work library added it, but MailCtrl's mail checks never run as a foreground service, so Android no longer lists it for MailCtrl.
- **No debug logging in release builds.** Debug, verbose and info messages from the libraries MailCtrl uses are now stripped from the app, so nothing about your accounts or mail can end up in the phone's system log. MailCtrl's own code already logged nothing.
- **One less entry point for other apps.** A receiver the Android build tools add for developer tooling (the profile installer) is removed, as in the other Ctrl apps. Only a connected computer could reach it, so nothing changes for you.
- The **Ignore battery optimisations** permission stays: it's only used by the **Battery** row under **Notifications**, which asks Android to let MailCtrl run unrestricted when you tap it. The README now explains it.

### Project

- New **SECURITY.md**: how to report a security problem privately, what counts, how MailCtrl protects you, and the fingerprint of the key every release is signed with.
- The build now checks that the Gradle wrapper is an official Gradle release, and fails if any Google Play services, Firebase, ML Kit, Play Core or Tink library ever ends up in the app.
- `.gitignore` also covers signing-key property files, `.p12` keys, `local.properties` in any folder and `google-services.json`, so they can't be committed by accident.
- README: a new **Permissions** section with every permission and what it's for, the links the app opens and the message viewer's protections under Privacy, a pointer to SECURITY.md, and the Ctrl series list now has all 28 apps with their current names.

## v0.1.2 (2026-10-27)

A shortcut to make an app password while adding an account.

### New

- **Make an app password.** When you add a Gmail, Yahoo or iCloud address, a **Make an app password** button appears under the password field. It opens that provider's app-password page in your browser, so you can make one and paste it straight back into MailCtrl. MailCtrl itself never visits the page; it only opens when you tap the button.

## v0.1.1 (2026-10-27)

Clearer sign-in errors, and Gmail app passwords work however you paste them.

### Fixed

- **Gmail app passwords pasted with spaces.** The app password is shown in four groups ("abcd efgh ijkl mnop"); the spaces are now dropped when signing in, so it works pasted either way.

### Changed

- **Sign-in errors say what the server said.** When a server refuses the password, MailCtrl now shows its own explanation under the error, so you can see whether the password is wrong or something else is needed.
- **"Needs an app password"** is shown when the server says your normal password can't be used here, with what to do: turn on two-step sign-in, make an app password and paste that instead.
- **"Confirm in a web browser"** is shown when the provider blocked the sign-in until you approve it on the web.

## v0.1.0 (2026-10-27)

The first release: an email app in the spirit of Thunderbird, talking straight to your own IMAP and SMTP servers, private and Google-free.

### New

- **Accounts.** Add as many mail accounts as you like. A known address only needs its password (or app password); for other addresses MailCtrl guesses the servers from your domain and, if that doesn't work, shows the server settings (address, port, SSL/TLS, STARTTLS or none, username) to check. Both servers are signed in to before anything is saved.
- **Proton Mail through hydroxide or Proton Mail Bridge.** A Proton address asks for the address of your own hydroxide or Bridge server and fills in its ports (1143 and 1025). Use it over a VPN; "Put sent mail in Sent" is off, because Proton files sent mail itself.
- **Trust a self-signed certificate.** When a server's certificate isn't trusted by the phone (Bridge's, or a private authority's), MailCtrl shows its fingerprint, who it's for and until when it's valid, and lets you trust exactly that certificate for the account.
- **Inbox tab.** Every account's inbox together, newest first, with a small label showing which account each message is for, or one account at a time with the chips at the top. Pull down to refresh; older mail loads as you scroll. Mark everything as read with one button.
- **Folders tab.** Every account with all its folders and their unread counts, nested as on the server. Sent, Drafts, Archive (or All Mail), Junk and Trash are recognised by themselves and shown first. Trash and Junk can be emptied.
- **Search tab.** Searches on the server, in the subject, sender, recipients and text: in the inbox, Sent, Archive or every folder of an account.
- **Reading messages.** Subject, sender, date and (tap the sender) every recipient, then the message. HTML messages show in a locked-down viewer with no scripts; plain-text messages show as text with tappable links and addresses. Every link asks first and shows where it really goes.
- **Pictures from the internet blocked by default.** Tap **Load** to show them for one message, or choose **Always load** in Settings. Pictures sent inside the message always show.
- **Attachments.** Open them in another app, share them, or save them anywhere with Android's file picker.
- **Write, reply, reply all and forward.** Choose which account to write from, add Cc and Bcc, attach files from any app, and keep the original attachments when forwarding. Replies quote the original and thread properly in other mail apps; the original is marked as answered once sent.
- **Signatures**, per account, added to new messages, replies and forwards.
- **Sending in the background.** Leaving the screen doesn't stop a message from going out. If sending fails, you're told why (also with a notification) and the message is kept as a draft.
- **Drafts on this phone.** Leaving a message you started keeps it as a draft, encrypted on the phone. Open drafts from the Folders tab or your profile picture. (Attachments aren't kept in drafts.)
- **Organise mail.** Archive, delete (to Trash), flag, mark read or unread, move to any folder or to Junk, from an open message or for several at once after a long press in a list.
- **Swipe actions.** Choose what swiping a message left or right does: archive, delete, read or unread, flag, or nothing. Archive and Delete show an **Undo** bar for a few seconds.
- **Unsubscribe** from newsletters that offer it, from the message's menu.
- **New-mail notifications**, one per message and grouped per account, with **Mark as read** and **Delete**. MailCtrl checks your inboxes itself every 15, 30 or 60 minutes or every 3 hours; per account they can be turned off.
- **Instant notifications with ntfy.** Turn on **Instant with ntfy** and give its push address to whatever watches your mailbox (for example goimapnotify next to hydroxide); MailCtrl is woken the moment mail arrives and checks straight away. A test button sends a wake-up to check it works.
- **Notification content**: sender and subject, the sender only, or just "New mail".
- **mailto: links and Share to MailCtrl** from any app, with recipients, subject, text and files filled in. A **Write** shortcut on the launcher icon.
- **App lock** with its own PIN and optional fingerprint unlock, shared with every Ctrl app, plus **Hide in screenshots** and **Hide in recent apps** switches.
- The **Ctrl / Signal** look in **dark and light**, following your phone's setting, with a side rail on tablets.

### Security

- Passwords are encrypted with a key in the phone's secure hardware. With the app lock on and notifications off they're also sealed with the app PIN; drafts are always sealed with the PIN while the app lock is on.
- Encrypted connections are checked like a browser does (trusted certificate, made out to the server's name); STARTTLS is required when chosen, never silently skipped.
- The message viewer runs no JavaScript, opens no frames, forms or files, never navigates by itself, never loads anything from the internet unless you allow pictures, and never looks links up online.
- MailCtrl greets mail servers with a neutral address instead of the phone's name, only signs in with plain password methods (never NTLM, which would leak the phone's name), and makes Message-IDs without the app's name in them.
- The sign-in and server screens are always kept out of screenshots, and passwords are never shown again after saving.

### Privacy

- Telemetry-free: no analytics, crash reporting or tracking. MailCtrl only connects to your own mail servers (and your own ntfy address when you test it).
- No automatic backups of MailCtrl's data; your mail stays on your servers.
