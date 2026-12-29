package org.gotson.komga.domain.persistence

interface BookReadingTimeRepository {
  fun totalSeconds(bookId: String, userId: String): Long

  fun record(bookId: String, userId: String, start: Long, end: Long)
}
