package org.gotson.komga.interfaces.api.rest

import org.gotson.komga.domain.persistence.BookReadingTimeRepository
import org.gotson.komga.domain.persistence.BookRepository
import org.gotson.komga.infrastructure.security.KomgaPrincipal
import org.gotson.komga.interfaces.api.ContentRestrictionChecker
import org.springframework.http.HttpStatus
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import java.time.Instant

@RestController
@RequestMapping("api/v1/books/{bookId}/reading-time")
class BookReadingTimeController(
  private val bookRepository: BookRepository,
  private val readingTimeRepository: BookReadingTimeRepository,
  private val contentRestrictionChecker: ContentRestrictionChecker,
) {
  data class ReadingTime(val seconds: Long)

  data class ReadingInterval(val start: Long, val end: Long)

  @GetMapping
  fun getBookReadingTime(
    @PathVariable bookId: String,
    @AuthenticationPrincipal principal: KomgaPrincipal,
  ): ReadingTime {
    checkBookAccess(bookId, principal)
    return ReadingTime(readingTimeRepository.totalSeconds(bookId, principal.user.id))
  }

  @PostMapping
  @PreAuthorize("hasRole('PAGE_STREAMING')")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  fun recordBookReadingTime(
    @PathVariable bookId: String,
    @AuthenticationPrincipal principal: KomgaPrincipal,
    @RequestBody interval: ReadingInterval,
  ) {
    checkBookAccess(bookId, principal)
    val now = Instant.now().epochSecond
    if (interval.start !in (now - 300)..now || interval.end !in (interval.start + 1)..minOf(now + 5, interval.start + 30))
      throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid reading interval")
    readingTimeRepository.record(bookId, principal.user.id, interval.start, interval.end)
  }

  private fun checkBookAccess(bookId: String, principal: KomgaPrincipal) {
    val book = bookRepository.findByIdOrNull(bookId)?.takeIf { it.deletedDate == null }
      ?: throw ResponseStatusException(HttpStatus.NOT_FOUND)
    contentRestrictionChecker.checkContentRestrictionBook(principal.user, book)
  }
}
