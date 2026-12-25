package com.vknxworks.mailctrl.data.lock

/** What accounts and drafts need of the app lock: [LockVault] on the phone, a pretend one in the tests. */
interface TextVault {
    val enabled: Boolean
    val isOpen: Boolean
    fun seal(plain: String): String?
    fun open(sealed: String): String?
}

class LockTextVault(private val vault: LockVault) : TextVault {
    override val enabled get() = vault.enabled
    override val isOpen get() = vault.isOpen
    override fun seal(plain: String) = vault.seal(plain)
    override fun open(sealed: String) = vault.open(sealed)
}
