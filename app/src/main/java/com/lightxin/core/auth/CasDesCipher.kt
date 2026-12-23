package com.lightxin.core.auth

import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * 复刻 uaac-server/js/zhxy/des.js（Guapo 2006 DESCore）的 strEnc(data, firstKey, secondKey, thirdKey)。
 *
 * 与标准 DES 的唯一差异在 PC-1 密钥置换：Guapo 的 generateKeys 按 i=0..6, k=7..0 取 8*k+i，
 * 因此在送入标准 DES/ECB/NoPadding 前对 64-bit 密钥做一次位重排，使标准 PC-1 的输出与 Guapo 完全一致。
 */
object CasDesCipher {
    private const val FIRST_KEY = "itmp"
    private const val SECOND_KEY = "des"
    private const val THIRD_KEY = "encrypt"
    private val HEX = "0123456789ABCDEF".toCharArray()

    // 标准 FIPS 46-3 DES PC-1（0-based 比特索引）
    private val STD_PC1 = intArrayOf(
        56, 48, 40, 32, 24, 16, 8, 0,
        57, 49, 41, 33, 25, 17, 9, 1,
        58, 50, 42, 34, 26, 18, 10, 2,
        59, 51, 43, 35,
        62, 54, 46, 38, 30, 22, 14, 6,
        61, 53, 45, 37, 29, 21, 13, 5,
        60, 52, 44, 36, 28, 20, 12, 4,
        27, 19, 11, 3,
    )

    // Guapo des.js generateKeys 使用的 PC-1（0-based 比特索引）
    private val GUAPO_PC1 = IntArray(56) { pos ->
        val i = pos / 8
        val j = pos % 8
        val k = 7 - j
        8 * k + i
    }

    fun encryptPortalPassword(password: String): String =
        strEnc(password, FIRST_KEY, SECOND_KEY, THIRD_KEY)

    fun strEnc(
        data: String,
        firstKey: String,
        secondKey: String = "",
        thirdKey: String = "",
    ): String {
        if (data.isEmpty()) return ""
        val keyChain = buildList {
            if (firstKey.isNotEmpty()) addAll(toBlocks(firstKey).map(::adaptKeyForStandardDes))
            if (secondKey.isNotEmpty()) addAll(toBlocks(secondKey).map(::adaptKeyForStandardDes))
            if (thirdKey.isNotEmpty()) addAll(toBlocks(thirdKey).map(::adaptKeyForStandardDes))
        }
        val sb = StringBuilder()
        for (block in toBlocks(data)) {
            var current = block
            for (keyBlock in keyChain) {
                current = desEncryptBlock(current, keyBlock)
            }
            appendHex(sb, current)
        }
        return sb.toString()
    }

    private fun adaptKeyForStandardDes(guapoKey: ByteArray): ByteArray {
        val adapted = ByteArray(8)
        for (pos in 0 until 56) {
            val srcBit = GUAPO_PC1[pos]
            val dstBit = STD_PC1[pos]
            val bit = (guapoKey[srcBit / 8].toInt() ushr (7 - (srcBit % 8))) and 1
            if (bit != 0) {
                adapted[dstBit / 8] = (adapted[dstBit / 8].toInt() or (1 shl (7 - (dstBit % 8)))).toByte()
            }
        }
        return adapted
    }

    private fun toBlocks(text: String): List<ByteArray> {
        val result = ArrayList<ByteArray>((text.length + 3) / 4)
        var offset = 0
        while (offset < text.length) {
            val block = ByteArray(8)
            for (i in 0 until 4) {
                val idx = offset + i
                if (idx < text.length) {
                    val code = text[idx].code
                    block[i * 2] = ((code ushr 8) and 0xFF).toByte()
                    block[i * 2 + 1] = (code and 0xFF).toByte()
                }
            }
            result.add(block)
            offset += 4
        }
        return result
    }

    private fun desEncryptBlock(block: ByteArray, key: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("DES/ECB/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "DES"))
        return cipher.doFinal(block)
    }

    private fun appendHex(sb: StringBuilder, bytes: ByteArray) {
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            sb.append(HEX[v ushr 4])
            sb.append(HEX[v and 0x0F])
        }
    }
}
