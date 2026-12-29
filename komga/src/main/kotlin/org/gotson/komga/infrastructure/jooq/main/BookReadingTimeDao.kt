package org.gotson.komga.infrastructure.jooq.main

import org.gotson.komga.domain.persistence.BookReadingTimeRepository
import org.gotson.komga.infrastructure.jooq.SplitDslDaoBase
import org.gotson.komga.jooq.main.Tables.BOOK_READING_TIME
import org.jooq.DSLContext
import org.jooq.impl.DSL
import org.jooq.impl.SQLDataType
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional

@Component
class BookReadingTimeDao(
  dslRW: DSLContext,
  @Qualifier("dslContextRO") dslRO: DSLContext,
) : SplitDslDaoBase(dslRW, dslRO),
  BookReadingTimeRepository {
  private val reading = BOOK_READING_TIME

  override fun totalSeconds(bookId: String, userId: String): Long =
    dslRO.select(reading.SECOND_MASK)
      .from(reading)
      .where(reading.BOOK_ID.eq(bookId).and(reading.USER_ID.eq(userId)))
      .fetchLazy()
      .use { records -> records.sumOf { java.lang.Long.bitCount(it.value1()!!).toLong() } }

  @Transactional
  override fun record(bookId: String, userId: String, start: Long, end: Long) {
    // Each bit represents a second of one UTC minute. Unioning bits makes retries and overlapping tabs idempotent.
    var second = start
    while (second < end) {
      val minute = second - second % 60
      val limit = minOf(end, minute + 60)
      val mask = ((1L shl (limit - second).toInt()) - 1) shl (second - minute).toInt()
      dslRW.insertInto(reading, reading.BOOK_ID, reading.USER_ID, reading.MINUTE_START, reading.SECOND_MASK)
        .values(bookId, userId, minute, mask)
        .onConflict(reading.BOOK_ID, reading.USER_ID, reading.MINUTE_START)
        .doUpdate()
        .set(reading.SECOND_MASK, DSL.field("{0} | {1}", SQLDataType.BIGINT, reading.SECOND_MASK, DSL.`val`(mask)))
        .execute()
      second = limit
    }
  }
}
