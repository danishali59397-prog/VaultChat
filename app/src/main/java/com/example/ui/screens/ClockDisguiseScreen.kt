package com.example.ui.screens

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class ClockTab(val label: String) {
  CLOCK("Clock"),
  WORLD("World"),
  STOPWATCH("Stopwatch"),
  TIMER("Timer")
}

private data class WorldCityEntry(
  val name: String,
  val zoneId: String
)

private val DefaultWorldCities = listOf(
  WorldCityEntry("Lahore", "Asia/Karachi"),
  WorldCityEntry("London", "Europe/London"),
  WorldCityEntry("Tokyo", "Asia/Tokyo")
)

private val AvailableWorldCities = listOf(
  WorldCityEntry("Lahore", "Asia/Karachi"),
  WorldCityEntry("London", "Europe/London"),
  WorldCityEntry("Tokyo", "Asia/Tokyo"),
  WorldCityEntry("Dubai", "Asia/Dubai"),
  WorldCityEntry("New York", "America/New_York"),
  WorldCityEntry("Paris", "Europe/Paris"),
  WorldCityEntry("Singapore", "Asia/Singapore"),
  WorldCityEntry("Sydney", "Australia/Sydney"),
  WorldCityEntry("Toronto", "America/Toronto"),
  WorldCityEntry("Berlin", "Europe/Berlin"),
  WorldCityEntry("Istanbul", "Europe/Istanbul"),
  WorldCityEntry("Riyadh", "Asia/Riyadh"),
  WorldCityEntry("Seoul", "Asia/Seoul"),
  WorldCityEntry("Cairo", "Africa/Cairo")
)

private val ClockBg = Color(0xFF090B0F)
private val ClockCard = Color(0xFF141820)
private val ClockCardBorder = Color(0xFF232936)
private val ClockAccent = Color(0xFFFF9F0A)
private val ClockText = Color(0xFFF3F5F8)
private val ClockMuted = Color(0xFF8C96A6)

/**
 * Genuine dark Clock utility disguise with 4 working tabs: Clock, World, Stopwatch, Timer.
 * Stealth unlocks (zero visible keypad, zero error hints):
 *  - Analog clock markers 1–9 + center hub dot (0) build an in-memory rolling buffer (12 clears, 3s idle clears).
 *  - World Clock "Search / Add City" bar triggers unlock/decoy/panic when given a 4–8 digit code and clears immediately.
 *  - Optional Biometric shortcut: long-press Stopwatch Reset (~1.8s) when biometric unlock is enabled.
 */
@Composable
fun ClockDisguiseScreen(
  panicWipeEnabled: Boolean,
  biometricEnabled: Boolean,
  canUseBiometrics: Boolean,
  onRequestBiometricUnlock: ((String) -> Unit) -> Unit,
  onSubmitSecretCode: (digits: String, onMatched: () -> Unit, onNotSecret: () -> Unit) -> Unit,
  onTriggerPanicWipe: () -> Unit,
  modifier: Modifier = Modifier
) {
  val view = LocalView.current
  val keyboardController = LocalSoftwareKeyboardController.current
  val focusManager = LocalFocusManager.current
  var activeTab by remember { mutableStateOf(ClockTab.CLOCK) }
  var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

  // Invisible rolling tap buffer for analog clock face (never displayed anywhere)
  var tapBuffer by remember { mutableStateOf("") }

  // 5-rapid-tap invisible panic wipe gesture on header title
  var headerTapCount by remember { mutableIntStateOf(0) }
  var lastHeaderTapMs by remember { mutableLongStateOf(0L) }

  // World clock state
  var savedCities by remember { mutableStateOf(DefaultWorldCities) }
  var cityQuery by remember { mutableStateOf("") }

  // Stopwatch state
  var swRunning by remember { mutableStateOf(false) }
  var swElapsedMs by remember { mutableLongStateOf(0L) }
  var swLaps by remember { mutableStateOf<List<Long>>(emptyList()) }

  // Timer state
  var timerDurationSec by remember { mutableLongStateOf(300L) }
  var timerRemainingSec by remember { mutableLongStateOf(300L) }
  var timerRunning by remember { mutableStateOf(false) }

  // Live clock tick
  LaunchedEffect(Unit) {
    while (true) {
      nowMillis = System.currentTimeMillis()
      delay(500L)
    }
  }

  // Rolling tap buffer inactivity clear (3s)
  LaunchedEffect(tapBuffer) {
    if (tapBuffer.isNotEmpty()) {
      delay(3_000L)
      tapBuffer = ""
    }
  }

  // Always wipe in-memory buffers on dispose/lock
  DisposableEffect(Unit) {
    onDispose {
      tapBuffer = ""
      cityQuery = ""
    }
  }

  // Stopwatch tick
  LaunchedEffect(swRunning) {
    if (!swRunning) return@LaunchedEffect
    var lastFrame = System.currentTimeMillis()
    while (swRunning) {
      delay(33L)
      val now = System.currentTimeMillis()
      swElapsedMs += (now - lastFrame).coerceAtLeast(0L)
      lastFrame = now
    }
  }

  // Timer tick
  LaunchedEffect(timerRunning) {
    if (!timerRunning) return@LaunchedEffect
    while (timerRunning && timerRemainingSec > 0L) {
      delay(1_000L)
      timerRemainingSec = (timerRemainingSec - 1L).coerceAtLeast(0L)
      if (timerRemainingSec == 0L) {
        timerRunning = false
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
      }
    }
  }

  fun onClockMarkerTap(marker: Int) {
    if (marker == 12) {
      tapBuffer = ""
      return
    }
    if (marker !in 0..9) return
    val next = (tapBuffer + marker.toString()).takeLast(8)
    tapBuffer = next
    if (next.length in 4..8) {
      val snapshot = next
      onSubmitSecretCode(
        snapshot,
        {
          tapBuffer = ""
          view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        },
        {
          // Silent no-op on mismatch: zero error message, zero toast, zero shake, zero popup.
        }
      )
    }
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(ClockBg)
      .testTag("clock_disguise_screen")
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .widthIn(max = 520.dp)
        .align(Alignment.Center)
    ) {
      // Minimal neutral header
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .height(52.dp)
          .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null
          ) {
            if (panicWipeEnabled) {
              val now = System.currentTimeMillis()
              headerTapCount = if (now - lastHeaderTapMs <= 900L) headerTapCount + 1 else 1
              lastHeaderTapMs = now
              if (headerTapCount >= 5) {
                headerTapCount = 0
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                onTriggerPanicWipe()
              }
            }
          }
          .padding(horizontal = 20.dp)
          .testTag("clock_disguise_header"),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = when (activeTab) {
            ClockTab.CLOCK -> "Clock"
            ClockTab.WORLD -> "World Clock"
            ClockTab.STOPWATCH -> "Stopwatch"
            ClockTab.TIMER -> "Timer"
          },
          style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
          color = ClockText
        )
      }

      // Main Tab Content
      Box(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
      ) {
        when (activeTab) {
          ClockTab.CLOCK -> AnalogClockTab(
            nowMillis = nowMillis,
            onMarkerTap = ::onClockMarkerTap
          )

          ClockTab.WORLD -> WorldClockTab(
            nowMillis = nowMillis,
            savedCities = savedCities,
            query = cityQuery,
            onQueryChange = { raw ->
              cityQuery = raw
              val trimmed = raw.trim()
              if (trimmed.length in 4..8 && trimmed.all(Char::isDigit)) {
                onSubmitSecretCode(
                  trimmed,
                  {
                    keyboardController?.hide()
                    focusManager.clearFocus(force = true)
                    cityQuery = ""
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                  },
                  {}
                )
              }
            },
            onAddCity = { city ->
              if (savedCities.none { it.name == city.name }) {
                savedCities = savedCities + city
              }
              cityQuery = ""
            },
            onRemoveCity = { city ->
              if (savedCities.size > 1) {
                savedCities = savedCities.filterNot { it.name == city.name }
              }
            }
          )

          ClockTab.STOPWATCH -> StopwatchTab(
            elapsedMs = swElapsedMs,
            isRunning = swRunning,
            laps = swLaps,
            biometricEnabled = biometricEnabled && canUseBiometrics,
            onToggleRun = { swRunning = !swRunning },
            onLap = { if (swElapsedMs > 0L) swLaps = listOf(swElapsedMs) + swLaps },
            onReset = {
              swRunning = false
              swElapsedMs = 0L
              swLaps = emptyList()
            },
            onBiometricLongPress = {
              view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
              onRequestBiometricUnlock {}
            }
          )

          ClockTab.TIMER -> TimerTab(
            durationSec = timerDurationSec,
            remainingSec = timerRemainingSec,
            isRunning = timerRunning,
            onSelectPreset = { sec ->
              timerRunning = false
              timerDurationSec = sec
              timerRemainingSec = sec
            },
            onToggleRun = {
              if (timerRemainingSec == 0L) timerRemainingSec = timerDurationSec
              timerRunning = !timerRunning
            },
            onReset = {
              timerRunning = false
              timerRemainingSec = timerDurationSec
            }
          )
        }
      }

      // Bottom Utility Tab Bar
      Surface(
        color = ClockCard,
        border = BorderStroke(0.75.dp, ClockCardBorder),
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
          horizontalArrangement = Arrangement.SpaceEvenly
        ) {
          ClockTab.entries.forEach { tab ->
            val selected = activeTab == tab
            val icon = when (tab) {
              ClockTab.CLOCK -> Icons.Rounded.Schedule
              ClockTab.WORLD -> Icons.Rounded.Public
              ClockTab.STOPWATCH -> Icons.Rounded.Timer
              ClockTab.TIMER -> Icons.Rounded.HourglassBottom
            }
            Column(
              modifier = Modifier
                .weight(1f)
                .height(52.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable { activeTab = tab }
                .testTag("clock_tab_${tab.name.lowercase()}"),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.Center
            ) {
              Icon(
                imageVector = icon,
                contentDescription = tab.label,
                tint = if (selected) ClockAccent else ClockMuted,
                modifier = Modifier.size(22.dp)
              )
              Spacer(modifier = Modifier.height(2.dp))
              Text(
                text = tab.label,
                style = MaterialTheme.typography.labelSmall.copy(
                  fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                ),
                color = if (selected) ClockAccent else ClockMuted,
                maxLines = 1
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun AnalogClockTab(
  nowMillis: Long,
  onMarkerTap: (Int) -> Unit
) {
  val cal = remember(nowMillis) {
    Calendar.getInstance().apply { timeInMillis = nowMillis }
  }
  val timeStr = remember(nowMillis / 1000L) {
    SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(nowMillis))
  }
  val dateStr = remember(nowMillis / 60_000L) {
    SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date(nowMillis))
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .padding(horizontal = 24.dp, vertical = 16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center
  ) {
    BoxWithConstraints(
      modifier = Modifier
        .fillMaxWidth()
        .widthIn(max = 310.dp)
        .aspectRatio(1f),
      contentAlignment = Alignment.Center
    ) {
      val dialSizePx = constraints.maxWidth.toFloat()
      val radiusPx = dialSizePx / 2f
      val markerRadiusPx = radiusPx * 0.77f
      val hour = cal.get(Calendar.HOUR)
      val minute = cal.get(Calendar.MINUTE)
      val second = cal.get(Calendar.SECOND)

      Canvas(modifier = Modifier.fillMaxSize()) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val r = size.minDimension / 2f

        // Dial surface and subtle ring
        drawCircle(color = ClockCard, radius = r - 4f, center = center)
        drawCircle(
          color = ClockCardBorder,
          radius = r - 4f,
          center = center,
          style = Stroke(width = 3f)
        )

        // 60 subtle minute ticks, stronger hour ticks
        for (i in 0 until 60) {
          val angleRad = (i * 6.0 - 90.0) * PI / 180.0
          val isHour = i % 5 == 0
          val outer = r * 0.94f
          val inner = if (isHour) r * 0.87f else r * 0.91f
          drawLine(
            color = if (isHour) ClockMuted.copy(alpha = 0.85f) else ClockMuted.copy(alpha = 0.32f),
            start = Offset(
              center.x + (cos(angleRad) * inner).toFloat(),
              center.y + (sin(angleRad) * inner).toFloat()
            ),
            end = Offset(
              center.x + (cos(angleRad) * outer).toFloat(),
              center.y + (sin(angleRad) * outer).toFloat()
            ),
            strokeWidth = if (isHour) 4f else 2f,
            cap = StrokeCap.Round
          )
        }

        // Hour hand
        val hourAngle = ((hour % 12) * 30.0 + minute * 0.5 - 90.0) * PI / 180.0
        drawLine(
          color = ClockText,
          start = center,
          end = Offset(
            center.x + (cos(hourAngle) * r * 0.48f).toFloat(),
            center.y + (sin(hourAngle) * r * 0.48f).toFloat()
          ),
          strokeWidth = 10f,
          cap = StrokeCap.Round
        )

        // Minute hand
        val minAngle = (minute * 6.0 + second * 0.1 - 90.0) * PI / 180.0
        drawLine(
          color = ClockText.copy(alpha = 0.9f),
          start = center,
          end = Offset(
            center.x + (cos(minAngle) * r * 0.68f).toFloat(),
            center.y + (sin(minAngle) * r * 0.68f).toFloat()
          ),
          strokeWidth = 6.5f,
          cap = StrokeCap.Round
        )

        // Second hand
        val secAngle = (second * 6.0 - 90.0) * PI / 180.0
        drawLine(
          color = ClockAccent,
          start = Offset(
            center.x - (cos(secAngle) * r * 0.14f).toFloat(),
            center.y - (sin(secAngle) * r * 0.14f).toFloat()
          ),
          end = Offset(
            center.x + (cos(secAngle) * r * 0.78f).toFloat(),
            center.y + (sin(secAngle) * r * 0.78f).toFloat()
          ),
          strokeWidth = 3f,
          cap = StrokeCap.Round
        )

        // Subtle center hub dot (acts as "0" — looks completely natural)
        drawCircle(color = ClockAccent, radius = 11f, center = center)
        drawCircle(color = ClockBg, radius = 4.5f, center = center)
      }

      // Numerals 1–12 with invisible >=44dp hit areas (no ripple, no visual flash on tap)
      for (num in 1..12) {
        val angleRad = (num * 30.0 - 90.0) * PI / 180.0
        val offsetX = (cos(angleRad) * markerRadiusPx).roundToInt()
        val offsetY = (sin(angleRad) * markerRadiusPx).roundToInt()
        Box(
          modifier = Modifier
            .offset { IntOffset(offsetX, offsetY) }
            .size(48.dp)
            .clickable(
              interactionSource = remember { MutableInteractionSource() },
              indication = null
            ) { onMarkerTap(num) }
            .testTag("clock_marker_$num"),
          contentAlignment = Alignment.Center
        ) {
          Text(
            text = num.toString(),
            style = MaterialTheme.typography.titleMedium.copy(
              fontWeight = if (num % 3 == 0) FontWeight.SemiBold else FontWeight.Normal,
              fontSize = if (num % 3 == 0) 19.sp else 16.sp
            ),
            color = if (num % 3 == 0) ClockText else ClockMuted
          )
        }
      }

      // Center hub dot hit target (digit 0) — invisible 48dp touch area
      Box(
        modifier = Modifier
          .size(48.dp)
          .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null
          ) { onMarkerTap(0) }
          .testTag("clock_marker_0")
      )
    }

    Spacer(modifier = Modifier.height(34.dp))

    Text(
      text = timeStr,
      style = MaterialTheme.typography.displayMedium.copy(
        fontWeight = FontWeight.Light,
        letterSpacing = 1.5.sp
      ),
      color = ClockText,
      textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = dateStr,
      style = MaterialTheme.typography.bodyLarge,
      color = ClockMuted,
      textAlign = TextAlign.Center
    )
  }
}

@Composable
private fun WorldClockTab(
  nowMillis: Long,
  savedCities: List<WorldCityEntry>,
  query: String,
  onQueryChange: (String) -> Unit,
  onAddCity: (WorldCityEntry) -> Unit,
  onRemoveCity: (WorldCityEntry) -> Unit
) {
  val filteredCatalog = remember(query, savedCities) {
    val q = query.trim().lowercase()
    if (q.isEmpty()) emptyList()
    else AvailableWorldCities.filter {
      it.name.lowercase().contains(q) && savedCities.none { saved -> saved.name == it.name }
    }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .padding(horizontal = 16.dp, vertical = 10.dp)
  ) {
    Surface(
      modifier = Modifier
        .fillMaxWidth()
        .height(48.dp),
      shape = RoundedCornerShape(14.dp),
      color = ClockCard,
      border = BorderStroke(1.dp, ClockCardBorder)
    ) {
      Row(
        modifier = Modifier
          .fillMaxSize()
          .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Icon(Icons.Rounded.Search, contentDescription = null, tint = ClockMuted, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(10.dp))
        Box(modifier = Modifier.weight(1f)) {
          if (query.isEmpty()) {
            Text("Search / Add city…", style = MaterialTheme.typography.bodyMedium, color = ClockMuted)
          }
          BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = ClockText),
            cursorBrush = SolidColor(ClockAccent),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("world_clock_search_input")
          )
        }
        if (query.isNotEmpty()) {
          IconButton(onClick = { onQueryChange("") }) {
            Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = ClockMuted, modifier = Modifier.size(18.dp))
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(12.dp))

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(bottom = 16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      if (filteredCatalog.isNotEmpty()) {
        items(filteredCatalog, key = { "add_${it.name}" }) { candidate ->
          Surface(
            onClick = { onAddCity(candidate) },
            shape = RoundedCornerShape(16.dp),
            color = ClockCard.copy(alpha = 0.85f),
            border = BorderStroke(1.dp, ClockAccent.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Add, contentDescription = null, tint = ClockAccent, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(10.dp))
                Text(candidate.name, style = MaterialTheme.typography.titleMedium, color = ClockText)
              }
              Text(formatCityTime(nowMillis, candidate.zoneId), color = ClockMuted, style = MaterialTheme.typography.titleMedium)
            }
          }
        }
      }

      items(savedCities, key = { it.name }) { city ->
        val localTime = remember(nowMillis / 60_000L, city.zoneId) {
          formatCityTime(nowMillis, city.zoneId)
        }
        val offsetLabel = remember(nowMillis / 3_600_000L, city.zoneId) {
          formatOffsetLabel(nowMillis, city.zoneId)
        }
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = ClockCard,
          border = BorderStroke(1.dp, ClockCardBorder),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(start = 16.dp, end = 6.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(city.name, style = MaterialTheme.typography.titleMedium, color = ClockText)
              Spacer(modifier = Modifier.height(2.dp))
              Text(offsetLabel, style = MaterialTheme.typography.bodySmall, color = ClockMuted)
            }
            Text(
              text = localTime,
              style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Light),
              color = ClockText
            )
            if (savedCities.size > 1) {
              IconButton(onClick = { onRemoveCity(city) }) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove city", tint = ClockMuted, modifier = Modifier.size(18.dp))
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun StopwatchTab(
  elapsedMs: Long,
  isRunning: Boolean,
  laps: List<Long>,
  biometricEnabled: Boolean,
  onToggleRun: () -> Unit,
  onLap: () -> Unit,
  onReset: () -> Unit,
  onBiometricLongPress: () -> Unit
) {
  val scope = rememberCoroutineScope()
  val minutes = (elapsedMs / 60_000L)
  val seconds = (elapsedMs / 1_000L) % 60L
  val centis = (elapsedMs % 1_000L) / 10L
  val formatted = String.format(Locale.US, "%02d:%02d.%02d", minutes, seconds, centis)

  Column(
    modifier = Modifier
      .fillMaxSize()
      .padding(horizontal = 24.dp, vertical = 20.dp),
    horizontalAlignment = Alignment.CenterHorizontally
  ) {
    Spacer(modifier = Modifier.height(28.dp))
    Text(
      text = formatted,
      style = MaterialTheme.typography.displayLarge.copy(
        fontSize = 54.sp,
        fontWeight = FontWeight.Light,
        letterSpacing = 1.sp
      ),
      color = ClockText
    )
    Spacer(modifier = Modifier.height(28.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
      verticalAlignment = Alignment.CenterVertically
    ) {
      // Discreet long-press biometric unlock on Reset (~1.8s) when enabled
      Surface(
        shape = CircleShape,
        color = ClockCard,
        border = BorderStroke(1.dp, ClockCardBorder),
        modifier = Modifier
          .size(72.dp)
          .clip(CircleShape)
          .pointerInput(biometricEnabled) {
            detectTapGestures(
              onPress = {
                val holdJob = if (biometricEnabled) {
                  scope.launch {
                    delay(1_850L)
                    onBiometricLongPress()
                  }
                } else null
                val released = tryAwaitRelease()
                holdJob?.cancel()
                if (released && holdJob?.isCompleted != true) {
                  onReset()
                }
              }
            )
          }
          .testTag("stopwatch_reset_button")
      ) {
        Box(contentAlignment = Alignment.Center) {
          Text("Reset", style = MaterialTheme.typography.labelLarge, color = ClockText)
        }
      }

      Surface(
        onClick = onToggleRun,
        shape = CircleShape,
        color = ClockAccent,
        modifier = Modifier
          .size(84.dp)
          .testTag("stopwatch_toggle_button")
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = if (isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = if (isRunning) "Pause" else "Start",
            tint = Color.Black,
            modifier = Modifier.size(34.dp)
          )
        }
      }

      Surface(
        onClick = onLap,
        enabled = elapsedMs > 0L,
        shape = CircleShape,
        color = ClockCard,
        border = BorderStroke(1.dp, ClockCardBorder),
        modifier = Modifier
          .size(72.dp)
          .testTag("stopwatch_lap_button")
      ) {
        Box(contentAlignment = Alignment.Center) {
          Text("Lap", style = MaterialTheme.typography.labelLarge, color = if (elapsedMs > 0L) ClockText else ClockMuted)
        }
      }
    }

    Spacer(modifier = Modifier.height(24.dp))
    if (laps.isNotEmpty()) {
      LazyColumn(
        modifier = Modifier.fillMaxWidth().weight(1f),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        itemsIndexed(laps) { index, lapMs ->
          val m = lapMs / 60_000L
          val s = (lapMs / 1_000L) % 60L
          val c = (lapMs % 1_000L) / 10L
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .background(ClockCard)
              .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Text("Lap ${laps.size - index}", color = ClockMuted, style = MaterialTheme.typography.bodyMedium)
            Text(
              String.format(Locale.US, "%02d:%02d.%02d", m, s, c),
              color = ClockText,
              style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
            )
          }
        }
      }
    }
  }
}

@Composable
private fun TimerTab(
  durationSec: Long,
  remainingSec: Long,
  isRunning: Boolean,
  onSelectPreset: (Long) -> Unit,
  onToggleRun: () -> Unit,
  onReset: () -> Unit
) {
  val progress = if (durationSec > 0L) remainingSec.toFloat() / durationSec.toFloat() else 0f
  val mins = remainingSec / 60L
  val secs = remainingSec % 60L
  val timeText = String.format(Locale.US, "%02d:%02d", mins, secs)

  Column(
    modifier = Modifier
      .fillMaxSize()
      .padding(horizontal = 24.dp, vertical = 20.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center
  ) {
    Box(
      modifier = Modifier.size(230.dp),
      contentAlignment = Alignment.Center
    ) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        drawArc(
          color = ClockCardBorder,
          startAngle = -90f,
          sweepAngle = 360f,
          useCenter = false,
          style = Stroke(width = 12f, cap = StrokeCap.Round)
        )
        drawArc(
          color = ClockAccent,
          startAngle = -90f,
          sweepAngle = 360f * progress.coerceIn(0f, 1f),
          useCenter = false,
          style = Stroke(width = 12f, cap = StrokeCap.Round)
        )
      }
      Text(
        text = timeText,
        style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Light),
        color = ClockText
      )
    }

    Spacer(modifier = Modifier.height(24.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      listOf(60L to "1m", 300L to "5m", 600L to "10m", 900L to "15m").forEach { (sec, label) ->
        val selected = durationSec == sec
        Surface(
          onClick = { onSelectPreset(sec) },
          shape = RoundedCornerShape(12.dp),
          color = if (selected) ClockAccent.copy(alpha = 0.2f) else ClockCard,
          border = BorderStroke(1.dp, if (selected) ClockAccent else ClockCardBorder),
          modifier = Modifier.weight(1f).height(48.dp)
        ) {
          Box(contentAlignment = Alignment.Center) {
            Text(label, color = if (selected) ClockAccent else ClockText, style = MaterialTheme.typography.labelLarge)
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(24.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
      Surface(
        onClick = onReset,
        shape = CircleShape,
        color = ClockCard,
        border = BorderStroke(1.dp, ClockCardBorder),
        modifier = Modifier.size(64.dp)
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(Icons.Rounded.Refresh, contentDescription = "Reset timer", tint = ClockText)
        }
      }
      Button(
        onClick = onToggleRun,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(containerColor = ClockAccent, contentColor = Color.Black),
        modifier = Modifier.height(64.dp).width(140.dp)
      ) {
        Icon(
          if (isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
          contentDescription = if (isRunning) "Pause timer" else "Start timer"
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(if (isRunning) "Pause" else "Start", style = MaterialTheme.typography.titleMedium)
      }
    }
  }
}

private fun formatCityTime(nowMillis: Long, zoneId: String): String {
  val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
  fmt.timeZone = TimeZone.getTimeZone(zoneId)
  return fmt.format(Date(nowMillis))
}

private fun formatOffsetLabel(nowMillis: Long, zoneId: String): String {
  val tz = TimeZone.getTimeZone(zoneId)
  val localTz = TimeZone.getDefault()
  val diffHrs = (tz.getOffset(nowMillis) - localTz.getOffset(nowMillis)) / 3_600_000f
  return when {
    diffHrs == 0f -> "Local time"
    diffHrs > 0f -> "Ahead ${diffHrs.toString().removeSuffix(".0")}h"
    else -> "Behind ${(-diffHrs).toString().removeSuffix(".0")}h"
  }
}
