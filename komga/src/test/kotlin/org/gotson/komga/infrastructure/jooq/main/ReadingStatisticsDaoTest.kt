package org.gotson.komga.infrastructure.jooq.main

import org.assertj.core.api.Assertions.assertThat
import org.jooq.SQLDialect
import org.jooq.impl.DSL
import org.junit.jupiter.api.Test
import java.sql.DriverManager
import java.time.Instant

class ReadingStatisticsDaoTest {
  @Test
  fun `retries preserve one history entry and overlapping devices count once for the user`() {
    DriverManager.getConnection("jdbc:sqlite::memory:").use { connection ->
      val dsl = DSL.using(connection, SQLDialect.SQLITE)
      dsl.execute("PRAGMA foreign_keys = ON")
      dsl.execute("CREATE TABLE USER (ID TEXT PRIMARY KEY)")
      dsl.execute("INSERT INTO USER VALUES ('reader'), ('other')")
      val migration = checkNotNull(javaClass.getResource("/db/migration/sqlite/V20261129120000__reading_statistics.sql"))
      migration
        .readText()
        .split(';')
        .filter { it.isNotBlank() }
        .forEach { dsl.execute(it.trim()) }

      val started = Instant.now()
      val dao = ReadingStatisticsDao(dsl)
      assertThat(dao.open("reader", "session-a", "device-a", "book", "Book", "Agent A")).isTrue()
      assertThat(dao.open("reader", "session-a", "device-a", "book", "Book", "Agent A")).isTrue()
      assertThat(dao.open("reader", "session-a", "device-b", "book", "Book", "Agent B")).isFalse()
      assertThat(dao.open("reader", "session-b", "device-b", "book", "Book", "Agent B")).isTrue()
      assertThat(dao.signal("other", "session-a", 1, true)).isFalse()
      assertThat(dao.signal("reader", "session-a", 1, false)).isTrue()
      assertThat(dao.signal("reader", "session-a", 1, true)).isTrue()
      assertThat(dsl.fetchCount(DSL.table("READING_INTERVAL"))).isZero()

      dsl.execute("UPDATE READING_SESSION SET LAST_SIGNAL = ? WHERE SESSION_ID = 'session-a'", System.currentTimeMillis() - 30_000)
      assertThat(dao.signal("reader", "session-a", 2, true)).isTrue()
      assertThat(dao.signal("reader", "session-a", 2, true)).isTrue()
      assertThat(dsl.fetchCount(DSL.table("READING_INTERVAL"))).isEqualTo(1)
      dsl.execute("DELETE FROM READING_INTERVAL")

      dsl.execute("INSERT INTO READING_INTERVAL VALUES ('reader', 'session-a', 0, 60000), ('reader', 'session-b', 30000, 90000)")
      dao.aggregatePending()
      dao.aggregatePending()

      val totals = dao.statistics("reader", "book")
      assertThat(totals.map { it.deviceId }).containsExactly(null, "device-a", "device-b")
      assertThat(totals.map { it.openCount }).containsExactly(2L, 1L, 1L)
      assertThat(totals.map { it.readingMinutes }).containsExactly(1L, 1L, 1L)
      assertThat(totals.first().firstOpened).isAfterOrEqualTo(started.minusMillis(1))
      assertThat(dao.statistics("reader", "")).isEqualTo(totals)
      assertThat(dao.history("reader", "book", 0, 25).map { it.sessionId }).containsExactlyInAnyOrder("session-a", "session-b")
      assertThat(dao.history("other", "", 0, 25)).isEmpty()
    }
  }
}
