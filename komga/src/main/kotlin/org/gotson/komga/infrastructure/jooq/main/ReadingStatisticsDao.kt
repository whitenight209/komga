package org.gotson.komga.infrastructure.jooq.main

import org.jooq.DSLContext
import org.springframework.stereotype.Repository
import java.time.Instant
import kotlin.math.max

@Repository
class ReadingStatisticsDao(
  private val dsl: DSLContext,
) {
  fun open(
    userId: String,
    sessionId: String,
    deviceId: String,
    bookId: String,
    bookTitle: String,
    userAgent: String,
  ): Boolean =
    dsl.transactionResult { configuration ->
      val tx = configuration.dsl()
      val existing = tx.fetchOne("SELECT DEVICE_ID, BOOK_ID FROM READING_SESSION WHERE USER_ID = ? AND SESSION_ID = ?", userId, sessionId)
      if (existing != null) {
        return@transactionResult existing.get("DEVICE_ID", String::class.java) == deviceId &&
          existing.get("BOOK_ID", String::class.java) == bookId
      }

      tx.execute(
        """
        INSERT INTO READING_DEVICE (USER_ID, DEVICE_ID, USER_AGENT) VALUES (?, ?, ?)
        ON CONFLICT (USER_ID, DEVICE_ID) DO UPDATE SET USER_AGENT = excluded.USER_AGENT
        """.trimIndent(),
        userId,
        deviceId,
        userAgent,
      )
      val now = System.currentTimeMillis()
      tx.execute(
        "INSERT INTO READING_SESSION (USER_ID, SESSION_ID, DEVICE_ID, BOOK_ID, BOOK_TITLE, OPENED_AT, LAST_SIGNAL) VALUES (?, ?, ?, ?, ?, ?, ?)",
        userId,
        sessionId,
        deviceId,
        bookId,
        bookTitle,
        now,
        now,
      )
      markPending(tx, userId, bookId)
      true
    }

  // SQLite INTEGER columns are read as 32-bit integers by jOOQ plain SQL queries.
  fun signal(
    userId: String,
    sessionId: String,
    sequence: Long,
    continuous: Boolean,
  ): Boolean =
    dsl.transactionResult { configuration ->
      val tx = configuration.dsl()
      val session =
        tx.fetchOne(
          """
          SELECT BOOK_ID, CAST(LAST_SIGNAL AS TEXT) AS LAST_SIGNAL, CAST(LAST_SEQUENCE AS TEXT) AS LAST_SEQUENCE
          FROM READING_SESSION WHERE USER_ID = ? AND SESSION_ID = ?
          """.trimIndent(),
          userId,
          sessionId,
        ) ?: return@transactionResult false
      val previousSequence = session.get("LAST_SEQUENCE", Long::class.java)
      if (sequence <= previousSequence) return@transactionResult true

      val previous = session.get("LAST_SIGNAL", Long::class.java)
      val now = System.currentTimeMillis()
      val elapsed = now - previous
      if (continuous && sequence == previousSequence + 1 && elapsed in 1..45_000) {
        val start = max(previous, now - 31_000)
        val merged =
          tx.execute(
            "UPDATE READING_INTERVAL SET ENDED_AT = ? WHERE USER_ID = ? AND SESSION_ID = ? AND ENDED_AT = ?",
            now,
            userId,
            sessionId,
            start,
          )
        if (merged == 0) {
          tx.execute(
            "INSERT INTO READING_INTERVAL (USER_ID, SESSION_ID, STARTED_AT, ENDED_AT) VALUES (?, ?, ?, ?)",
            userId,
            sessionId,
            start,
            now,
          )
        }
        markPending(tx, userId, session.get("BOOK_ID", String::class.java))
      }
      tx.execute(
        "UPDATE READING_SESSION SET LAST_SIGNAL = ?, LAST_SEQUENCE = ? WHERE USER_ID = ? AND SESSION_ID = ?",
        now,
        sequence,
        userId,
        sessionId,
      )
      true
    }

  private fun markPending(
    tx: DSLContext,
    userId: String,
    bookId: String,
  ) {
    tx.execute("INSERT OR IGNORE INTO READING_STATISTICS_PENDING (USER_ID, BOOK_ID) VALUES (?, ?), (?, '')", userId, bookId, userId)
  }

  fun aggregatePending() {
    val pending = dsl.fetch("SELECT USER_ID, BOOK_ID FROM READING_STATISTICS_PENDING ORDER BY ROWID LIMIT 100")
    pending.forEach { key ->
      val userId = key.get("USER_ID", String::class.java)
      val bookId = key.get("BOOK_ID", String::class.java)
      dsl.transaction { configuration ->
        val tx = configuration.dsl()
        tx.execute("DELETE FROM READING_STATISTICS WHERE USER_ID = ? AND BOOK_ID = ?", userId, bookId)
        tx.execute(
          """
          INSERT INTO READING_STATISTICS (USER_ID, BOOK_ID, DEVICE_ID, OPEN_COUNT, FIRST_OPENED, LAST_OPENED, READING_MS)
          WITH sessions AS (
              SELECT * FROM READING_SESSION WHERE USER_ID = ? AND (BOOK_ID = ? OR ? = '')
          ),
          opens AS (
              SELECT DEVICE_ID, COUNT(*) AS OPEN_COUNT, MIN(OPENED_AT) AS FIRST_OPENED, MAX(OPENED_AT) AS LAST_OPENED
              FROM sessions GROUP BY DEVICE_ID
              UNION ALL
              SELECT '', COUNT(*), MIN(OPENED_AT), MAX(OPENED_AT) FROM sessions HAVING COUNT(*) > 0
          ),
          intervals AS (
              SELECT DEVICE_ID, STARTED_AT, ENDED_AT FROM sessions
              JOIN READING_INTERVAL USING (USER_ID, SESSION_ID)
          ),
          scopes AS (
              SELECT * FROM intervals UNION ALL SELECT '', STARTED_AT, ENDED_AT FROM intervals
          ),
          ordered AS (
              SELECT *, MAX(ENDED_AT) OVER (
                  PARTITION BY DEVICE_ID ORDER BY STARTED_AT, ENDED_AT
                  ROWS BETWEEN UNBOUNDED PRECEDING AND 1 PRECEDING
              ) AS PREVIOUS_END
              FROM scopes
          ),
          durations AS (
              SELECT DEVICE_ID, SUM(MAX(0, ENDED_AT - MAX(STARTED_AT, COALESCE(PREVIOUS_END, STARTED_AT)))) AS READING_MS
              FROM ordered GROUP BY DEVICE_ID
          )
          SELECT ?, ?, DEVICE_ID, OPEN_COUNT, FIRST_OPENED, LAST_OPENED, COALESCE(READING_MS, 0)
          FROM opens LEFT JOIN durations USING (DEVICE_ID)
          """.trimIndent(),
          userId,
          bookId,
          bookId,
          userId,
          bookId,
        )
        tx.execute("DELETE FROM READING_STATISTICS_PENDING WHERE USER_ID = ? AND BOOK_ID = ?", userId, bookId)
      }
    }
  }

  fun statistics(
    userId: String,
    bookId: String,
  ): List<ReadingStatistic> =
    dsl
      .fetch(
        """
        SELECT s.DEVICE_ID, d.USER_AGENT, CAST(s.OPEN_COUNT AS TEXT) AS OPEN_COUNT,
               CAST(s.FIRST_OPENED AS TEXT) AS FIRST_OPENED, CAST(s.LAST_OPENED AS TEXT) AS LAST_OPENED,
               CAST(s.READING_MS AS TEXT) AS READING_MS
        FROM READING_STATISTICS s
        LEFT JOIN READING_DEVICE d USING (USER_ID, DEVICE_ID)
        WHERE s.USER_ID = ? AND s.BOOK_ID = ? ORDER BY s.DEVICE_ID
        """.trimIndent(),
        userId,
        bookId,
      ).map {
        ReadingStatistic(
          it.get("DEVICE_ID", String::class.java).ifEmpty { null },
          it.get("USER_AGENT", String::class.java),
          it.get("OPEN_COUNT", Long::class.java),
          Instant.ofEpochMilli(it.get("FIRST_OPENED", Long::class.java)),
          Instant.ofEpochMilli(it.get("LAST_OPENED", Long::class.java)),
          it.get("READING_MS", Long::class.java) / 60_000,
        )
      }

  fun history(
    userId: String,
    bookId: String,
    offset: Long,
    limit: Int,
  ): List<ReadingHistoryEntry> =
    dsl
      .fetch(
        """
        SELECT s.SESSION_ID, s.BOOK_ID, s.BOOK_TITLE, s.DEVICE_ID,
               CAST(s.OPENED_AT AS TEXT) AS OPENED_AT, d.USER_AGENT,
               CAST((SELECT COALESCE(SUM(ENDED_AT - STARTED_AT), 0) FROM READING_INTERVAL i
                     WHERE i.USER_ID = s.USER_ID AND i.SESSION_ID = s.SESSION_ID) AS TEXT) AS READING_MS
        FROM READING_SESSION s JOIN READING_DEVICE d USING (USER_ID, DEVICE_ID)
        WHERE s.USER_ID = ? AND (s.BOOK_ID = ? OR ? = '')
        ORDER BY s.OPENED_AT DESC, s.SESSION_ID DESC LIMIT ? OFFSET ?
        """.trimIndent(),
        userId,
        bookId,
        bookId,
        limit,
        offset,
      ).map {
        ReadingHistoryEntry(
          it.get("SESSION_ID", String::class.java),
          it.get("BOOK_ID", String::class.java),
          it.get("BOOK_TITLE", String::class.java),
          it.get("DEVICE_ID", String::class.java),
          it.get("USER_AGENT", String::class.java),
          Instant.ofEpochMilli(it.get("OPENED_AT", Long::class.java)),
          it.get("READING_MS", Long::class.java) / 60_000,
        )
      }
}

data class ReadingStatistic(
  val deviceId: String?,
  val userAgent: String?,
  val openCount: Long,
  val firstOpened: Instant,
  val lastOpened: Instant,
  val readingMinutes: Long,
)

data class ReadingHistoryEntry(
  val sessionId: String,
  val bookId: String,
  val bookTitle: String,
  val deviceId: String,
  val userAgent: String,
  val openedAt: Instant,
  val readingMinutes: Long,
)
