package bbs.binmt.cc

// The challenge script decodes its table with this lower-then-upper alphabet, not RFC 4648.
private const val WAF_BASE64 =
    "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789+/"

/** Table the site's WAF uses to shuffle the challenge argument before XOR. */
private val WAF_ORDER =
    intArrayOf(
        0xf, 0x23, 0x1d, 0x18, 0x21, 0x10, 0x1, 0x26, 0xa, 0x9, 0x13, 0x1f, 0x28, 0x1b,
        0x16, 0x17, 0x19, 0xd, 0x6, 0xb, 0x27, 0x12, 0x14, 0x8, 0xe, 0x15, 0x20, 0x1a,
        0x2, 0x1e, 0x7, 0x4, 0x11, 0x5, 0x3, 0x1c, 0x22, 0x25, 0xc, 0x24,
    )

private fun wafBytes(value: String): ByteArray {
    val output = java.io.ByteArrayOutputStream()
    var buffer = 0
    var bits = 0
    for (character in value) {
        if (character == '=') break
        val index = WAF_BASE64.indexOf(character)
        if (index < 0) continue
        buffer = (buffer shl 6) or index
        bits += 6
        if (bits >= 8) {
            bits -= 8
            output.write((buffer shr bits) and 0xFF)
        }
    }
    return output.toByteArray()
}

private fun wafKey(script: String): String? {
    val table =
        Regex("var N=\\[(.*?)\\];", RegexOption.DOT_MATCHES_ALL)
            .find(script)
            ?.groupValues
            ?.get(1) ?: return null
    return Regex("'([^']*)'")
        .findAll(table)
        .mapNotNull {
            val text = String(wafBytes(it.groupValues[1]), Charsets.ISO_8859_1)
            text.takeIf { value -> value.length == 40 && value.all { ch -> ch in '0'..'9' } }
        }
        .firstOrNull()
}

/**
 * The forum CDN answers first-time visitors with a small JavaScript page instead of the real one.
 * Native requests cannot run that script, so they solve the same cookie here. Returns the
 * `acw_sc__v2` value for a challenge page and null for a page that already holds real content.
 */
fun solveWafChallenge(source: String): String? {
    val argument =
        Regex("arg1='([0-9A-Fa-f]+)'").find(source)?.groupValues?.get(1) ?: return null
    val key = wafKey(source) ?: return null
    if (argument.length != WAF_ORDER.size) return null
    val ordered = CharArray(argument.length)
    WAF_ORDER.forEachIndexed { index, position ->
        if (position - 1 in argument.indices) ordered[index] = argument[position - 1]
    }
    val builder = StringBuilder()
    var offset = 0
    while (offset + 1 < ordered.size && offset + 1 < key.length) {
        val left = String(ordered, offset, 2).toIntOrNull(16) ?: return null
        val right = key.substring(offset, offset + 2).toIntOrNull(16) ?: return null
        builder.append(((left xor right) and 0xFF).toString(16).padStart(2, '0'))
        offset += 2
    }
    return builder.toString().takeIf { it.length == 40 }
}
