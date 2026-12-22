package com.supernova.launcher.search

import com.supernova.launcher.search.Measure.Kind
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10

// A unit: `toBase` of its kind's base unit, and the unit an amount given
// alone is turned into, the other system's of about its size.
private class Measure(val symbol: String, val kind: Kind, val toBase: Double, val counterpart: String? = null) {
    enum class Kind { LENGTH, MASS, VOLUME, SPEED, DATA, TIME, TEMPERATURE }
}

// Unit conversions typed in the search window: "12 km to mi", "20 °C en f",
// or an amount alone, "5 km". Units are named by their symbol or their name
// in any of the launcher's Latin languages, accents or not.
internal object UnitConverter {

    // `text` is lowercase, its numbers already with a plain point. Null for
    // anything that isn't a conversion.
    fun convert(text: String): String? {
        val (number, fromName, toName) = PATTERN.matchEntire(plain(text))?.destructured ?: return null
        val from = UNITS[fromName]
        val alone = toName.isEmpty() && number.isNotEmpty()
        val to = UNITS[if (alone) from?.counterpart else toName]
        val amount = number.toDoubleOrNull() ?: 1.0
        return if (from == null || to == null || from.kind != to.kind) {
            null
        } else {
            val result = rounded(turned(amount, from, to), DIGITS)
            "${rounded(amount, MAX_DIGITS)} ${from.symbol} = $result ${to.symbol}"
        }
    }

    private fun turned(amount: Double, from: Measure, to: Measure): Double =
        if (from.kind == Kind.TEMPERATURE) fromKelvin(toKelvin(amount, from), to) else amount * from.toBase / to.toBase

    private fun toKelvin(value: Double, unit: Measure): Double =
        (value + if (unit.symbol == FAHRENHEIT) FAHRENHEIT_ZERO else 0.0) * unit.toBase +
            if (unit.symbol == CELSIUS) CELSIUS_ZERO else 0.0

    private fun fromKelvin(kelvin: Double, unit: Measure): Double =
        (kelvin - if (unit.symbol == CELSIUS) CELSIUS_ZERO else 0.0) / unit.toBase -
            if (unit.symbol == FAHRENHEIT) FAHRENHEIT_ZERO else 0.0

    // To that many digits in all, one decimal at least; whole numbers whole.
    private fun rounded(value: Double, digits: Int): String {
        if (value == 0.0) return "0"
        val before = floor(log10(abs(value))).toInt() + 1
        val decimals = (digits - before).coerceIn(1, MAX_DECIMALS)
        return String.format(Locale.ROOT, "%.${decimals}f", value).trimEnd('0').trimEnd('.')
    }

    private fun plain(text: String): String =
        Normalizer.normalize(text.trim(), Normalizer.Form.NFD).replace(ACCENTS, "").replace("ß", "ss")

    private const val CELSIUS = "°C"
    private const val FAHRENHEIT = "°F"
    private const val CELSIUS_ZERO = 273.15
    private const val FAHRENHEIT_ZERO = 459.67
    private const val DIGITS = 4
    private const val MAX_DIGITS = 12
    private const val MAX_DECIMALS = 10
    private val ACCENTS = Regex("""\p{Mn}+""")
    private const val UNIT = """°?[a-z][a-z/]*"""
    private const val INTO = """(?:\b(?:to|in|as|en|vers|nach|em|a)\b|=|→)"""
    private val PATTERN = Regex("""(-?\d*\.?\d*)\s*($UNIT)(?:\s*$INTO\s*($UNIT))?""")

    // Symbol, kind, size, counterpart, then the names it goes by.
    private const val TABLE = """
        mm|LENGTH|0.001|in|mm millimeter millimeters millimetre millimetres milimetro milimetros millimetro millimetri
        cm|LENGTH|0.01|in|cm centimeter centimeters centimetre centimetres zentimeter centimetro centimetros centimetri
        m|LENGTH|1|ft|m meter meters metre metres metro metros metri
        km|LENGTH|1000|mi|km kms kilometer kilometers kilometre kilometres kilometro kilometros chilometro chilometri
        in|LENGTH|0.0254|cm|in inch inches pouce pouces zoll pulgada pulgadas pollice pollici polegada polegadas
        ft|LENGTH|0.3048|m|ft foot feet pied pieds fuss pie pies piede piedi pe pes
        yd|LENGTH|0.9144|m|yd yard yards
        mi|LENGTH|1609.344|km|mi mile miles meile meilen milla millas miglio miglia milha milhas
        mg|MASS|0.000001||mg milligram milligrams milligramme milligrammes milligramm
        g|MASS|0.001|oz|g gram grams gramme grammes gramm gramo gramos grammo grammi grama gramas
        kg|MASS|1|lb|kg kgs kilo kilos kilogram kilograms kilogramme kilogrammes kilogramm kilogramo kilogramos
        t|MASS|1000||t ton tons tonne tonnes tonelada toneladas tonnellata tonnellate
        oz|MASS|0.028349523125|g|oz ounce ounces once onces unze unzen onza onzas oncia onca oncas
        lb|MASS|0.45359237|kg|lb lbs pound pounds livre livres pfund libra libras libbra libbre
        ml|VOLUME|0.001|fl oz|ml milliliter milliliters millilitre millilitres mililitro mililitros
        cl|VOLUME|0.01|fl oz|cl centiliter centiliters centilitre centilitres centilitro centilitros
        L|VOLUME|1|gal|l liter liters litre litres litro litros litri
        fl oz|VOLUME|0.0295735295625|ml|floz
        gal|VOLUME|3.785411784|L|gal gallon gallons galon galons galones gallone galloni
        km/h|SPEED|0.2777777777777778|mph|km/h kmh kph
        mph|SPEED|0.44704|km/h|mph mi/h
        m/s|SPEED|1|km/h|m/s
        kn|SPEED|0.5144444444444445|km/h|kn knot knots noeud noeuds knoten nudo nudos nodo nodi
        B|DATA|1||b byte bytes octet octets
        KB|DATA|1024||kb ko kilobyte kilobytes kilooctet kilooctets
        MB|DATA|1048576||mb mo megabyte megabytes megaoctet megaoctets
        GB|DATA|1073741824||gb go gigabyte gigabytes gigaoctet gigaoctets
        TB|DATA|1099511627776||tb to terabyte terabytes teraoctet teraoctets
        ms|TIME|0.001||ms
        s|TIME|1||s sec secs second seconds seconde secondes sekunde sekunden segundo segundos secondo secondi
        min|TIME|60||min mins minute minutes minuten minuto minutos minuti
        h|TIME|3600||h hr hrs hour hours heure heures stunde stunden hora horas ora ore
        d|TIME|86400||d day days j jour jours tag tage dia dias giorno giorni
        wk|TIME|604800||wk week weeks semaine semaines woche wochen semana semanas settimana settimane
        °C|TEMPERATURE|1|f|c °c celsius
        °F|TEMPERATURE|0.5555555555555556|c|f °f fahrenheit
        K|TEMPERATURE|1||k kelvin
    """

    private val UNITS: Map<String, Measure> = buildMap {
        TABLE.trim().lines().forEach { line ->
            val (symbol, kind, size) = line.trim().split('|')
            val (counterpart, names) = line.trim().split('|').takeLast(2)
            val unit = Measure(symbol, Kind.valueOf(kind), size.toDouble(), key(counterpart))
            names.split(' ').forEach { put(it, unit) }
        }
    }

    // A counterpart as the names list it.
    private fun key(symbol: String): String? = symbol.lowercase().replace(" ", "").ifEmpty { null }
}
