package org.gotson.komga.domain.model

import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonTypeInfo
import java.time.LocalDateTime

@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
@JsonSubTypes(
  JsonSubTypes.Type(BookmarkLocator.Epub::class, name = "EPUB"),
  JsonSubTypes.Type(BookmarkLocator.Pdf::class, name = "PDF"),
)
sealed interface BookmarkLocator {
  data class Epub(
    val href: String,
    val title: String? = null,
    val before: String = "",
    val after: String = "",
    val start: Int,
    val end: Int,
    val progression: Double? = null,
  ) : BookmarkLocator

  data class Pdf(
    val page: Int,
    val rectangles: List<Rectangle>,
  ) : BookmarkLocator

  data class Rectangle(
    val left: Double,
    val bottom: Double,
    val right: Double,
    val top: Double,
  )
}

data class BookBookmark(
  val id: String,
  val quote: String,
  val locator: BookmarkLocator,
  val mediaRevision: String,
  val createdDate: LocalDateTime,
)
