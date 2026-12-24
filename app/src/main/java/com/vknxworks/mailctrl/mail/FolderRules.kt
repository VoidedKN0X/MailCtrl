package com.vknxworks.mailctrl.mail

/** What may be done to which folder. No Android code, so it's tested on the computer. */
object FolderRules {
    enum class Problem { EMPTY, CHARACTER, STANDARD, EXISTS }

    /** What a folder is for by its name, for servers that don't say it (RFC 6154). */
    fun roleOfName(name: String): FolderRole = when (name.lowercase()) {
        "inbox" -> FolderRole.INBOX
        "sent", "sent items", "sent mail", "sent messages", "verzonden", "verzonden items", "gesendet", "envoyés" -> FolderRole.SENT
        "drafts", "draft", "concepten", "entwürfe", "brouillons" -> FolderRole.DRAFTS
        "trash", "deleted", "deleted items", "deleted messages", "bin", "prullenbak", "papierkorb", "corbeille" -> FolderRole.TRASH
        "junk", "spam", "junk e-mail", "ongewenst" -> FolderRole.JUNK
        "archive", "archives", "archief", "archiv" -> FolderRole.ARCHIVE
        else -> FolderRole.OTHER
    }

    /** What's wrong with [name] for a new folder next to folders with the names [there]; null: nothing. */
    fun problem(name: String, there: Collection<String>): Problem? {
        val n = name.trim()
        return when {
            n.isEmpty() -> Problem.EMPTY
            // The usual separators (a folder in a folder), what IMAP uses for "all", and what can't be shown.
            n.any { it in "/\\.%*\"" || it.isISOControl() } || n.length > 100 -> Problem.CHARACTER
            // MailCtrl would take it for the folder of that kind.
            roleOfName(n) != FolderRole.OTHER -> Problem.STANDARD
            there.any { it.equals(n, ignoreCase = true) } -> Problem.EXISTS
            else -> null
        }
    }

    /** Whether [f] is in [parent], at any depth. */
    fun isIn(f: FolderInfo, parent: FolderInfo): Boolean =
        f.depth > parent.depth && f.fullName.length > parent.fullName.length + 1 && f.fullName.startsWith(parent.fullName) &&
            f.fullName[parent.fullName.length] == f.fullName[f.fullName.length - f.name.length - 1]

    /** Only a folder of your own: not Inbox, Sent, Trash and the like, nor one that has such a folder in it. */
    fun mayRename(f: FolderInfo, all: List<FolderInfo>): Boolean =
        f.role == FolderRole.OTHER && all.none { it.role != FolderRole.OTHER && isIn(it, f) }

    /** As [mayRename], and with no folders in it: those go first, one by one. */
    fun mayDelete(f: FolderInfo, all: List<FolderInfo>): Boolean = f.role == FolderRole.OTHER && all.none { isIn(it, f) }

    /** The names next to [f] or, with null, at the top. */
    fun inside(parent: FolderInfo?, all: List<FolderInfo>): List<String> =
        all.filter { if (parent == null) it.depth == 0 else it.depth == parent.depth + 1 && isIn(it, parent) }.map { it.name }
}
