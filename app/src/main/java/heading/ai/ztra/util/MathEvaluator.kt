package heading.ai.ztra.util

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Pure Kotlin recursive-descent mathematical expression evaluator.
 * Safe, deterministic, offline-ready, and zero reflection/ScriptEngine usage.
 */
object MathEvaluator {

    fun evaluate(expression: String): Result<String> {
        val clean = expression.trim()
        if (clean.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter a math expression."))
        }
        return try {
            val value = Parser(clean).parse()
            if (value.isNaN() || value.isInfinite()) {
                Result.failure(ArithmeticException("Result is undefined (NaN or Infinity)."))
            } else {
                Result.success(formatResult(value))
            }
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException(e.message ?: "Invalid expression"))
        }
    }

    fun formatResult(value: Double): String {
        val bd = BigDecimal.valueOf(value).setScale(10, RoundingMode.HALF_UP).stripTrailingZeros()
        val plain = bd.toPlainString()
        return if (plain == "-0") "0" else plain
    }

    private class Parser(private val src: String) {
        private var pos = -1
        private var ch = -1

        private fun nextChar() {
            pos++
            ch = if (pos < src.length) src[pos].code else -1
        }

        private fun eat(charToEat: Int): Boolean {
            while (ch == ' '.code || ch == '\t'.code) nextChar()
            if (ch == charToEat) {
                nextChar()
                return true
            }
            return false
        }

        fun parse(): Double {
            nextChar()
            val x = parseExpression()
            while (ch == ' '.code || ch == '\t'.code) nextChar()
            if (pos < src.length) {
                throw IllegalArgumentException("Unexpected '${ch.toChar()}' at position $pos")
            }
            return x
        }

        private fun parseExpression(): Double {
            var x = parseTerm()
            while (true) {
                when {
                    eat('+'.code) -> x += parseTerm()
                    eat('-'.code) -> x -= parseTerm()
                    else -> return x
                }
            }
        }

        private fun parseTerm(): Double {
            var x = parsePower()
            while (true) {
                when {
                    eat('*'.code) || eat('×'.code) -> x *= parsePower()
                    eat('/'.code) || eat('÷'.code) -> {
                        val denom = parsePower()
                        if (denom == 0.0) throw ArithmeticException("Division by zero")
                        x /= denom
                    }
                    eat('%'.code) -> {
                        val mod = parsePower()
                        if (mod == 0.0) throw ArithmeticException("Modulo by zero")
                        x %= mod
                    }
                    else -> return x
                }
            }
        }

        private fun parsePower(): Double {
            val base = parseUnary()
            return if (eat('^'.code)) base.pow(parsePower()) else base
        }

        private fun parseUnary(): Double {
            if (eat('+'.code)) return parseUnary()
            if (eat('-'.code)) return -parseUnary()
            return parsePrimary()
        }

        private fun parsePrimary(): Double {
            val startPos = pos
            if (eat('('.code)) {
                val x = parseExpression()
                if (!eat(')'.code)) throw IllegalArgumentException("Missing closing ')'")
                return x
            }
            while (ch == ' '.code || ch == '\t'.code) nextChar()
            val tokenStart = pos
            if ((ch in '0'.code..'9'.code) || ch == '.'.code) {
                while ((ch in '0'.code..'9'.code) || ch == '.'.code) nextChar()
                return src.substring(tokenStart, pos).toDouble()
            }
            if (ch in 'a'.code..'z'.code || ch in 'A'.code..'Z'.code) {
                while (ch in 'a'.code..'z'.code || ch in 'A'.code..'Z'.code || ch in '0'.code..'9'.code) nextChar()
                val func = src.substring(tokenStart, pos).lowercase()
                return when (func) {
                    "pi" -> PI
                    "e" -> Math.E
                    else -> {
                        val arg = parsePrimary()
                        when (func) {
                            "sqrt" -> {
                                if (arg < 0.0) throw ArithmeticException("Square root of negative number")
                                sqrt(arg)
                            }
                            "abs" -> abs(arg)
                            "sin" -> sin(Math.toRadians(arg))
                            "cos" -> cos(Math.toRadians(arg))
                            "tan" -> tan(Math.toRadians(arg))
                            "log" -> {
                                if (arg <= 0.0) throw ArithmeticException("Logarithm domain error")
                                log10(arg)
                            }
                            "ln" -> {
                                if (arg <= 0.0) throw ArithmeticException("Natural log domain error")
                                ln(arg)
                            }
                            else -> throw IllegalArgumentException("Unknown symbol '$func'")
                        }
                    }
                }
            }
            throw IllegalArgumentException("Expected number at position $startPos")
        }
    }
}
