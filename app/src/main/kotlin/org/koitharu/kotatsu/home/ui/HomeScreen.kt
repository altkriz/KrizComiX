package org.koitharu.kotatsu.home.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.parsers.model.Manga
import java.util.Locale

private val CyanAccent = Color(0xFF22D3EE)
private val CoralAccent = Color(0xFFF97316)
private val CardSurface = Color(0xFF1C2026)
private val DeepBg = Color(0xFF111318)

@Composable
fun HomeScreen(
	state: HomeUiState,
	onMangaClick: (Manga) -> Unit,
	onResumeClick: (Manga) -> Unit,
	onSearchClick: () -> Unit,
	onCustomizeClick: () -> Unit,
	onRefreshClick: () -> Unit,
	onToggleGenre: (String?) -> Unit,
	onToggleSource: (String) -> Unit,
	onSavePreferences: (Set<String>, Set<String>) -> Unit,
	onDismissPreferences: () -> Unit,
	modifier: Modifier = Modifier,
) {
	Surface(
		modifier = modifier.fillMaxSize(),
		color = DeepBg,
	) {
		LazyColumn(
			modifier = Modifier.fillMaxSize(),
			contentPadding = PaddingValues(bottom = 112.dp),
			verticalArrangement = Arrangement.spacedBy(16.dp),
		) {
			item {
				HomeHeader(
					onCustomizeClick = onCustomizeClick,
					onSearchClick = onSearchClick,
					onRefreshClick = onRefreshClick,
				)
			}

			state.continueReading?.let { lastManga ->
				item {
					ContinueReadingBanner(
						manga = lastManga,
						progress = state.continueProgress,
						onResumeClick = { onResumeClick(lastManga) },
						onCardClick = { onMangaClick(lastManga) },
					)
				}
			}

			item {
				QuickFilterChips(
					availableGenres = state.availableGenres,
					selectedGenres = state.selectedGenres,
					availableSources = state.availableSources.map { it.name },
					selectedSources = state.selectedSources,
					onToggleGenre = onToggleGenre,
					onToggleSource = onToggleSource,
				)
			}

			if (state.isLoading && state.userBased.isEmpty() && state.recommended.isEmpty()) {
				item {
					Box(
						modifier = Modifier
							.fillMaxWidth()
							.height(220.dp),
						contentAlignment = Alignment.Center,
					) {
						CircularProgressIndicator(color = CyanAccent)
					}
				}
			} else {
				if (state.userBased.isNotEmpty()) {
					item {
						SectionHeader(
							title = "For You",
							actionText = "Customize",
							onActionClick = onCustomizeClick,
						)
						Spacer(modifier = Modifier.height(10.dp))
						MangaCarousel(
							items = state.userBased,
							onMangaClick = onMangaClick,
						)
					}
				}

				if (state.recommended.isNotEmpty()) {
					item {
						SectionHeader(
							title = "Recommended",
							actionText = null,
							onActionClick = {},
						)
					}
					val rows = state.recommended.chunked(2)
					items(rows) { pair ->
						Row(
							modifier = Modifier
								.fillMaxWidth()
								.padding(horizontal = 16.dp),
							horizontalArrangement = Arrangement.spacedBy(12.dp),
						) {
							pair.forEach { manga ->
								RecommendedCompactCard(
									manga = manga,
									onClick = { onMangaClick(manga) },
									modifier = Modifier.weight(1f),
								)
							}
							if (pair.size == 1) {
								Spacer(modifier = Modifier.weight(1f))
							}
						}
					}
				}

				if (state.userBased.isEmpty() && state.recommended.isEmpty()) {
					item {
						Column(
							modifier = Modifier
								.fillMaxWidth()
								.padding(32.dp),
							horizontalAlignment = Alignment.CenterHorizontally,
							verticalArrangement = Arrangement.spacedBy(12.dp),
						) {
							Icon(
								imageVector = Icons.Rounded.AutoAwesome,
								contentDescription = null,
								modifier = Modifier.size(48.dp),
								tint = CyanAccent,
							)
							Text(
								text = state.error ?: "No comics loaded yet",
								style = MaterialTheme.typography.titleMedium,
								color = Color.White,
							)
							Button(
								onClick = onCustomizeClick,
								colors = ButtonDefaults.buttonColors(containerColor = CoralAccent),
							) {
								Text("Select Genres & Sources")
							}
						}
					}
				}
			}
		}

		if (state.showOnboarding) {
			PreferencesDialog(
				availableGenres = state.availableGenres,
				availableSources = state.availableSources.map { it.name },
				initialGenres = state.selectedGenres,
				initialSources = state.selectedSources,
				onSave = onSavePreferences,
				onDismiss = onDismissPreferences,
			)
		}
	}
}

@Composable
private fun HomeHeader(
	onCustomizeClick: () -> Unit,
	onSearchClick: () -> Unit,
	onRefreshClick: () -> Unit,
) {
	Row(
		modifier = Modifier
			.fillMaxWidth()
			.padding(horizontal = 16.dp, vertical = 10.dp),
		horizontalArrangement = Arrangement.SpaceBetween,
		verticalAlignment = Alignment.CenterVertically,
	) {
		Row(
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(10.dp),
		) {
			Image(
				painter = painterResource(id = R.drawable.ic_krizcomix_logo),
				contentDescription = "KrizComix",
				modifier = Modifier
					.size(34.dp)
					.clip(RoundedCornerShape(8.dp)),
				contentScale = ContentScale.Crop,
			)
			Text(
				text = "KrizComix",
				style = MaterialTheme.typography.titleLarge,
				fontWeight = FontWeight.Bold,
				color = Color.White,
			)
		}
		Row(verticalAlignment = Alignment.CenterVertically) {
			Surface(
				onClick = onCustomizeClick,
				shape = CircleShape,
				color = CardSurface,
				border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
			) {
				Row(
					modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
					verticalAlignment = Alignment.CenterVertically,
					horizontalArrangement = Arrangement.spacedBy(6.dp),
				) {
					Icon(
						imageVector = Icons.Rounded.Tune,
						contentDescription = null,
						modifier = Modifier.size(16.dp),
						tint = Color.White,
					)
					Text(
						text = "Customize",
						style = MaterialTheme.typography.labelLarge,
						color = Color.White,
					)
				}
			}
			IconButton(onClick = onSearchClick) {
				Icon(
					imageVector = Icons.Rounded.Search,
					contentDescription = "Search",
					tint = Color.White,
				)
			}
			IconButton(onClick = onRefreshClick) {
				Icon(
					imageVector = Icons.Rounded.Refresh,
					contentDescription = "Refresh",
					tint = Color.White,
				)
			}
		}
	}
}

@Composable
private fun ContinueReadingBanner(
	manga: Manga,
	progress: Float,
	onResumeClick: () -> Unit,
	onCardClick: () -> Unit,
) {
	val percent = (progress * 100).toInt().coerceIn(0, 100)
	Card(
		modifier = Modifier
			.fillMaxWidth()
			.padding(horizontal = 16.dp)
			.height(164.dp)
			.clickable(onClick = onCardClick),
		shape = RoundedCornerShape(18.dp),
		colors = CardDefaults.cardColors(containerColor = CardSurface),
	) {
		Box(modifier = Modifier.fillMaxSize()) {
			AsyncImage(
				model = manga.coverUrl,
				contentDescription = manga.title,
				contentScale = ContentScale.Crop,
				modifier = Modifier
					.align(Alignment.CenterEnd)
					.fillMaxHeight()
					.width(160.dp),
			)
			Box(
				modifier = Modifier
					.fillMaxSize()
					.background(
						Brush.horizontalGradient(
							colors = listOf(
								CardSurface,
								CardSurface.copy(alpha = 0.94f),
								CardSurface.copy(alpha = 0.35f),
							),
						),
					),
			)
			Column(
				modifier = Modifier
					.fillMaxSize()
					.padding(16.dp),
				verticalArrangement = Arrangement.SpaceBetween,
			) {
				Surface(
					shape = CircleShape,
					color = CyanAccent,
				) {
					Text(
						text = "CONTINUE READING",
						modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
						style = MaterialTheme.typography.labelSmall,
						fontWeight = FontWeight.Bold,
						color = DeepBg,
					)
				}
				Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
					Text(
						text = manga.title,
						style = MaterialTheme.typography.titleMedium,
						fontWeight = FontWeight.Bold,
						color = Color.White,
						maxLines = 1,
						overflow = TextOverflow.Ellipsis,
						modifier = Modifier.fillMaxWidth(0.7f),
					)
					Text(
						text = "${manga.source.name} • $percent%",
						style = MaterialTheme.typography.bodySmall,
						color = Color.White.copy(alpha = 0.75f),
					)
					LinearProgressIndicator(
						progress = { progress.coerceIn(0f, 1f) },
						modifier = Modifier
							.fillMaxWidth(0.62f)
							.height(5.dp)
							.clip(CircleShape),
						color = CyanAccent,
						trackColor = Color.White.copy(alpha = 0.18f),
					)
				}
				Button(
					onClick = onResumeClick,
					shape = CircleShape,
					colors = ButtonDefaults.buttonColors(
						containerColor = CoralAccent,
						contentColor = Color.White,
					),
					contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
					modifier = Modifier.height(34.dp),
				) {
					Icon(
						imageVector = Icons.Rounded.PlayArrow,
						contentDescription = null,
						modifier = Modifier.size(18.dp),
					)
					Spacer(modifier = Modifier.width(4.dp))
					Text(
						text = "Resume",
						style = MaterialTheme.typography.labelLarge,
						fontWeight = FontWeight.SemiBold,
					)
				}
			}
		}
	}
}

@Composable
private fun QuickFilterChips(
	availableGenres: List<String>,
	selectedGenres: Set<String>,
	availableSources: List<String>,
	selectedSources: Set<String>,
	onToggleGenre: (String?) -> Unit,
	onToggleSource: (String) -> Unit,
) {
	Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
		LazyRow(
			contentPadding = PaddingValues(horizontal = 16.dp),
			horizontalArrangement = Arrangement.spacedBy(8.dp),
		) {
			item {
				val allSelected = selectedGenres.isEmpty()
				FilterChip(
					selected = allSelected,
					onClick = { onToggleGenre(null) },
					label = { Text("All") },
					shape = CircleShape,
					colors = FilterChipDefaults.filterChipColors(
						selectedContainerColor = CyanAccent,
						selectedLabelColor = DeepBg,
						containerColor = CardSurface,
						labelColor = Color.White,
					),
				)
			}
			items(availableGenres) { genre ->
				val selected = genre in selectedGenres
				FilterChip(
					selected = selected,
					onClick = { onToggleGenre(genre) },
					label = { Text(genre) },
					shape = CircleShape,
					colors = FilterChipDefaults.filterChipColors(
						selectedContainerColor = CyanAccent,
						selectedLabelColor = DeepBg,
						containerColor = CardSurface,
						labelColor = Color.White,
					),
				)
			}
		}
		if (availableSources.isNotEmpty()) {
			LazyRow(
				contentPadding = PaddingValues(horizontal = 16.dp),
				horizontalArrangement = Arrangement.spacedBy(8.dp),
			) {
				items(availableSources.take(12)) { sourceName ->
					val selected = sourceName in selectedSources
					FilterChip(
						selected = selected,
						onClick = { onToggleSource(sourceName) },
						label = { Text(sourceName) },
						shape = CircleShape,
						colors = FilterChipDefaults.filterChipColors(
							selectedContainerColor = CoralAccent.copy(alpha = 0.2f),
							selectedLabelColor = CoralAccent,
							containerColor = CardSurface,
							labelColor = Color.White.copy(alpha = 0.85f),
						),
						border = FilterChipDefaults.filterChipBorder(
							enabled = true,
							selected = selected,
							selectedBorderColor = CoralAccent,
							borderColor = Color.White.copy(alpha = 0.14f),
						),
					)
				}
			}
		}
	}
}

@Composable
private fun SectionHeader(
	title: String,
	actionText: String?,
	onActionClick: () -> Unit,
) {
	Row(
		modifier = Modifier
			.fillMaxWidth()
			.padding(horizontal = 16.dp),
		horizontalArrangement = Arrangement.SpaceBetween,
		verticalAlignment = Alignment.CenterVertically,
	) {
		Text(
			text = title,
			style = MaterialTheme.typography.titleLarge,
			fontWeight = FontWeight.Bold,
			color = Color.White,
		)
		if (actionText != null) {
			Text(
				text = actionText,
				style = MaterialTheme.typography.labelLarge,
				color = CyanAccent,
				modifier = Modifier.clickable(onClick = onActionClick),
			)
		}
	}
}

@Composable
private fun MangaCarousel(
	items: List<Manga>,
	onMangaClick: (Manga) -> Unit,
) {
	LazyRow(
		contentPadding = PaddingValues(horizontal = 16.dp),
		horizontalArrangement = Arrangement.spacedBy(12.dp),
	) {
		items(items, key = { it.id }) { manga ->
			MangaCard(
				manga = manga,
				onClick = { onMangaClick(manga) },
			)
		}
	}
}

@Composable
private fun MangaCard(
	manga: Manga,
	onClick: () -> Unit,
) {
	Card(
		modifier = Modifier
			.width(136.dp)
			.clickable(onClick = onClick),
		shape = RoundedCornerShape(14.dp),
		colors = CardDefaults.cardColors(containerColor = CardSurface),
	) {
		Column {
			Box(
				modifier = Modifier
					.fillMaxWidth()
					.aspectRatio(0.72f)
					.clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
					.background(Color(0xFF262B33)),
			) {
				AsyncImage(
					model = manga.coverUrl,
					contentDescription = manga.title,
					contentScale = ContentScale.Crop,
					modifier = Modifier.fillMaxSize(),
				)
				Surface(
					modifier = Modifier
						.align(Alignment.TopStart)
						.padding(6.dp),
					shape = CircleShape,
					color = Color.Black.copy(alpha = 0.65f),
				) {
					Text(
						text = manga.source.name,
						modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
						fontSize = 10.sp,
						color = Color.White,
						maxLines = 1,
					)
				}
				if (manga.rating > 0f) {
					Surface(
						modifier = Modifier
							.align(Alignment.TopEnd)
							.padding(6.dp),
						shape = CircleShape,
						color = Color.Black.copy(alpha = 0.65f),
					) {
						Row(
							modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
							verticalAlignment = Alignment.CenterVertically,
							horizontalArrangement = Arrangement.spacedBy(2.dp),
						) {
							Icon(
								imageVector = Icons.Rounded.Star,
								contentDescription = null,
								tint = Color(0xFFFACC15),
								modifier = Modifier.size(11.dp),
							)
							Text(
								text = String.format(Locale.US, "%.1f", manga.rating * 5f),
								fontSize = 10.sp,
								color = Color.White,
							)
						}
					}
				}
			}
			Column(modifier = Modifier.padding(8.dp)) {
				Text(
					text = manga.title,
					style = MaterialTheme.typography.bodyMedium,
					fontWeight = FontWeight.Medium,
					color = Color.White,
					maxLines = 2,
					overflow = TextOverflow.Ellipsis,
				)
			}
		}
	}
}

@Composable
private fun RecommendedCompactCard(
	manga: Manga,
	onClick: () -> Unit,
	modifier: Modifier = Modifier,
) {
	Card(
		modifier = modifier
			.height(82.dp)
			.clickable(onClick = onClick),
		shape = RoundedCornerShape(14.dp),
		colors = CardDefaults.cardColors(containerColor = CardSurface),
	) {
		Row(
			modifier = Modifier
				.fillMaxSize()
				.padding(8.dp),
			horizontalArrangement = Arrangement.spacedBy(10.dp),
			verticalAlignment = Alignment.CenterVertically,
		) {
			AsyncImage(
				model = manga.coverUrl,
				contentDescription = manga.title,
				contentScale = ContentScale.Crop,
				modifier = Modifier
					.size(64.dp)
					.clip(RoundedCornerShape(10.dp))
					.background(Color(0xFF262B33)),
			)
			Column(
				modifier = Modifier.weight(1f),
				verticalArrangement = Arrangement.spacedBy(6.dp),
			) {
				Text(
					text = manga.title,
					style = MaterialTheme.typography.bodyMedium,
					fontWeight = FontWeight.SemiBold,
					color = Color.White,
					maxLines = 2,
					overflow = TextOverflow.Ellipsis,
				)
				Surface(
					shape = CircleShape,
					color = Color.White.copy(alpha = 0.08f),
				) {
					Text(
						text = manga.source.name,
						modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
						fontSize = 10.sp,
						color = CyanAccent,
						maxLines = 1,
						overflow = TextOverflow.Ellipsis,
					)
				}
			}
		}
	}
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PreferencesDialog(
	availableGenres: List<String>,
	availableSources: List<String>,
	initialGenres: Set<String>,
	initialSources: Set<String>,
	onSave: (Set<String>, Set<String>) -> Unit,
	onDismiss: () -> Unit,
) {
	var selectedGenres by remember(initialGenres) { mutableStateOf(initialGenres) }
	var selectedSources by remember(initialSources) { mutableStateOf(initialSources) }

	AlertDialog(
		onDismissRequest = onDismiss,
		containerColor = CardSurface,
		titleContentColor = Color.White,
		textContentColor = Color.White,
		title = {
			Text(
				text = "Personalize Your Feed",
				fontWeight = FontWeight.Bold,
			)
		},
		text = {
			Column(
				modifier = Modifier
					.fillMaxWidth()
					.verticalScroll(rememberScrollState()),
				verticalArrangement = Arrangement.spacedBy(12.dp),
			) {
				Text(
					text = "Select Genres & Categories",
					style = MaterialTheme.typography.titleSmall,
					fontWeight = FontWeight.SemiBold,
				)
				FlowRow(
					horizontalArrangement = Arrangement.spacedBy(8.dp),
					verticalArrangement = Arrangement.spacedBy(6.dp),
				) {
					availableGenres.forEach { genre ->
						val selected = genre in selectedGenres
						FilterChip(
							selected = selected,
							onClick = {
								selectedGenres = if (selected) {
									selectedGenres - genre
								} else {
									selectedGenres + genre
								}
							},
							label = { Text(genre) },
							leadingIcon = if (selected) {
								{
									Icon(
										imageVector = Icons.Rounded.Check,
										contentDescription = null,
										modifier = Modifier.size(16.dp),
									)
								}
							} else {
								null
							},
						)
					}
				}

				if (availableSources.isNotEmpty()) {
					Spacer(modifier = Modifier.height(4.dp))
					Text(
						text = "Select Sources",
						style = MaterialTheme.typography.titleSmall,
						fontWeight = FontWeight.SemiBold,
					)
					FlowRow(
						horizontalArrangement = Arrangement.spacedBy(8.dp),
						verticalArrangement = Arrangement.spacedBy(6.dp),
					) {
						availableSources.take(20).forEach { sourceName ->
							val selected = sourceName in selectedSources
							FilterChip(
								selected = selected,
								onClick = {
									selectedSources = if (selected) {
										selectedSources - sourceName
									} else {
										selectedSources + sourceName
									}
								},
								label = { Text(sourceName) },
								leadingIcon = if (selected) {
									{
										Icon(
											imageVector = Icons.Rounded.Check,
											contentDescription = null,
											modifier = Modifier.size(16.dp),
										)
									}
								} else {
									null
								},
							)
						}
					}
				}
			}
		},
		confirmButton = {
			Button(
				onClick = { onSave(selectedGenres, selectedSources) },
				colors = ButtonDefaults.buttonColors(containerColor = CoralAccent),
			) {
				Text("Save & Explore")
			}
		},
		dismissButton = {
			TextButton(onClick = onDismiss) {
				Text("Skip", color = CyanAccent)
			}
		},
	)
}
