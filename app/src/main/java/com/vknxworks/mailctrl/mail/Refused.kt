package com.vknxworks.mailctrl.mail

/** Messages that a server refused to change later than you did it: they go back in the list. */
object Refused {
    /**
     * Which messages to read again for [uids], in a list whose oldest message is [oldest]. The list has no holes: from
     * below its end they come with all that is [between] there and its end, or not at all when that is more than [most]
     * (scrolling down brings those).
     */
    fun toPutBack(uids: Collection<Long>, oldest: Long, between: Collection<Long>, most: Int): List<Long> =
        (uids.filter { it >= oldest } + between.filter { it < oldest }.takeIf { it.size <= most }.orEmpty()).distinct().sorted()
}
