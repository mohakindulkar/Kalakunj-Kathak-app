package app.avartan.net

import app.avartan.data.AppJson
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.serializer
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

// The other end of server/src/index.js.

@Serializable data class Put(val id: String, val key: String, val at: Long, val loud: Boolean, val pass: String)
@Serializable data class TeacherAsk(val put: List<Put> = emptyList(), val drop: List<String> = emptyList(), val since: Long = 0)
@Serializable data class Event(val seq: Long, val student: String, val id: String, val kind: String, val body: String, val at: Long)
@Serializable data class TeacherReply(
    val now: Long, val events: List<Event> = emptyList(), val more: Boolean = false, val gateway: String = "none",
    val topics: List<String> = emptyList(), val push: PushConfig? = null,
)
@Serializable data class Keys(val key: String? = null, val secret: String? = null)
@Serializable data class GatewayReply(val gateway: String = "none")
@Serializable data class PaidBody(val amount: Int, val reference: String, val test: Boolean = false)

@Serializable data class ClaimPut(val id: String, val body: String)
@Serializable data class StudentAsk(val have: Long = 0, val claims: List<ClaimPut> = emptyList())
@Serializable data class PaidOnline(val id: String, val amount: Int, val test: Int = 0, val payment: String? = null, val at: Long)
@Serializable data class StudentReply(
    val now: Long, val at: Long = 0, val pass: String? = null, val paid: List<PaidOnline> = emptyList(), val gateway: String = "none",
    val topics: List<String> = emptyList(), val push: PushConfig? = null,
)
@Serializable data class PayAsk(val amount: Int, val about: String, val name: String, val phone: String = "")
@Serializable data class PayReply(val order: String, val status: String, val url: String? = null)
@Serializable data class CheckAsk(val order: String)

/** Which Firebase project wakes this phone. The server hands it out, so the app needs no rebuilding for it. */
@Serializable data class PushConfig(val project: String, val sender: String, val app: String, val key: String)

@Serializable private data class Trouble(val error: String = "", val detail: String = "")
@Serializable private class Empty

/** The server was reached and said no. */
class Refused(val status: Int, val code: String, detail: String) : IOException("$status $code $detail")

/** Every call blocks, so call it off the main thread. */
class Server(private val base: String, private val agent: String) {
    fun teacherSync(token: String, ask: TeacherAsk): TeacherReply = post("teacher/sync", token, ask)
    fun gateway(token: String, keys: Keys): GatewayReply = post("teacher/gateway", token, keys)
    fun leave(token: String) { post<Empty, Empty>("teacher/leave", token, Empty()) }
    fun studentSync(token: String, ask: StudentAsk): StudentReply = post("student/sync", token, ask)
    fun pay(token: String, ask: PayAsk): PayReply = post("student/pay", token, ask)
    fun check(token: String, order: String): PayReply = post("student/check", token, CheckAsk(order))

    private inline fun <reified A, reified R> post(path: String, token: String, body: A): R = post(path, token, AppJson.encodeToString(serializer<A>(), body), serializer<R>())

    private fun <R> post(path: String, token: String, body: String, reply: KSerializer<R>): R {
        val c = URL("$base/v1/$path").openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 12_000
            c.readTimeout = 20_000
            c.doOutput = true
            c.useCaches = false
            c.setRequestProperty("Authorization", "Bearer $token")
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("User-Agent", agent)
            val bytes = body.toByteArray()
            c.setFixedLengthStreamingMode(bytes.size)
            c.outputStream.use { it.write(bytes) }
            val status = c.responseCode
            val text = (if (status < 400) c.inputStream else c.errorStream)?.use { it.readBytes().decodeToString() }.orEmpty()
            if (status != 200) {
                val t = runCatching { AppJson.decodeFromString(Trouble.serializer(), text) }.getOrDefault(Trouble())
                throw Refused(status, t.error, t.detail)
            }
            return AppJson.decodeFromString(reply, text)
        } catch (e: SerializationException) {
            // A hotel or college Wi-Fi sign-in page, most likely, answering in the server's place.
            throw IOException("That wasn't the server", e)
        } finally {
            c.disconnect()
        }
    }
}
