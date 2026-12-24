package com.example.ui.screens

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

private enum class CalcOp(val symbol: String) {
  ADD("+"),
  SUBTRACT("−"),
  MULTIPLY("×"),
  DIVIDE("÷")
}

private val CalcBg = Color(0xFF0A0A0C)
private val CalcDigitBg = Color(0xFF1F2227)
private val CalcFuncBg = Color(0xFF3A3F47)
private val CalcOpBg = Color(0xFFFF9500)
private val CalcTextWhite = Color(0xFFF5F7FA)
private val CalcTextMuted = Color(0xFF8B93A0)

/**
 * 100% functional disguised Calculator lock screen.
 * Performs real chained arithmetic (+, −, ×, ÷, %, decimal, +/-, C, backspace, divide-by-zero "Error").
 * Entering the Vault PIN, Decoy PIN, or Panic Code followed by "=" silently unlocks or wipes
 * with zero visual hints on screen.
 */
@Composable
fun CalculatorLockScreen(
  panicWipeEnabled: Boolean,
  onSubmitSecretCode: (digits: String, onNotSecret: () -> Unit) -> Unit,
  onTriggerPanicWipe: () -> Unit,
  modifier: Modifier = Modifier
) {
  val view = LocalView.current

  var display by remember { mutableStateOf("0") }
  var expression by remember { mutableStateOf("") }
  var accumulator by remember { mutableStateOf<BigDecimal?>(null) }
  var pendingOp by remember { mutableStateOf<CalcOp?>(null) }
  var startNewEntry by remember { mutableStateOf(true) }
  var isError by remember { mutableStateOf(false) }

  // 5-rapid-tap invisible panic wipe gesture on header bar
  var headerTapCount by remember { mutableIntStateOf(0) }
  var lastHeaderTapMs by remember { mutableLongStateOf(0L) }

  fun clearAll() {
    display = "0"
    expression = ""
    accumulator = null
    pendingOp = null
    startNewEntry = true
    isError = false
  }

  fun parseCurrent(): BigDecimal? = runCatching { BigDecimal(display) }.getOrNull()

  fun formatResult(value: BigDecimal): String {
    val cleaned = value.stripTrailingZeros()
    val plain = if (cleaned.compareTo(BigDecimal.ZERO) == 0) {
      "0"
    } else if (cleaned.scale() > 10) {
      cleaned.setScale(10, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
    } else {
      cleaned.toPlainString()
    }
    return if (plain.length > 14) {
      value.round(MathContext(9, RoundingMode.HALF_UP)).stripTrailingZeros().toString()
    } else {
      plain
    }
  }

  fun compute(left: BigDecimal, right: BigDecimal, op: CalcOp): BigDecimal? {
    return when (op) {
      CalcOp.ADD -> left.add(right, MathContext.DECIMAL64)
      CalcOp.SUBTRACT -> left.subtract(right, MathContext.DECIMAL64)
      CalcOp.MULTIPLY -> left.multiply(right, MathContext.DECIMAL64)
      CalcOp.DIVIDE -> {
        if (right.compareTo(BigDecimal.ZERO) == 0) null
        else left.divide(right, 12, RoundingMode.HALF_UP).stripTrailingZeros()
      }
    }
  }

  fun onDigit(d: String) {
    if (isError) clearAll()
    if (startNewEntry || display == "0") {
      display = d
      startNewEntry = false
    } else if (display.replace("-", "").replace(".", "").length < 12) {
      display += d
    }
  }

  fun onDecimal() {
    if (isError) clearAll()
    if (startNewEntry) {
      display = "0."
      startNewEntry = false
    } else if (!display.contains(".")) {
      display += "."
    }
  }

  fun onBackspace() {
    if (isError) {
      clearAll()
      return
    }
    if (startNewEntry) return
    val next = display.dropLast(1)
    display = if (next.isEmpty() || next == "-") "0" else next
    if (display == "0") startNewEntry = true
  }

  fun onToggleSign() {
    if (isError || display == "0") return
    display = if (display.startsWith("-")) display.removePrefix("-") else "-$display"
  }

  fun onPercent() {
    if (isError) return
    val current = parseCurrent() ?: return
    val pct = current.divide(BigDecimal(100), 12, RoundingMode.HALF_UP)
    display = formatResult(pct)
    startNewEntry = true
  }

  fun onOperator(op: CalcOp) {
    if (isError) clearAll()
    val current = parseCurrent() ?: return
    val left = accumulator
    val activeOp = pendingOp
    if (left != null && activeOp != null && !startNewEntry) {
      val result = compute(left, current, activeOp)
      if (result == null) {
        display = "Error"
        expression = ""
        accumulator = null
        pendingOp = null
        startNewEntry = true
        isError = true
        return
      }
      accumulator = result
      display = formatResult(result)
      expression = "${formatResult(result)} ${op.symbol}"
    } else {
      accumulator = current
      expression = "${formatResult(current)} ${op.symbol}"
    }
    pendingOp = op
    startNewEntry = true
  }

  fun evaluateArithmetic() {
    val left = accumulator ?: return
    val op = pendingOp ?: return
    val right = parseCurrent() ?: return
    val result = compute(left, right, op)
    if (result == null) {
      display = "Error"
      expression = "${formatResult(left)} ${op.symbol} ${formatResult(right)}"
      accumulator = null
      pendingOp = null
      startNewEntry = true
      isError = true
    } else {
      expression = "${formatResult(left)} ${op.symbol} ${formatResult(right)} ="
      display = formatResult(result)
      accumulator = null
      pendingOp = null
      startNewEntry = true
    }
  }

  fun onEquals() {
    if (isError) {
      clearAll()
      return
    }
    val candidate = display.trim()
    // Check secret PIN/Decoy/Panic code when no pending arithmetic operator is active
    if (pendingOp == null && candidate.length in 4..8 && candidate.all(Char::isDigit)) {
      onSubmitSecretCode(candidate) {
        evaluateArithmetic()
        startNewEntry = true
      }
    } else {
      evaluateArithmetic()
    }
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(CalcBg)
      .testTag("calculator_lock_screen")
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .widthIn(max = 460.dp)
        .align(Alignment.Center)
        .padding(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.SpaceBetween
    ) {
      // Neutral minimal header (supports invisible 5-rapid-tap panic wipe when armed)
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .height(48.dp)
          .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null
          ) {
            if (panicWipeEnabled) {
              val now = System.currentTimeMillis()
              if (now - lastHeaderTapMs <= 900L) {
                headerTapCount += 1
              } else {
                headerTapCount = 1
              }
              lastHeaderTapMs = now
              if (headerTapCount >= 5) {
                headerTapCount = 0
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                onTriggerPanicWipe()
              }
            }
          }
          .padding(horizontal = 8.dp)
          .testTag("calculator_header"),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = "Calculator",
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
          color = CalcTextMuted
        )
      }

      // Display Area
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f)
          .padding(horizontal = 12.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.Bottom
      ) {
        Text(
          text = expression.ifEmpty { " " },
          style = MaterialTheme.typography.titleLarge.copy(
            fontSize = 22.sp,
            fontWeight = FontWeight.Normal
          ),
          color = CalcTextMuted,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          textAlign = TextAlign.End
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = display,
          style = MaterialTheme.typography.displayLarge.copy(
            fontSize = when {
              display.length > 10 -> 42.sp
              display.length > 7 -> 54.sp
              else -> 68.sp
            },
            fontWeight = FontWeight.Light
          ),
          color = CalcTextWhite,
          maxLines = 1,
          textAlign = TextAlign.End,
          modifier = Modifier.testTag("calculator_display")
        )
      }

      // Keypad Grid
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          CalcButton("C", CalcFuncBg, CalcTextWhite, Modifier.weight(1f).testTag("calc_clear")) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            clearAll()
          }
          CalcButton("±", CalcFuncBg, CalcTextWhite, Modifier.weight(1f).testTag("calc_sign")) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            onToggleSign()
          }
          CalcButton("%", CalcFuncBg, CalcTextWhite, Modifier.weight(1f).testTag("calc_percent")) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            onPercent()
          }
          CalcButton("÷", if (pendingOp == CalcOp.DIVIDE && startNewEntry) CalcTextWhite else CalcOpBg,
            if (pendingOp == CalcOp.DIVIDE && startNewEntry) CalcOpBg else CalcTextWhite,
            Modifier.weight(1f).testTag("calc_div")
          ) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            onOperator(CalcOp.DIVIDE)
          }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          CalcButton("7", CalcDigitBg, CalcTextWhite, Modifier.weight(1f).testTag("calc_7")) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); onDigit("7")
          }
          CalcButton("8", CalcDigitBg, CalcTextWhite, Modifier.weight(1f).testTag("calc_8")) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); onDigit("8")
          }
          CalcButton("9", CalcDigitBg, CalcTextWhite, Modifier.weight(1f).testTag("calc_9")) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); onDigit("9")
          }
          CalcButton("×", if (pendingOp == CalcOp.MULTIPLY && startNewEntry) CalcTextWhite else CalcOpBg,
            if (pendingOp == CalcOp.MULTIPLY && startNewEntry) CalcOpBg else CalcTextWhite,
            Modifier.weight(1f).testTag("calc_mul")
          ) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            onOperator(CalcOp.MULTIPLY)
          }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          CalcButton("4", CalcDigitBg, CalcTextWhite, Modifier.weight(1f).testTag("calc_4")) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); onDigit("4")
          }
          CalcButton("5", CalcDigitBg, CalcTextWhite, Modifier.weight(1f).testTag("calc_5")) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); onDigit("5")
          }
          CalcButton("6", CalcDigitBg, CalcTextWhite, Modifier.weight(1f).testTag("calc_6")) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); onDigit("6")
          }
          CalcButton("−", if (pendingOp == CalcOp.SUBTRACT && startNewEntry) CalcTextWhite else CalcOpBg,
            if (pendingOp == CalcOp.SUBTRACT && startNewEntry) CalcOpBg else CalcTextWhite,
            Modifier.weight(1f).testTag("calc_sub")
          ) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            onOperator(CalcOp.SUBTRACT)
          }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          CalcButton("1", CalcDigitBg, CalcTextWhite, Modifier.weight(1f).testTag("calc_1")) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); onDigit("1")
          }
          CalcButton("2", CalcDigitBg, CalcTextWhite, Modifier.weight(1f).testTag("calc_2")) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); onDigit("2")
          }
          CalcButton("3", CalcDigitBg, CalcTextWhite, Modifier.weight(1f).testTag("calc_3")) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); onDigit("3")
          }
          CalcButton("+", if (pendingOp == CalcOp.ADD && startNewEntry) CalcTextWhite else CalcOpBg,
            if (pendingOp == CalcOp.ADD && startNewEntry) CalcOpBg else CalcTextWhite,
            Modifier.weight(1f).testTag("calc_add")
          ) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            onOperator(CalcOp.ADD)
          }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          CalcButton("0", CalcDigitBg, CalcTextWhite, Modifier.weight(1f).testTag("calc_0")) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); onDigit("0")
          }
          CalcButton(".", CalcDigitBg, CalcTextWhite, Modifier.weight(1f).testTag("calc_dot")) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); onDecimal()
          }
          Surface(
            shape = CircleShape,
            color = CalcDigitBg,
            modifier = Modifier
              .weight(1f)
              .aspectRatio(1f)
              .clip(CircleShape)
              .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true, color = CalcTextWhite),
                onClick = {
                  view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                  onBackspace()
                }
              )
              .testTag("calc_backspace")
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.Backspace,
                contentDescription = "Backspace",
                tint = CalcTextWhite,
                modifier = Modifier.size(26.dp)
              )
            }
          }
          CalcButton("=", CalcOpBg, CalcTextWhite, Modifier.weight(1f).testTag("calc_equals")) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            onEquals()
          }
        }
      }
    }
  }
}

@Composable
private fun CalcButton(
  label: String,
  bgColor: Color,
  textColor: Color,
  modifier: Modifier = Modifier,
  onClick: () -> Unit
) {
  Surface(
    shape = CircleShape,
    color = bgColor,
    modifier = modifier
      .aspectRatio(1f)
      .clip(CircleShape)
      .clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = ripple(bounded = true, color = Color.White),
        onClick = onClick
      )
  ) {
    Box(contentAlignment = Alignment.Center) {
      Text(
        text = label,
        style = MaterialTheme.typography.headlineMedium.copy(
          fontSize = 28.sp,
          fontWeight = FontWeight.Normal
        ),
        color = textColor
      )
    }
  }
}
