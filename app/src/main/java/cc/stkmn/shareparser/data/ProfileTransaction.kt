package cc.stkmn.shareparser.data

/** A failed read must never become an empty starting point for a write. */
internal fun commitProfiles(
    lock: Any,
    read: () -> List<Profile>,
    change: (List<Profile>) -> List<Profile>,
    write: (List<Profile>) -> Unit
) = synchronized(lock) {
    val previous = read()
    val updated = change(previous)
    if (previous != updated) write(updated)
}
