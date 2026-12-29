package org.gotson.komga.interfaces.scheduler

import io.github.oshai.kotlinlogging.KotlinLogging
import jakarta.annotation.PreDestroy
import org.gotson.komga.infrastructure.jooq.main.ReadingStatisticsDao
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@Component
class ReadingStatisticsWorker(
  private val statistics: ReadingStatisticsDao,
) {
  private val logger = KotlinLogging.logger {}
  private val executor =
    Executors.newSingleThreadScheduledExecutor { runnable ->
      Thread(runnable, "reading-statistics").apply { isDaemon = true }
    }

  @EventListener(ApplicationReadyEvent::class)
  fun start() {
    executor.scheduleWithFixedDelay({
      try {
        statistics.aggregatePending()
      } catch (e: Exception) {
        logger.error(e) { "Could not aggregate reading statistics" }
      }
    }, 5, 5, TimeUnit.SECONDS)
  }

  @PreDestroy
  fun stop() {
    executor.shutdownNow()
  }
}
