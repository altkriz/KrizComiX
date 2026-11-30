package org.koitharu.kotatsu.home.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.koitharu.kotatsu.core.model.ComiclandMangaSource
import org.koitharu.kotatsu.core.model.NhentaiMangaSource
import org.koitharu.kotatsu.core.parser.MangaRepository
import org.koitharu.kotatsu.core.prefs.AppSettings
import org.koitharu.kotatsu.explore.data.MangaSourcesRepository
import org.koitharu.kotatsu.history.data.HistoryRepository
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaListFilter
import org.koitharu.kotatsu.parsers.model.MangaSource
import org.koitharu.kotatsu.parsers.model.SortOrder
import org.koitharu.kotatsu.suggestions.domain.SuggestionRepository
import javax.inject.Inject

data class HomeUiState(
	val isLoading: Boolean = true,
	val continueReading: Manga? = null,
	val continueProgress: Float = 0f,
	val recommended: List<Manga> = emptyList(),
	val userBased: List<Manga> = emptyList(),
	val selectedGenres: Set<String> = emptySet(),
	val selectedSources: Set<String> = emptySet(),
	val availableGenres: List<String> = DEFAULT_GENRES,
	val availableSources: List<MangaSource> = emptyList(),
	val showOnboarding: Boolean = false,
	val error: String? = null,
) {
	companion object {
		val DEFAULT_GENRES = listOf(
			"Action",
			"Adventure",
			"Comedy",
			"Drama",
			"Fantasy",
			"Horror",
			"Isekai",
			"Martial Arts",
			"Mystery",
			"Romance",
			"Sci-Fi",
			"Slice of Life",
			"Superhero",
			"Thriller",
			"Webtoon",
		)
	}
}

@HiltViewModel
class HomeViewModel @Inject constructor(
	private val settings: AppSettings,
	private val sourcesRepository: MangaSourcesRepository,
	private val repositoryFactory: MangaRepository.Factory,
	private val suggestionRepository: SuggestionRepository,
	private val historyRepository: HistoryRepository,
) : ViewModel() {

	private val _uiState = MutableStateFlow(
		HomeUiState(
			selectedGenres = settings.homeGenres,
			selectedSources = settings.homeSources,
			showOnboarding = !settings.isHomeOnboardingShown,
		),
	)
	val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

	init {
		loadHome()
	}

	fun openPreferences() {
		_uiState.update { it.copy(showOnboarding = true) }
	}

	fun dismissPreferences() {
		settings.isHomeOnboardingShown = true
		_uiState.update { it.copy(showOnboarding = false) }
	}

	fun savePreferences(genres: Set<String>, sources: Set<String>) {
		settings.homeGenres = genres
		settings.homeSources = sources
		settings.isHomeOnboardingShown = true
		_uiState.update {
			it.copy(
				selectedGenres = genres,
				selectedSources = sources,
				showOnboarding = false,
			)
		}
		loadHome()
	}

	fun refresh() {
		loadHome()
	}

	fun toggleGenre(genre: String?) {
		val next = if (genre == null) {
			emptySet()
		} else {
			val cur = settings.homeGenres
			if (genre in cur) cur - genre else cur + genre
		}
		settings.homeGenres = next
		_uiState.update { it.copy(selectedGenres = next) }
		loadHome()
	}

	fun toggleSource(sourceName: String) {
		val cur = settings.homeSources
		val next = if (sourceName in cur) cur - sourceName else cur + sourceName
		settings.homeSources = next
		_uiState.update { it.copy(selectedSources = next) }
		loadHome()
	}

	private fun loadHome() {
		viewModelScope.launch(Dispatchers.IO) {
			_uiState.update { it.copy(isLoading = true, error = null) }
			try {
				val enabledSources = sourcesRepository.getEnabledSources()
					.ifEmpty { listOf(ComiclandMangaSource, NhentaiMangaSource) }
				val allAvailableSources = (listOf(ComiclandMangaSource, NhentaiMangaSource) + enabledSources).distinctBy { it.name }
				_uiState.update { it.copy(availableSources = allAvailableSources) }

				val selectedSourceNames = settings.homeSources
				val targetSources = if (selectedSourceNames.isNotEmpty()) {
					allAvailableSources.filter { it.name in selectedSourceNames }.ifEmpty { allAvailableSources.take(3) }
				} else {
					allAvailableSources.take(3)
				}

				val selectedGenres = settings.homeGenres

				val continueDeferred = async {
					runCatching { historyRepository.getLastOrNull() }.getOrNull()
				}

				val recommendedDeferred = async {
					runCatching { suggestionRepository.getRandomList(12) }
						.getOrDefault(emptyList())
						.ifEmpty {
							// Fallback to popular items from first available source
							targetSources.firstOrNull()?.let { src ->
								runCatching {
									repositoryFactory.create(src).getList(0, SortOrder.POPULARITY, MangaListFilter.EMPTY)
								}.getOrDefault(emptyList())
							}.orEmpty()
						}
				}

				val userBasedDeferred = async {
					coroutineScope {
						targetSources.take(4).map { source ->
							async {
								runCatching {
									val repo = repositoryFactory.create(source)
									val filter = if (selectedGenres.isNotEmpty()) {
										val options = runCatching { repo.getFilterOptions() }.getOrNull()
										val matchingTags = options?.availableTags?.filter { tag ->
											selectedGenres.any { g ->
												tag.title.contains(g, ignoreCase = true) || tag.key.contains(g, ignoreCase = true)
											}
										}?.toSet().orEmpty()
										if (matchingTags.isNotEmpty()) {
											MangaListFilter(tags = matchingTags.take(2).toSet())
										} else {
											MangaListFilter(query = selectedGenres.firstOrNull())
										}
									} else {
										MangaListFilter.EMPTY
									}
									repo.getList(0, SortOrder.POPULARITY, filter).take(6)
								}.getOrDefault(emptyList())
							}
						}.awaitAll().flatten().distinctBy { it.id }
					}
				}

				val lastManga = continueDeferred.await()
				val lastProgress = if (lastManga != null) {
					runCatching { historyRepository.getOne(lastManga)?.percent ?: 0f }.getOrDefault(0f)
				} else {
					0f
				}
				val recommended = recommendedDeferred.await()
				val userBased = userBasedDeferred.await()

				_uiState.update {
					it.copy(
						isLoading = false,
						continueReading = lastManga,
						continueProgress = lastProgress,
						recommended = recommended,
						userBased = userBased,
					)
				}
			} catch (e: Exception) {
				_uiState.update {
					it.copy(
						isLoading = false,
						error = e.localizedMessage ?: "Failed to load homepage",
					)
				}
			}
		}
	}
}
