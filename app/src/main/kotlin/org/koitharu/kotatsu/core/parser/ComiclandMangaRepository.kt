package org.koitharu.kotatsu.core.parser

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.koitharu.kotatsu.core.cache.MemoryContentCache
import org.koitharu.kotatsu.core.model.ComiclandMangaSource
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
import java.util.EnumSet

class ComiclandMangaRepository(
	private val httpClient: OkHttpClient,
	cache: MemoryContentCache,
) : CachingMangaRepository(cache) {

	override val source: MangaSource = ComiclandMangaSource

	override val sortOrders: Set<SortOrder> = EnumSet.of(
		SortOrder.POPULARITY,
		SortOrder.NEWEST,
		SortOrder.UPDATED,
	)

	override var defaultSortOrder: SortOrder = SortOrder.POPULARITY

	override val filterCapabilities: MangaListFilterCapabilities = MangaListFilterCapabilities(
		isSearchSupported = true,
		isMultipleTagsSupported = false,
		isTagsExclusionSupported = false,
		isSearchWithFiltersSupported = false,
	)

	override suspend fun getFilterOptions(): MangaListFilterOptions = MangaListFilterOptions(
		availableTags = GENRES.mapTo(LinkedHashSet()) { genre ->
			MangaTag(
				key = genre,
				title = genre,
				source = source,
			)
		},
		availableStates = EnumSet.of(MangaState.ONGOING, MangaState.FINISHED),
	)

	override suspend fun getList(
		offset: Int,
		order: SortOrder?,
		filter: MangaListFilter?,
	): List<Manga> = withContext(Dispatchers.IO) {
		val query = filter?.query?.trim()
		val selectedTag = filter?.tags?.firstOrNull()?.key

		val url = when {
			!query.isNullOrEmpty() && query.length >= 2 -> {
				"$API_BASE/comic/search?q=${java.net.URLEncoder.encode(query, "UTF-8")}&offset=$offset&limit=20"
			}

			!selectedTag.isNullOrEmpty() -> {
				"$API_BASE/comics_by_genre?name=${java.net.URLEncoder.encode(selectedTag, "UTF-8")}&offset=$offset&limit=20"
			}

			offset == 0 && (order == SortOrder.POPULARITY || order == null) && filter?.states.isNullOrEmpty() -> {
				"$API_BASE/comics/popular"
			}

			else -> {
				val statusParam = if (filter?.states?.contains(MangaState.ONGOING) == true) "&status=ongoing" else ""
				"$API_BASE/comics?offset=$offset&limit=20$statusParam"
			}
		}

		val json = fetchJsonObject(url)
		val data = json.optJSONObject("data") ?: JSONObject()

		val itemsArray = when {
			data.has("items") -> data.optJSONArray("items")
			data.has("list") -> data.optJSONArray("list")
			else -> JSONArray()
		} ?: JSONArray()

		val result = ArrayList<Manga>(itemsArray.length())
		for (i in 0 until itemsArray.length()) {
			val obj = itemsArray.getJSONObject(i)
			result.add(parseMangaItem(obj))
		}
		result
	}

	override suspend fun getDetailsImpl(manga: Manga): Manga = withContext(Dispatchers.IO) {
		val url = "$API_BASE/comic/detail?slug=${manga.url}"
		val json = fetchJsonObject(url)
		val data = json.optJSONObject("data") ?: JSONObject()

		val altTitlesSet = LinkedHashSet<String>()
		val altArray = data.optJSONArray("alt_titles")
		if (altArray != null) {
			for (i in 0 until altArray.length()) {
				val t = altArray.optString(i)
				if (t.isNotEmpty()) altTitlesSet.add(t)
			}
		}

		val authorsSet = LinkedHashSet<String>()
		val authorsArray = data.optJSONArray("authors")
		if (authorsArray != null) {
			for (i in 0 until authorsArray.length()) {
				val name = authorsArray.optJSONObject(i)?.optString("name")
					?: authorsArray.optString(i)
				if (name.isNotEmpty() && name != "null") authorsSet.add(name)
			}
		}
		val artistsArray = data.optJSONArray("artists")
		if (artistsArray != null) {
			for (i in 0 until artistsArray.length()) {
				val name = artistsArray.optJSONObject(i)?.optString("name")
					?: artistsArray.optString(i)
				if (name.isNotEmpty() && name != "null") authorsSet.add(name)
			}
		}

		val tagsSet = LinkedHashSet<MangaTag>()
		val genresArray = data.optJSONArray("genres")
		if (genresArray != null) {
			for (i in 0 until genresArray.length()) {
				val g = genresArray.optJSONObject(i)?.optString("name")
					?: genresArray.optString(i)
				if (g.isNotEmpty() && g != "null") {
					tagsSet.add(MangaTag(key = g, title = g, source = source))
				}
			}
		}

		val chaptersList = ArrayList<MangaChapter>()
		val chaptersArray = data.optJSONArray("chapters")
		if (chaptersArray != null) {
			for (i in 0 until chaptersArray.length()) {
				val ch = chaptersArray.getJSONObject(i)
				val chIndex = ch.optInt("chapter_index", i + 1)
				val chTitle = ch.optString("title").takeIf { it.isNotEmpty() } ?: "Chapter $chIndex"
				val chUrl = "${manga.url}:$chIndex"
				chaptersList.add(
					MangaChapter(
						id = generateUid("${manga.url}/chapter-$chIndex"),
						title = chTitle,
						number = chIndex.toFloat(),
						volume = 0,
						url = chUrl,
						scanlator = null,
						uploadDate = 0L,
						branch = null,
						source = source,
					),
				)
			}
		}

		val ratingVal = if (data.has("rating") && !data.isNull("rating")) {
			(data.optDouble("rating", 0.0) / 5.0).toFloat().coerceIn(0f, 1f)
		} else {
			manga.rating
		}

		val desc = if (!data.isNull("description")) data.optString("description").takeIf { it.isNotEmpty() } else null
		val rawCover = if (!data.isNull("cover_url")) data.optString("cover_url").takeIf { it.isNotEmpty() } else null
		val resolvedCover = resolveCdnUrl(rawCover) ?: manga.coverUrl

		manga.copy(
			altTitles = altTitlesSet,
			description = desc,
			rating = ratingVal,
			coverUrl = resolvedCover,
			tags = if (tagsSet.isNotEmpty()) tagsSet else manga.tags,
			authors = authorsSet,
			chapters = chaptersList,
		)
	}

	override suspend fun getPagesImpl(chapter: MangaChapter): List<MangaPage> = withContext(Dispatchers.IO) {
		val slug = chapter.url.substringBefore(':')
		val index = chapter.url.substringAfter(':', "1").toIntOrNull() ?: 1
		val url = "$API_BASE/chapter/pages_by_index?slug=$slug&index=$index"

		val json = fetchJsonObject(url)
		val data = json.optJSONObject("data") ?: JSONObject()
		val pagesArray = data.optJSONArray("pages") ?: JSONArray()

		val pages = ArrayList<MangaPage>(pagesArray.length())
		for (i in 0 until pagesArray.length()) {
			val rawPageUrl = pagesArray.optString(i)
			if (rawPageUrl.isNullOrEmpty()) continue
			val directUrl = resolveCdnUrl(rawPageUrl) ?: continue
			pages.add(
				MangaPage(
					id = generateUid(directUrl),
					url = directUrl,
					preview = null,
					source = source,
				),
			)
		}
		pages
	}

	override suspend fun getPageUrl(page: MangaPage): String = page.url

	override suspend fun getRelatedMangaImpl(seed: Manga): List<Manga> = withContext(Dispatchers.IO) {
		val url = "$API_BASE/comic/related?slug=${seed.url}"
		val json = fetchJsonObject(url)
		val data = json.optJSONObject("data") ?: JSONObject()
		val itemsArray = data.optJSONArray("items") ?: JSONArray()

		val result = ArrayList<Manga>(itemsArray.length())
		for (i in 0 until itemsArray.length()) {
			val obj = itemsArray.getJSONObject(i)
			result.add(parseMangaItem(obj))
		}
		result
	}

	private fun parseMangaItem(obj: JSONObject): Manga {
		val slug = obj.optString("slug")
		val title = obj.optString("title")
		val rawCover = obj.optString("cover_url").takeIf { it.isNotEmpty() }
		val coverUrl = resolveCdnUrl(rawCover)
		val desc = obj.optString("description").takeIf { it.isNotEmpty() }
		val ratingVal = if (obj.has("rating") && !obj.isNull("rating")) {
			(obj.optDouble("rating", 0.0) / 5.0).toFloat().coerceIn(0f, 1f)
		} else {
			RATING_UNKNOWN
		}

		return Manga(
			id = generateUid(slug),
			title = title,
			altTitles = emptySet(),
			url = slug,
			publicUrl = "$WEB_ORIGIN/comic/$slug",
			rating = ratingVal,
			contentRating = ContentRating.SAFE,
			coverUrl = coverUrl,
			tags = emptySet(),
			state = MangaState.ONGOING,
			authors = emptySet(),
			description = desc,
			source = source,
		)
	}

	private fun fetchJsonObject(url: String): JSONObject {
		val request = Request.Builder()
			.url(url)
			.header(
				"User-Agent",
				"Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
			)
			.header("Accept", "application/json, text/plain, */*")
			.header("Referer", "$WEB_ORIGIN/")
			.header("Origin", WEB_ORIGIN)
			.get()
			.build()
		httpClient.newCall(request).execute().use { response ->
			if (!response.isSuccessful) {
				throw IOException("Unexpected HTTP code ${response.code} for $url")
			}
			val body = response.body?.string() ?: throw IOException("Empty response body from $url")
			return JSONObject(body)
		}
	}

	private fun resolveCdnUrl(rawUrl: String?): String? {
		if (rawUrl.isNullOrEmpty()) return null
		var url = rawUrl
		if (url.contains(PRIMARY_CDN)) {
			url = url.replace(PRIMARY_CDN, DIRECT_CDN)
		}
		if (url.contains("/cdn-cgi/image/")) {
			val parts = url.split("/cdn-cgi/image/")
			if (parts.size > 1) {
				val subparts = parts[1].split("/", limit = 2)
				if (subparts.size > 1) {
					url = "https://$DIRECT_CDN/${subparts[1]}"
				}
			}
		}
		return url
	}

	private fun generateUid(key: String): Long {
		var h = 1125899906842597L
		"COMICLAND".forEach { c -> h = 31 * h + c.code }
		key.forEach { c -> h = 31 * h + c.code }
		return h
	}

	companion object {
		private const val API_BASE = "https://api.comicland.org/api"
		private const val WEB_ORIGIN = "https://comicland.org"
		private const val PRIMARY_CDN = "cdn.comicland.org"
		private const val DIRECT_CDN = "img.comicland.org"

		private val GENRES = listOf(
			"Drama", "Romance", "Action", "Comedy", "Fantasy",
			"Horror", "Mystery", "Sci-Fi", "Slice of Life", "Thriller",
			"Supernatural", "Historical", "Sports", "School Life", "Harem",
			"Isekai", "Martial Arts", "Mature", "Ecchi", "Adult",
		)
	}
}
