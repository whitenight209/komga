package org.gotson.komga.interfaces.api.rest

import io.swagger.v3.oas.annotations.Hidden
import jakarta.servlet.http.HttpServletRequest
import org.gotson.komga.domain.persistence.BookMetadataRepository
import org.gotson.komga.domain.persistence.BookRepository
import org.gotson.komga.infrastructure.jooq.main.ReadingStatisticsDao
import org.gotson.komga.infrastructure.security.KomgaPrincipal
import org.gotson.komga.interfaces.api.ContentRestrictionChecker
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import java.util.UUID

@Hidden
@RestController
@RequestMapping("api/v1/reading")
class ReadingStatisticsController(
  private val readingStatistics: ReadingStatisticsDao,
  private val bookRepository: BookRepository,
  private val bookMetadataRepository: BookMetadataRepository,
  private val contentRestrictionChecker: ContentRestrictionChecker,
) {
  @PostMapping("sessions/{sessionId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  fun open(
    @AuthenticationPrincipal principal: KomgaPrincipal,
    @PathVariable sessionId: UUID,
    @RequestBody body: OpenReadingSession,
    request: HttpServletRequest,
  ) {
    val book = bookRepository.findByIdOrNull(body.bookId) ?: throw ResponseStatusException(HttpStatus.NOT_FOUND)
    contentRestrictionChecker.checkContentRestrictionBook(principal.user, book)
    if (!readingStatistics.open(
        principal.user.id,
        sessionId.toString(),
        body.deviceId.toString(),
        book.id,
        bookMetadataRepository.findByIdOrNull(book.id)?.title ?: book.name,
        request.getHeader(HttpHeaders.USER_AGENT).orEmpty().take(512),
      )
    )
      throw ResponseStatusException(HttpStatus.CONFLICT)
  }

  @PostMapping("sessions/{sessionId}/signal")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  fun signal(
    @AuthenticationPrincipal principal: KomgaPrincipal,
    @PathVariable sessionId: UUID,
    @RequestBody body: ReadingSignal,
  ) {
    if (body.sequence < 1) throw ResponseStatusException(HttpStatus.BAD_REQUEST)
    if (!readingStatistics.signal(principal.user.id, sessionId.toString(), body.sequence, body.continuous))
      throw ResponseStatusException(HttpStatus.NOT_FOUND)
  }

  @GetMapping("statistics")
  fun statistics(
    @AuthenticationPrincipal principal: KomgaPrincipal,
    @RequestParam(defaultValue = "") bookId: String,
  ) = readingStatistics.statistics(principal.user.id, bookId)

  @GetMapping("history")
  fun history(
    @AuthenticationPrincipal principal: KomgaPrincipal,
    @RequestParam(defaultValue = "") bookId: String,
    @RequestParam(defaultValue = "0") page: Int,
  ) = readingStatistics.history(principal.user.id, bookId, page.coerceAtLeast(0) * 25L, 26)
}

data class OpenReadingSession(
  val bookId: String,
  val deviceId: UUID,
)

data class ReadingSignal(
  val sequence: Long,
  val continuous: Boolean,
)
