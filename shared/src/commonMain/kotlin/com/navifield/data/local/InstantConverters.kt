package com.navifield.data.local

import androidx.room.TypeConverter
import kotlinx.datetime.Instant

/**
 * Room [TypeConverter] mapping nullable [Instant] timestamps to epoch milliseconds.
 */
class InstantConverters {
    @TypeConverter
    fun instantToEpochMillis(value: Instant?): Long? = value?.toEpochMilliseconds()

    @TypeConverter
    fun epochMillisToInstant(value: Long?): Instant? = value?.let { Instant.fromEpochMilliseconds(it) }
}
