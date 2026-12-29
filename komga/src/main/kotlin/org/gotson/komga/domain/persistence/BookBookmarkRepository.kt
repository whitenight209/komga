package org.gotson.komga.domain.persistence

import org.gotson.komga.domain.model.BookBookmark
import org.gotson.komga.domain.model.BookmarkLocator

interface BookBookmarkRepository {
  fun findAll(bookId: String, userId: String): List<BookBookmark>

  fun insert(bookId: String, userId: String, id: String, quote: String, locator: BookmarkLocator, mediaRevision: String)

  fun delete(bookId: String, userId: String, id: String)
}
