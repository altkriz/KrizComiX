package org.koitharu.kotatsu.home.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import android.os.Build
import dagger.hilt.android.AndroidEntryPoint
import org.koitharu.kotatsu.core.nav.router

@AndroidEntryPoint
class HomeFragment : Fragment() {

	private val viewModel by viewModels<HomeViewModel>()

	override fun onCreateView(
		inflater: LayoutInflater,
		container: ViewGroup?,
		savedInstanceState: Bundle?,
	): View = ComposeView(requireContext()).apply {
		setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
		setContent {
			val darkTheme = isSystemInDarkTheme()
			val colorScheme = when {
				Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
					if (darkTheme) dynamicDarkColorScheme(requireContext()) else dynamicLightColorScheme(requireContext())
				}
				darkTheme -> darkColorScheme()
				else -> lightColorScheme()
			}
			MaterialTheme(colorScheme = colorScheme) {
				val state by viewModel.uiState.collectAsState()
				HomeScreen(
					state = state,
					onMangaClick = { manga -> router.openDetails(manga) },
					onResumeClick = { manga -> router.openDetails(manga) },
					onSearchClick = { router.openSearch("") },
					onCustomizeClick = viewModel::openPreferences,
					onRefreshClick = viewModel::refresh,
					onToggleGenre = viewModel::toggleGenre,
					onToggleSource = viewModel::toggleSource,
					onSavePreferences = viewModel::savePreferences,
					onDismissPreferences = viewModel::dismissPreferences,
				)
			}
		}
	}
}
