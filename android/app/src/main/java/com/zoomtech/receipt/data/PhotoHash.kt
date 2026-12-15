package com.zoomtech.receipt.data

import java.security.MessageDigest

/** 사진을 가볍게 알아보는 표식. 사진 원본은 남기지 않고 이 값만 저장한다. */
object PhotoHash {

    private const val HEX = "0123456789abcdef"
    private const val BYTES = 8

    /** 같은 사진이면 같은 값. 앞 8바이트(64비트)만 쓴다. */
    fun of(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val text = StringBuilder(BYTES * 2)
        for (index in 0 until BYTES) {
            val value = digest[index].toInt() and 0xFF
            text.append(HEX[value ushr 4]).append(HEX[value and 0x0F])
        }
        return text.toString()
    }
}
