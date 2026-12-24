package app.avartan.net

import app.avartan.data.Student
import java.io.ByteArrayOutputStream
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.zip.DataFormatException
import java.util.zip.Deflater
import java.util.zip.Inflater
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * What keeps the server from reading anyone's class. Every invite carries a secret only the
 * teacher's phone and that student's phone have. From it come two different things: a token that
 * tells the server whose letterbox to open, and the key to what is inside, which it never gets.
 */
object Seal {
    private val random = SecureRandom()

    fun token(s: Student): String = b64(mac(s, "avartan auth ${s.id}"))
    /** What the server knows a student by. */
    fun key(s: Student): String = sha(token(s))
    fun newToken(): String = b64(ByteArray(32).also(random::nextBytes))

    fun close(s: Student, kind: String, plain: String, iv: ByteArray = ByteArray(12).also(random::nextBytes)): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(mac(s, "avartan seal ${s.id}"), "AES"), GCMParameterSpec(128, iv))
        c.updateAAD(kind.toByteArray())
        return b64(iv + c.doFinal(squeeze(plain.toByteArray())))
    }

    /** Null if it was locked for someone else, or touched on the way. */
    fun open(s: Student, kind: String, sealed: String): String? = try {
        val raw = Base64.getUrlDecoder().decode(sealed)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, SecretKeySpec(mac(s, "avartan seal ${s.id}"), "AES"), GCMParameterSpec(128, raw, 0, 12))
        c.updateAAD(kind.toByteArray())
        swell(c.doFinal(raw, 12, raw.size - 12))
    } catch (_: GeneralSecurityException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: DataFormatException) {
        null
    }

    fun sha(text: String): String = MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    private fun mac(s: Student, what: String) = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(s.secret.toByteArray(), "HmacSHA256")) }.doFinal(what.toByteArray())
    private fun b64(b: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(b)

    private fun squeeze(raw: ByteArray): ByteArray {
        val d = Deflater(Deflater.BEST_COMPRESSION, true).apply { setInput(raw); finish() }
        val out = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        while (!d.finished()) out.write(buf, 0, d.deflate(buf))
        d.end()
        return out.toByteArray()
    }

    private fun swell(raw: ByteArray): String? {
        val i = Inflater(true).apply { setInput(raw) }
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (!i.finished()) {
            val n = i.inflate(buf)
            if (n == 0 && (i.needsInput() || i.needsDictionary())) return null
            out.write(buf, 0, n)
            if (out.size() > 4_000_000) return null
        }
        i.end()
        return out.toString("UTF-8")
    }
}
