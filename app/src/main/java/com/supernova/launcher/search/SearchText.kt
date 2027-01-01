package com.supernova.launcher.search

import java.text.Normalizer

// Text as every search compares it: lower case, accents left off, and the
// typographic space and apostrophe as the ones a keyboard types, so "tele"
// finds "Téléphone" and "d'accueil" finds "d’accueil". Each letter stays at
// its own place: an index into the result is one into the text.
fun String.forSearch(): String = buildString(length) {
    for (c in this@forSearch) append(searchLetter(c))
}

private fun searchLetter(c: Char): Char = when {
    c.code < FIRST_ACCENTED -> if (c == NO_BREAK_SPACE) ' ' else c.lowercaseChar()
    c.code <= LAST_ACCENTED -> withoutAccent(c.lowercaseChar())
    c == '\u2019' || c == '\u2018' -> '\''
    c == '\u202F' -> ' '
    else -> c.lowercaseChar()
}

private fun withoutAccent(c: Char): Char {
    val parts = Normalizer.normalize(c.toString(), Normalizer.Form.NFD)
    val onlyAccents = parts.drop(1).all { Character.getType(it) == Character.NON_SPACING_MARK.toInt() }
    return if (onlyAccents) parts.first() else c
}

private const val NO_BREAK_SPACE = '\u00A0'

// Latin, Greek, Cyrillic and the other alphabets whose letters carry accents.
private const val FIRST_ACCENTED = 0x00C0
private const val LAST_ACCENTED = 0x1FFF
