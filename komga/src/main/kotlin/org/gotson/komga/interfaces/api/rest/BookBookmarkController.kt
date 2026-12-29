package org.gotson.komga.interfaces.api.rest

import org.gotson.komga.domain.model.Book
import org.gotson.komga.domain.model.BookBookmark
import org.gotson.komga.domain.model.BookmarkLocator
import org.gotson.komga.domain.model.MediaProfile
import org.gotson.komga.domain.persistence.BookBookmarkRepository
import org.gotson.komga.domain.persistence.BookRepository
import org.gotson.komga.domain.persistence.MediaRepository
import org.gotson.komga.infrastructure.security.KomgaPrincipal
import org.gotson.komga.interfaces.api.ContentRestrictionChecker
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import java.util.UUID

@RestController
@RequestMapping("api/v1/books/{bookId}/bookmarks")
class BookBookmarkController(
  private val bookRepository: BookRepository,
  private val mediaRepository: MediaRepository,
  private val bookmarkRepository: BookBookmarkRepository,
  private val contentRestrictionChecker: ContentRestrictionChecker,
) {
  data class BookmarkList(val mediaRevision: String, val items: List<BookBookmark>)

  data class BookmarkRequest(val quote: String, val locator: BookmarkLocator, val mediaRevision: String)

  @GetMapping
  fun list(@PathVariable bookId: String, @AuthenticationPrincipal principal: KomgaPrincipal): BookmarkList {
    val book = accessibleBook(bookId, principal)
    return BookmarkList(book.revision(), bookmarkRepository.findAll(bookId, principal.user.id))
  }

  @PutMapping("/{bookmarkId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  fun create(
    @PathVariable bookId: String,
    @PathVariable bookmarkId: UUID,
    @AuthenticationPrincipal principal: KomgaPrincipal,
    @RequestBody request: BookmarkRequest,
  ) {
    val book = accessibleBook(bookId, principal)
    val revision = book.revision()
    if (revision != request.mediaRevision) throw ResponseStatusException(HttpStatus.CONFLICT, "Book content has changed")
    val media = mediaRepository.findByIdOrNull(bookId) ?: throw ResponseStatusException(HttpStatus.NOT_FOUND)
    val quote = request.quote.trim()
    val valid = when (val locator = request.locator) {
      is BookmarkLocator.Epub ->
        media.profile == MediaProfile.EPUB && !media.epubDivinaCompatible &&
          locator.href.isNotBlank() && locator.href.length <= 2048 &&
          !locator.href.startsWith('/') && locator.href.none { it in ":?#\\" || it.isISOControl() } &&
          locator.href.split('/').none { it == ".." } &&
          (locator.title?.length ?: 0) <= 512 && locator.before.length <= 128 && locator.after.length <= 128 &&
          locator.start >= 0 && locator.end > locator.start &&
          (locator.progression == null || locator.progression in 0.0..1.0)
      is BookmarkLocator.Pdf ->
        media.profile == MediaProfile.PDF && locator.page in 1..media.pageCount &&
          locator.rectangles.size in 1..256 && locator.rectangles.all {
            it.left.isFinite() && it.right.isFinite() && it.bottom.isFinite() && it.top.isFinite() &&
              it.left < it.right && it.bottom < it.top
          }
    }
    if (!valid || quote.isEmpty() || quote.length > 4096) throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid bookmark selection")
    bookmarkRepository.insert(bookId, principal.user.id, bookmarkId.toString(), quote, request.locator, revision)
  }

  @DeleteMapping("/{bookmarkId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  fun delete(@PathVariable bookId: String, @PathVariable bookmarkId: UUID, @AuthenticationPrincipal principal: KomgaPrincipal) {
    accessibleBook(bookId, principal)
    bookmarkRepository.delete(bookId, principal.user.id, bookmarkId.toString())
  }

  private fun accessibleBook(bookId: String, principal: KomgaPrincipal): Book =
    (bookRepository.findByIdOrNull(bookId)?.takeIf { it.deletedDate == null }
      ?: throw ResponseStatusException(HttpStatus.NOT_FOUND)).also {
      contentRestrictionChecker.checkContentRestrictionBook(principal.user, it)
    }

  private fun Book.revision(): String = "$fileLastModified:$fileSize"
}
