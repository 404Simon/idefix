package dev.idefix.app.util

import java.security.MessageDigest

object Hashing {
    fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).toHexString()
}
