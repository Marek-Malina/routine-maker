package sk.routinemaker.data.db

import androidx.room.TypeConverter
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

class Converters {
    @TypeConverter
    fun instantToLong(value: Instant?): Long? = value?.toEpochMilli()

    @TypeConverter
    fun longToInstant(value: Long?): Instant? = value?.let { Instant.ofEpochMilli(it) }

    @TypeConverter
    fun localDateToString(value: LocalDate?): String? = value?.toString()

    @TypeConverter
    fun stringToLocalDate(value: String?): LocalDate? = value?.let { LocalDate.parse(it) }

    @TypeConverter
    fun localTimeToInt(value: LocalTime?): Int? = value?.let { it.hour * 60 + it.minute }

    @TypeConverter
    fun intToLocalTime(value: Int?): LocalTime? = value?.let { LocalTime.of(it / 60, it % 60) }

    /** Po = bit 0 … Ne = bit 6. */
    @TypeConverter
    fun daysToMask(value: Set<DayOfWeek>): Int =
        value.fold(0) { mask, day -> mask or (1 shl (day.value - 1)) }

    @TypeConverter
    fun maskToDays(mask: Int): Set<DayOfWeek> =
        DayOfWeek.entries.filter { mask and (1 shl (it.value - 1)) != 0 }.toSet()
}
