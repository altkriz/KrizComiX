package org.koitharu.kotatsu.core.model

import android.content.Context
import android.os.Build
import android.text.SpannableStringBuilder
import android.text.style.ImageSpan
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.core.text.inSpans
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.parser.external.ExternalMangaSource
import org.koitharu.kotatsu.core.util.ext.getDisplayName
import org.koitharu.kotatsu.core.util.ext.toLocale
import org.koitharu.kotatsu.core.util.ext.toLocaleOrNull
import org.koitharu.kotatsu.parsers.model.ContentType
import org.koitharu.kotatsu.parsers.model.MangaParserSource
import org.koitharu.kotatsu.parsers.model.MangaSource
import org.koitharu.kotatsu.parsers.util.splitTwoParts
import java.util.Locale

data object LocalMangaSource : MangaSource {
	override val name = "LOCAL"
}

data object UnknownMangaSource : MangaSource {
	override val name = "UNKNOWN"
}

data object TestMangaSource : MangaSource {
	override val name = "TEST"
}

data object ComiclandMangaSource : MangaSource {
	override val name = "COMICLAND"
	const val title = "Comicland"
	const val locale = "en"
	val contentType = ContentType.COMICS
	const val isBroken = false
}

data object NhentaiMangaSource : MangaSource {
	override val name = "NHENTAI"
	const val title = "nhentai"
	const val locale = "en"
	val contentType = ContentType.HENTAI
	const val isBroken = false
}

fun MangaSource(name: String?): MangaSource {
	when (name ?: return UnknownMangaSource) {
		UnknownMangaSource.name -> return UnknownMangaSource
		LocalMangaSource.name -> return LocalMangaSource
		TestMangaSource.name -> return TestMangaSource
		ComiclandMangaSource.name -> return ComiclandMangaSource
		NhentaiMangaSource.name -> return NhentaiMangaSource
	}
	if (name.startsWith("content:")) {
		val parts = name.substringAfter(':').splitTwoParts('/') ?: return UnknownMangaSource
		return ExternalMangaSource(packageName = parts.first, authority = parts.second)
	}
	MangaParserSource.entries.forEach {
		if (it.name == name) return it
	}
	return UnknownMangaSource
}

fun Collection<String>.toMangaSources() = map(::MangaSource)

fun MangaSource.isNsfw(): Boolean = when (this) {
	is MangaSourceInfo -> mangaSource.isNsfw()
	is MangaParserSource -> contentType == ContentType.HENTAI
	ComiclandMangaSource -> false
	NhentaiMangaSource -> true
	else -> false
}

@get:StringRes
val ContentType.titleResId
	get() = when (this) {
		ContentType.MANGA -> R.string.content_type_manga
		ContentType.HENTAI -> R.string.content_type_hentai
		ContentType.COMICS -> R.string.content_type_comics
		ContentType.OTHER -> R.string.content_type_other
		ContentType.MANHWA -> R.string.content_type_manhwa
		ContentType.MANHUA -> R.string.content_type_manhua
		ContentType.NOVEL -> R.string.content_type_novel
		ContentType.ONE_SHOT -> R.string.content_type_one_shot
		ContentType.DOUJINSHI -> R.string.content_type_doujinshi
		ContentType.IMAGE_SET -> R.string.content_type_image_set
		ContentType.ARTIST_CG -> R.string.content_type_artist_cg
		ContentType.GAME_CG -> R.string.content_type_game_cg
	}

tailrec fun MangaSource.unwrap(): MangaSource = if (this is MangaSourceInfo) {
	mangaSource.unwrap()
} else {
	this
}

fun MangaSource.getLocale(): Locale? = when (val s = unwrap()) {
	is MangaParserSource -> s.locale.toLocaleOrNull()
	ComiclandMangaSource -> Locale.ENGLISH
	NhentaiMangaSource -> Locale.ENGLISH
	else -> null
}

fun MangaSource.getSummary(context: Context): String? = when (val source = unwrap()) {
	is MangaParserSource -> {
		val type = context.getString(source.contentType.titleResId)
		val locale = source.locale.toLocale().getDisplayName(context)
		context.getString(R.string.source_summary_pattern, type, locale)
	}

	ComiclandMangaSource -> {
		val type = context.getString(ComiclandMangaSource.contentType.titleResId)
		val locale = Locale.ENGLISH.getDisplayName(context)
		context.getString(R.string.source_summary_pattern, type, locale)
	}

	NhentaiMangaSource -> {
		val type = context.getString(NhentaiMangaSource.contentType.titleResId)
		val locale = Locale.ENGLISH.getDisplayName(context)
		context.getString(R.string.source_summary_pattern, type, locale)
	}

	is ExternalMangaSource -> context.getString(R.string.external_source)

	else -> null
}

fun MangaSource.getTitle(context: Context): String = when (val source = unwrap()) {
	is MangaParserSource -> source.title
	ComiclandMangaSource -> ComiclandMangaSource.title
	NhentaiMangaSource -> NhentaiMangaSource.title
	LocalMangaSource -> context.getString(R.string.local_storage)
	TestMangaSource -> context.getString(R.string.test_parser)
	is ExternalMangaSource -> source.resolveName(context)
	else -> context.getString(R.string.unknown)
}

val MangaSource.locale: String get() = when (val s = unwrap()) {
	is MangaParserSource -> s.locale
	ComiclandMangaSource -> ComiclandMangaSource.locale
	NhentaiMangaSource -> NhentaiMangaSource.locale
	else -> "en"
}

val MangaSource.contentType: ContentType get() = when (val s = unwrap()) {
	is MangaParserSource -> s.contentType
	ComiclandMangaSource -> ComiclandMangaSource.contentType
	NhentaiMangaSource -> NhentaiMangaSource.contentType
	else -> ContentType.OTHER
}

val MangaSource.title: String get() = when (val s = unwrap()) {
	is MangaParserSource -> s.title
	ComiclandMangaSource -> ComiclandMangaSource.title
	NhentaiMangaSource -> NhentaiMangaSource.title
	else -> name
}

val MangaSource.isBroken: Boolean get() = when (val s = unwrap()) {
	is MangaParserSource -> s.isBroken
	ComiclandMangaSource -> ComiclandMangaSource.isBroken
	NhentaiMangaSource -> NhentaiMangaSource.isBroken
	else -> false
}

fun SpannableStringBuilder.appendIcon(textView: TextView, @DrawableRes resId: Int): SpannableStringBuilder {
	val icon = ContextCompat.getDrawable(textView.context, resId) ?: return this
	icon.setTintList(textView.textColors)
	val size = textView.lineHeight
	icon.setBounds(0, 0, size, size)
	val alignment = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
		ImageSpan.ALIGN_CENTER
	} else {
		ImageSpan.ALIGN_BOTTOM
	}
	return inSpans(ImageSpan(icon, alignment)) { append(' ') }
}
