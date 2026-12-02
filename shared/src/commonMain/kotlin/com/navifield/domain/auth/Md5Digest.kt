package com.navifield.domain.auth

/**
 * Pure-Kotlin RFC 1321 MD5 implementation for Subsonic salted token authentication.
 */
object Md5Digest {
    private val shiftAmounts =
        intArrayOf(
            7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22,
            5, 9, 14, 20, 5, 9, 14, 20, 5, 9, 14, 20, 5, 9, 14, 20,
            4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23,
            6, 10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21,
        )

    private val tableK =
        intArrayOf(
            0xd76aa478.toInt(), 0xe8c7b756.toInt(), 0x242070db, 0xc1bdceee.toInt(),
            0xf57c0faf.toInt(), 0x4787c62a, 0xa8304613.toInt(), 0xfd469501.toInt(),
            0x698098d8, 0x8b44f7af.toInt(), 0xffff5bb1.toInt(), 0x895cd7be.toInt(),
            0x6b901122, 0xfd987193.toInt(), 0xa679438e.toInt(), 0x49b40821,
            0xf61e2562.toInt(), 0xc040b340.toInt(), 0x265e5a51, 0xe9b6c7aa.toInt(),
            0xd62f105d.toInt(), 0x02441453, 0xd8a1e681.toInt(), 0xe7d3fbc8.toInt(),
            0x21e1cde6, 0xc33707d6.toInt(), 0xf4d50d87.toInt(), 0x455a14ed,
            0xa9e3e905.toInt(), 0xfcefa3f8.toInt(), 0x676f02d9, 0x8d2a4c8a.toInt(),
            0xfffa3942.toInt(), 0x8771f681.toInt(), 0x6d9d6122, 0xfde5380c.toInt(),
            0xa4beea44.toInt(), 0x4bdecfa9, 0xf6bb4b60.toInt(), 0xbebfbc70.toInt(),
            0x289b7ec6, 0xeaa127fa.toInt(), 0xd4ef3085.toInt(), 0x04881d05,
            0xd9d4d039.toInt(), 0xe6db99e5.toInt(), 0x1fa27cf8, 0xc4ac5665.toInt(),
            0xf4292244.toInt(), 0x432aff97, 0xab9423a7.toInt(), 0xfc93a039.toInt(),
            0x655b59c3, 0x8f0ccc92.toInt(), 0xffeff47d.toInt(), 0x85845dd1.toInt(),
            0x6fa87e4f, 0xfe2ce6e0.toInt(), 0xa3014314.toInt(), 0x4e0811a1,
            0xf7537e82.toInt(), 0xbd3af235.toInt(), 0x2ad7d2bb, 0xeb86d391.toInt(),
        )

    private const val HEX_CHARS = "0123456789abcdef"

    fun md5Hex(input: String): String {
        val message = input.encodeToByteArray()
        val messageLenBytes = message.size
        val numBlocks = ((messageLenBytes + 8) ushr 6) + 1
        val totalLen = numBlocks shl 6
        val padded = ByteArray(totalLen)
        message.copyInto(padded)
        padded[messageLenBytes] = 0x80.toByte()

        val messageLenBits = messageLenBytes.toLong() * 8L
        for (i in 0 until 8) {
            padded[totalLen - 8 + i] = ((messageLenBits ushr (8 * i)) and 0xFF).toByte()
        }

        var a = 0x67452301
        var b = 0xefcdab89.toInt()
        var c = 0x98badcfe.toInt()
        var d = 0x10325476

        val buffer = IntArray(16)
        for (blockIdx in 0 until numBlocks) {
            val base = blockIdx shl 6
            for (j in 0 until 16) {
                val offset = base + (j shl 2)
                buffer[j] =
                    (padded[offset].toInt() and 0xFF) or
                    ((padded[offset + 1].toInt() and 0xFF) shl 8) or
                    ((padded[offset + 2].toInt() and 0xFF) shl 16) or
                    ((padded[offset + 3].toInt() and 0xFF) shl 24)
            }

            var origA = a
            var origB = b
            var origC = c
            var origD = d

            for (i in 0 until 64) {
                val div16 = i ushr 4
                val f: Int
                val bufferIndex: Int
                when (div16) {
                    0 -> {
                        f = (origB and origC) or (origB.inv() and origD)
                        bufferIndex = i
                    }
                    1 -> {
                        f = (origD and origB) or (origD.inv() and origC)
                        bufferIndex = (5 * i + 1) and 0x0F
                    }
                    2 -> {
                        f = origB xor origC xor origD
                        bufferIndex = (3 * i + 5) and 0x0F
                    }
                    else -> {
                        f = origC xor (origB or origD.inv())
                        bufferIndex = (7 * i) and 0x0F
                    }
                }
                val temp = origB + (origA + f + tableK[i] + buffer[bufferIndex]).rotateLeft(shiftAmounts[i])
                origA = origD
                origD = origC
                origC = origB
                origB = temp
            }

            a += origA
            b += origB
            c += origC
            d += origD
        }

        return buildString(32) {
            appendLittleEndianHex(a)
            appendLittleEndianHex(b)
            appendLittleEndianHex(c)
            appendLittleEndianHex(d)
        }
    }

    private fun StringBuilder.appendLittleEndianHex(value: Int) {
        for (byteIndex in 0 until 4) {
            val b = (value ushr (byteIndex * 8)) and 0xFF
            append(HEX_CHARS[b ushr 4])
            append(HEX_CHARS[b and 0x0F])
        }
    }
}
