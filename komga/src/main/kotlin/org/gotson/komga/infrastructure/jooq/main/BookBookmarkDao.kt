package org.gotson.komga.infrastructure.jooq.main

import com.fasterxml.jackson.databind.ObjectMapper
import org.gotson.komga.domain.model.BookBookmark
import org.gotson.komga.domain.model.BookmarkLocator
import org.gotson.komga.domain.persistence.BookBookmarkRepository
import org.gotson.komga.infrastructure.jooq.SplitDslDaoBase
import org.gotson.komga.jooq.main.Tables.BOOK_BOOKMARK
import org.jooq.DSLContext
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.stereotype.Component

@Component
class BookBookmarkDao(
  dslRW: DSLContext,
  @Qualifier("dslContextRO") dslRO: DSLContext,
  private val mapper: ObjectMapper,
) : SplitDslDaoBase(dslRW, dslRO),
  BookBookmarkRepository {
  private val bookmark = BOOK_BOOKMARK

  override fun findAll(bookId: String, userId: String): List<BookBookmark> =
    dslRO.selectFrom(bookmark)
      .where(bookmark.BOOK_ID.eq(bookId).and(bookmark.USER_ID.eq(userId)))
      .orderBy(bookmark.CREATED_DATE.desc(), bookmark.ID.desc())
      .fetch { record ->
        BookBookmark(
          record.id!!,
          record.quote!!,
          mapper.readValue(record.locator, BookmarkLocator::class.java),
          record.mediaRevision!!,
          record.createdDate!!,
        )
      }

  override fun insert(bookId: String, userId: String, id: String, quote: String, locator: BookmarkLocator, mediaRevision: String) {
    dslRW.insertInto(bookmark, bookmark.BOOK_ID, bookmark.USER_ID, bookmark.ID, bookmark.QUOTE, bookmark.LOCATOR, bookmark.MEDIA_REVISION)
      .values(bookId, userId, id, quote, mapper.writerFor(BookmarkLocator::class.java).writeValueAsString(locator), mediaRevision)
      .onConflict(bookmark.BOOK_ID, bookmark.USER_ID, bookmark.ID)
      .doNothing()
      .execute()
  }

  override fun delete(bookId: String, userId: String, id: String) {
    dslRW.deleteFrom(bookmark)
      .where(bookmark.BOOK_ID.eq(bookId).and(bookmark.USER_ID.eq(userId)).and(bookmark.ID.eq(id)))
      .execute()
  }
}
