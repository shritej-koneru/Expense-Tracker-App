package fm.mrc.expensetracker.domain

/** Whether a release [tag] such as "v2.6" or "2.6.1" is newer than the [installed] version name. */
fun isNewer(tag: String, installed: String): Boolean {
    fun parts(version: String) = version.trim().removePrefix("v").removePrefix("V")
        .split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
    val new = parts(tag)
    val old = parts(installed)
    for (i in 0 until maxOf(new.size, old.size)) {
        val difference = new.getOrElse(i) { 0 } - old.getOrElse(i) { 0 }
        if (difference != 0) return difference > 0
    }
    return false
}
