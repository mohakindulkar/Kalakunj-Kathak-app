package app.avartan.data

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import app.avartan.net.OnlineState
import kotlinx.serialization.KSerializer
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors

/** Keeps the register as JSON in the app's private folder, with yesterday's copy beside it. */
class FileStorage(context: Context) : Storage {
    private val dir = File(context.filesDir, "class").apply { mkdirs() }
    private val prefsFile = File(dir, "prefs.json")
    private val writer = Executors.newSingleThreadExecutor()

    private fun file(book: Book) = File(dir, when (book) { Book.Mine -> "class.json"; Book.Joined -> "joined.json"; Book.Sample -> "sample.json" })

    // Reads wait their turn behind writes, so turning back to a book just left finds its last line.
    override fun loadData(book: Book): ClassData = writer.submit<ClassData> { read(file(book), ClassData.serializer()) ?: ClassData() }.get()
    override fun loadPrefs() = read(prefsFile, Prefs.serializer()) ?: Prefs()
    override fun saveData(book: Book, data: ClassData) = write(file(book), ClassData.serializer(), data)
    override fun savePrefs(prefs: Prefs) = write(prefsFile, Prefs.serializer(), prefs)

    private fun online(book: Book) = File(dir, "online-${book.name.lowercase(java.util.Locale.ROOT)}.json")
    override fun loadOnline(book: Book) = writer.submit<OnlineState> { read(online(book), OnlineState.serializer()) ?: OnlineState() }.get()
    override fun saveOnline(book: Book, state: OnlineState) = write(online(book), OnlineState.serializer(), state)

    private fun <T> read(file: File, serializer: KSerializer<T>): T? {
        for (f in listOf(file, spare(file))) {
            if (!f.exists()) continue
            try {
                return AppJson.decodeFromString(serializer, AtomicFile(f).readFully().decodeToString())
            } catch (e: IOException) {
                Log.e(TAG, "Couldn't read ${f.name}", e)
            } catch (e: IllegalArgumentException) {
                // Never overwrite a register that can't be read: set it aside for recovery.
                Log.e(TAG, "${f.name} is damaged", e)
                f.copyTo(File(dir, "${f.name}.damaged"), overwrite = true)
            }
        }
        return null
    }

    private fun <T> write(file: File, serializer: KSerializer<T>, value: T) = writer.execute {
        try {
            val spare = spare(file)
            if (file.exists() && System.currentTimeMillis() - spare.lastModified() > DAY) file.copyTo(spare, overwrite = true)
            val atomic = AtomicFile(file)
            val out = atomic.startWrite()
            try {
                out.write(AppJson.encodeToString(serializer, value).toByteArray())
                atomic.finishWrite(out)
            } catch (e: IOException) {
                atomic.failWrite(out)
                throw e
            }
        } catch (e: IOException) {
            Log.e(TAG, "Couldn't save ${file.name}", e)
        }
    }

    private fun spare(file: File) = File(dir, "${file.name}.yesterday")

    private companion object {
        const val TAG = "Avartan"
        const val DAY = 24 * 3600_000L
    }
}
