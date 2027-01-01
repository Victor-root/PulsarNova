package com.supernova.launcher.search

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CalculatorTest {

    private fun display(input: String): String? = Calculator.evaluate(input)?.display

    @Test
    fun arithmeticWithPrecedence() {
        assertEquals("= 42", display("5*8+2"))
        assertEquals("= 26", display("2+8*3"))
        assertEquals("= 30", display("(2+8)*3"))
        assertEquals("= 7", display("15 % 8"))
        assertEquals("= 2.5", display("5/2"))
    }

    @Test
    fun resultsAreWrittenWithTheLanguagesDecimalMark() {
        assertEquals("= 2,5", Calculator.evaluate("5/2", ',')?.display)
        assertEquals("10 km = 6,214 mi", Calculator.evaluate("10 km to mi", ',')?.display)
        assertEquals("= 42", Calculator.evaluate("21*2", ',')?.display)
    }

    @Test
    fun powerIsRightAssociative() {
        // 2^(3^2) = 512, not (2^3)^2 = 64.
        assertEquals("= 512", display("2^3^2"))
    }

    @Test
    fun unaryMinus() {
        assertEquals("= -6", display("-2*3"))
        assertEquals("= 1", display("-2+3"))
        assertEquals("= 10", display("5--5"))
        assertEquals("= -4", display("(-2)*2"))
    }

    @Test
    fun unicodeOperatorsAndThousandsSeparators() {
        assertEquals("= 42", display("84 ÷ 2"))
        assertEquals("= 42", display("21 × 2"))
        assertEquals("= 2000", display("1,000*2"))
    }

    @Test
    fun aCommaIsADecimalPointUnlessItGroupsThousands() {
        assertEquals("= 2.5", display("1,5+1"))
        assertEquals("= 6.28", display("3,14*2"))
        assertEquals("1.5 km = 1500 m", display("1,5 km to m"))
        // India's grouping: pairs after the first thousand.
        assertEquals("= 25000", display("1,00,000/4"))
        assertEquals("= 24691356", display("12,345,678*2"))
        // Both marks: the later one is the decimal point.
        assertEquals("= 1235", display("1,234.5+0.5"))
        assertEquals("= 1235", display("1.234,5+0,5"))
    }

    @Test
    fun aCommaThatReadsNeitherWayIsNoResult() {
        assertNull(display("1,2,3+1"))
        assertNull(display("5,+1"))
        assertNull(display("1,5,+1"))
    }

    @Test
    fun bareNumbersAndJunkAreNotResults() {
        assertNull(display("5"))
        assertNull(display("chrome"))
        assertNull(display("5*"))
        assertNull(display("(5+2"))
        assertNull(display("5..2+1"))
        assertNull(display(""))
    }

    @Test
    fun divisionByZeroIsRejected() {
        assertNull(display("5/0"))
    }

    @Test
    fun lengthConversion() {
        assertEquals("12 km = 7.456 mi", display("12 km to mi"))
        assertEquals("1 m = 100 cm", display("m to cm"))
    }

    @Test
    fun temperatureConversion() {
        assertEquals("100 °F = 37.78 °C", display("100 f to c"))
        assertEquals("0 °C = 32 °F", display("0 c in f"))
    }

    @Test
    fun dataAndMassConversion() {
        assertEquals("2 GB = 2048 MB", display("2 gb to mb"))
        assertEquals("1 kg = 2.205 lb", display("1 kg to lb"))
    }

    @Test
    fun anAmountAloneTurnsIntoTheOtherSystem() {
        assertEquals("5 km = 3.107 mi", display("5 km"))
        assertEquals("10 kg = 22.05 lb", display("10kg"))
        assertEquals("-40 °F = -40 °C", display("-40 f"))
        assertEquals("33 cl = 11.16 fl oz", display("33 cl"))
        assertNull(display("km"))
        assertNull(display("2 h"))
    }

    @Test
    fun unitsByTheirNamesInOtherLanguages() {
        assertEquals("5 km = 3.107 mi", display("5 kilomètres en miles"))
        assertEquals("6 ft = 1.829 m", display("6 pieds en mètres"))
        assertEquals("90 km/h = 55.92 mph", display("90 km/h en mph"))
        assertEquals("1.5 h = 90 min", display("1,5 heure en minutes"))
        assertEquals("1 TB = 1024 GB", display("1 to en go"))
    }

    @Test
    fun crossCategoryConversionIsRejected() {
        assertNull(display("5 kg to km"))
        assertNull(display("5 xyz to m"))
    }
}
