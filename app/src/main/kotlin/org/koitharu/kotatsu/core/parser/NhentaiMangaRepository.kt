package org.koitharu.kotatsu.core.parser

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.koitharu.kotatsu.core.cache.MemoryContentCache
import org.koitharu.kotatsu.core.model.NhentaiMangaSource
import org.koitharu.kotatsu.parsers.model.ContentRating
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaChapter
import org.koitharu.kotatsu.parsers.model.MangaListFilter
import org.koitharu.kotatsu.parsers.model.MangaListFilterCapabilities
import org.koitharu.kotatsu.parsers.model.MangaListFilterOptions
import org.koitharu.kotatsu.parsers.model.MangaPage
import org.koitharu.kotatsu.parsers.model.MangaSource
import org.koitharu.kotatsu.parsers.model.MangaState
import org.koitharu.kotatsu.parsers.model.MangaTag
import org.koitharu.kotatsu.parsers.model.RATING_UNKNOWN
import org.koitharu.kotatsu.parsers.model.SortOrder
import java.io.IOException
import java.net.URLEncoder
import java.util.EnumSet

class NhentaiMangaRepository(
	private val httpClient: OkHttpClient,
	cache: MemoryContentCache,
) : CachingMangaRepository(cache) {

	override val source: MangaSource = NhentaiMangaSource

	override val sortOrders: Set<SortOrder> = EnumSet.of(
		SortOrder.POPULARITY,
		SortOrder.NEWEST,
	)

	override var defaultSortOrder: SortOrder = SortOrder.POPULARITY

	override val filterCapabilities: MangaListFilterCapabilities = MangaListFilterCapabilities(
		isSearchSupported = true,
		isMultipleTagsSupported = true,
		isTagsExclusionSupported = false,
		isSearchWithFiltersSupported = true,
	)

	override suspend fun getFilterOptions(): MangaListFilterOptions = MangaListFilterOptions(
		availableTags = TAGS.mapTo(LinkedHashSet()) { tag ->
			MangaTag(key = tag, title = tag.replaceFirstChar { it.uppercase() }, source = source)
		},
	)

	override suspend fun getList(
		offset: Int,
		order: SortOrder?,
		filter: MangaListFilter?,
	): List<Manga> = withContext(Dispatchers.IO) {
		val page = (offset / 25) + 1
		val query = filter?.query?.trim().orEmpty()
		val tagsQuery = filter?.tags?.joinToString(" ") { it.key }.orEmpty()
		val fullQuery = listOf(query, tagsQuery).filter { it.isNotEmpty() }.joinToString(" ")

		val url = when {
			fullQuery.isNotEmpty() -> {
				"$API_BASE/galleries?query=${URLEncoder.encode(fullQuery, "UTF-8")}&page=$page"
			}
			offset == 0 && (order == SortOrder.POPULARITY || order == null) -> {
				"$API_BASE/galleries/popular"
			}
			else -> {
				"$API_BASE/galleries?page=$page"
			}
		}

		val body = fetchString(url).trim()
		val itemsArray = if (body.startsWith("[")) {
			JSONArray(body)
		} else {
			val obj = JSONObject(body)
			obj.optJSONArray("result") ?: obj.optJSONArray("items") ?: JSONArray()
		}

		val result = ArrayList<Manga>(itemsArray.length())
		for (i in 0 until itemsArray.length()) {
			result.add(parseListItem(itemsArray.getJSONObject(i)))
		}
		result
	}

	override suspend fun getDetailsImpl(manga: Manga): Manga = withContext(Dispatchers.IO) {
		val galleryId = manga.url
		val data = JSONObject(fetchString("$API_BASE/galleries/$galleryId"))

		val titleObj = data.optJSONObject("title")
		val title = titleObj?.optString("pretty")?.takeIf { it.isNotEmpty() && it != "null" }
			?: titleObj?.optString("english")?.takeIf { it.isNotEmpty() && it != "null" }
			?: manga.title

		val altTitles = LinkedHashSet<String>()
		titleObj?.optString("japanese")?.takeIf { it.isNotEmpty() && it != "null" }?.let { altTitles.add(it) }

		val authors = LinkedHashSet<String>()
		val tags = LinkedHashSet<MangaTag>()
		val tagsArray = data.optJSONArray("tags")
		if (tagsArray != null) {
			for (i in 0 until tagsArray.length()) {
				val t = tagsArray.getJSONObject(i)
				val type = t.optString("type")
				val name = t.optString("name")
				if (name.isEmpty()) continue
				if (type == "artist" || type == "group") {
					authors.add(name)
				} else {
					tags.add(MangaTag(key = name, title = name, source = source))
				}
			}
		}

		val coverPath = data.optJSONObject("cover")?.optString("path")
		val coverUrl = if (!coverPath.isNullOrEmpty() && coverPath != "null") {
			"$THUMB_CDN/$coverPath"
		} else {
			manga.coverUrl
		}

		val uploadDate = data.optLong("upload_date", 0L) * 1000L
		val chapter = MangaChapter(
			id = generateUid("$galleryId/1"),
			title = "Chapter 1",
			number = 1f,
			volume = 0,
			url = galleryId,
			scanlator = data.optString("scanlator").takeIf { it.isNotEmpty() && it != "null" },
			uploadDate = uploadDate,
			branch = null,
			source = source,
		)

		manga.copy(
			title = title,
			altTitles = altTitles,
			coverUrl = coverUrl,
			tags = tags,
			authors = authors,
			chapters = listOf(chapter),
		)
	}

	override suspend fun getPagesImpl(chapter: MangaChapter): List<MangaPage> = withContext(Dispatchers.IO) {
		val data = JSONObject(fetchString("$API_BASE/galleries/${chapter.url}"))
		val pagesArray = data.optJSONArray("pages") ?: JSONArray()
		val pages = ArrayList<MangaPage>(pagesArray.length())
		for (i in 0 until pagesArray.length()) {
			val p = pagesArray.getJSONObject(i)
			val path = p.optString("path")
			if (path.isEmpty() || path == "null") continue
			val url = "$IMAGE_CDN/$path"
			pages.add(
				MangaPage(
					id = generateUid(url),
					url = url,
					preview = null,
					source = source,
				),
			)
		}
		pages
	}

	override suspend fun getPageUrl(page: MangaPage): String = page.url

	override suspend fun getRelatedMangaImpl(seed: Manga): List<Manga> = withContext(Dispatchers.IO) {
		val body = fetchString("$API_BASE/galleries/${seed.url}/related").trim()
		val itemsArray = if (body.startsWith("[")) {
			JSONArray(body)
		} else {
			JSONObject(body).optJSONArray("result") ?: JSONArray()
		}
		val result = ArrayList<Manga>(itemsArray.length())
		for (i in 0 until itemsArray.length()) {
			result.add(parseListItem(itemsArray.getJSONObject(i)))
		}
		result
	}

	private fun parseListItem(obj: JSONObject): Manga {
		val id = obj.optLong("id").toString()
		val title = obj.optString("english_title").takeIf { it.isNotEmpty() && it != "null" }
			?: obj.optString("japanese_title").takeIf { it.isNotEmpty() && it != "null" }
			?: "Gallery #$id"
		val thumb = obj.optString("thumbnail").takeIf { it.isNotEmpty() && it != "null" }
		val coverUrl = thumb?.let { "$THUMB_CDN/$it" }

		return Manga(
			id = generateUid(id),
			title = title,
			altTitles = emptySet(),
			url = id,
			publicUrl = "$WEB_ORIGIN/g/$id/",
			rating = RATING_UNKNOWN,
			contentRating = ContentRating.ADULT,
			coverUrl = coverUrl,
			tags = emptySet(),
			state = MangaState.FINISHED,
			authors = emptySet(),
			description = null,
			source = source,
		)
	}

	private fun fetchString(url: String): String {
		val request = Request.Builder()
			.url(url)
			.header(
				"User-Agent",
				"Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
			)
			.header("Accept", "application/json, text/plain, */*")
			.header("Referer", "$WEB_ORIGIN/")
			.get()
			.build()
		httpClient.newCall(request).execute().use { response ->
			if (!response.isSuccessful) {
				throw IOException("Unexpected HTTP code ${response.code} for $url")
			}
			return response.body?.string() ?: throw IOException("Empty response body from $url")
		}
	}

	private fun generateUid(key: String): Long {
		var h = 1125899906842597L
		"NHENTAI_V2".forEach { c -> h = 31 * h + c.code }
		key.forEach { c -> h = 31 * h + c.code }
		return h
	}

	companion object {
		private const val API_BASE = "https://nhentai.net/api/v2"
		private const val WEB_ORIGIN = "https://nhentai.net"
		private const val THUMB_CDN = "https://t.nhentai.net"
		private const val IMAGE_CDN = "https://i.nhentai.net"

		private val TAGS = listOf(
			"english", "translated", "full color", "uncensored",
			"sole female", "sole male", "schoolgirl uniform", "fantasy",
			"romance", "comedy", "action", "horror",
		)
	}
}
