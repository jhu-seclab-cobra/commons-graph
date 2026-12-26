package edu.jhu.cobra.commons.graph.datalog

internal enum class TokenKind { NAME, NUMBER, TEXT, PUNCTUATION, END }

internal data class Token(val kind: TokenKind, val text: String, val line: Int) {
    fun fail(message: String): Nothing = throw DatalogProgramException(message, line)
}

internal class Tokenizer(private val text: CharSequence) {
    private var offset = 0
    private var line = 1

    fun next(): Token {
        skipWhitespace()
        if (offset == text.length) return Token(TokenKind.END, "", line)
        val start = offset
        val first = text[offset++]
        if (first == '"') return readString()
        val kind = when {
            first.isLetter() || first == '_' -> {
                while (offset < text.length && isNamePart(text[offset])) offset++
                TokenKind.NAME
            }
            first.isDigit() -> {
                while (offset < text.length && text[offset].isDigit()) offset++
                TokenKind.NUMBER
            }
            else -> {
                if (offset < text.length && isPair(first, text[offset])) offset++
                TokenKind.PUNCTUATION
            }
        }
        return Token(kind, text.substring(start, offset), line)
    }

    private fun isNamePart(char: Char): Boolean = char == '_' || char.isLetterOrDigit()

    private fun isPair(first: Char, second: Char): Boolean =
        first == ':' && second == '-' || second == '=' && first in "!<>"

    private fun skipWhitespace() {
        while (offset < text.length) {
            when {
                text.startsWith("//", offset) -> {
                    while (offset < text.length && text[offset] != '\n' && text[offset] != '\r') offset++
                }
                text[offset].isWhitespace() -> readCharacter()
                else -> return
            }
        }
    }

    private fun readString(): Token {
        val opening = line
        val result = StringBuilder()
        while (offset < text.length) {
            val char = readCharacter()
            if (char == '"') return Token(TokenKind.TEXT, result.toString(), opening)
            result.append(if (char == '\\') readEscape() else char)
        }
        throw DatalogProgramException("Unclosed string", opening)
    }

    private fun readCharacter(): Char {
        val char = text[offset++]
        if (char == '\r' || char == '\n' && text.getOrNull(offset - 2) != '\r') line++
        return char
    }

    private fun readEscape(): Char = when (val char = text.getOrNull(offset++)) {
        'n' -> '\n'
        'r' -> '\r'
        't' -> '\t'
        '\\', '"' -> char
        else -> throw DatalogProgramException("Invalid escape", line)
    }
}
