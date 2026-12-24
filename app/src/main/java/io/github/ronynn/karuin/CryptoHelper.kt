package io.github.ronynn.karuin

import android.util.Base64
import java.security.SecureRandom

object CryptoHelper
{
  private const val MARKER = "[KARUI]"
  private const val ENC_PREFIX = "[enc]"

  fun isEncrypted(value: String?): Boolean = value?.startsWith(ENC_PREFIX) == true

  fun generateSaltHex(): String
  {
    val bytes = ByteArray(16)
    SecureRandom().nextBytes(bytes)
    return bytes.joinToString("") { "%02x".format(it) }
  }

  fun deriveKey(pin: String, salt: String): ByteArray = "$pin:$salt".toByteArray(Charsets.UTF_8)

  fun encrypt(key: ByteArray, plaintext: String): String
  {
    val data = (MARKER + plaintext).toByteArray(Charsets.UTF_8)
    val cipher = rc4(key, data)
    return ENC_PREFIX + Base64.encodeToString(cipher, Base64.NO_WRAP)
  }

  fun decrypt(key: ByteArray, ciphertext: String): String?
  {
    if (!ciphertext.startsWith(ENC_PREFIX)) return null
    return try
    {
      val raw = Base64.decode(ciphertext.removePrefix(ENC_PREFIX), Base64.DEFAULT)
      val plain = String(rc4(key, raw), Charsets.UTF_8)
      if (plain.startsWith(MARKER)) plain.removePrefix(MARKER) else null
    }
    catch (_: Exception)
    {
      null
    }
  }

  private fun rc4(key: ByteArray, input: ByteArray): ByteArray
  {
    val s = IntArray(256) { it }
    var j = 0
    for (i in 0 until 256)
    {
      j = (j + s[i] + (key[i % key.size].toInt() and 0xFF)) and 0xFF
      val tmp = s[i]
      s[i] = s[j]
      s[j] = tmp
    }
    var i = 0
    j = 0
    val out = ByteArray(input.size)
    for (k in input.indices)
    {
      i = (i + 1) and 0xFF
      j = (j + s[i]) and 0xFF
      val tmp = s[i]
      s[i] = s[j]
      s[j] = tmp
      out[k] = (input[k].toInt() xor s[(s[i] + s[j]) and 0xFF]).toByte()
    }
    return out
  }
}