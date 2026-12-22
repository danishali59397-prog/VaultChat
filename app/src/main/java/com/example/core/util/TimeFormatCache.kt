package com.example.core.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Thread-safe cached SimpleDateFormat helpers so LazyColumn bubbles, inbox rows,
 * and clock labels never allocate a new formatter per recomposition/frame.
 */
object TimeFormatCache {
  private val shortTime = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat =
      SimpleDateFormat("HH:mm", Locale.getDefault())
  }

  private val shortTimeWithSeconds = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat =
      SimpleDateFormat("HH:mm:ss", Locale.getDefault())
  }

  private val monthDayTime = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat =
      SimpleDateFormat("MMM d · HH:mm", Locale.getDefault())
  }

  private val dayMonthTime = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat =
      SimpleDateFormat("d MMM · HH:mm", Locale.getDefault())
  }

  private val fullDate = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat =
      SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
  }

  fun formatShortTime(timestampMs: Long): String =
    shortTime.get()?.format(Date(timestampMs)).orEmpty()

  fun formatTimeWithSeconds(timestampMs: Long): String =
    shortTimeWithSeconds.get()?.format(Date(timestampMs)).orEmpty()

  fun formatMonthDayTime(timestampMs: Long): String =
    monthDayTime.get()?.format(Date(timestampMs)).orEmpty()

  fun formatDayMonthTime(timestampMs: Long): String =
    dayMonthTime.get()?.format(Date(timestampMs)).orEmpty()

  fun formatFullDate(timestampMs: Long): String =
    fullDate.get()?.format(Date(timestampMs)).orEmpty()
}
