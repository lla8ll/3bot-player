package dev.bot3.player

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.tv.material3.Surface
import dev.bot3.player.data.library.PlaybackTarget
import dev.bot3.player.ui.home.HomeScreen
import dev.bot3.player.ui.home.HomeViewModel
import dev.bot3.player.ui.library.FavoritesScreen
import dev.bot3.player.ui.library.HistoryScreen
import dev.bot3.player.ui.library.LibraryViewModel
import dev.bot3.player.ui.login.LoginScreen
import dev.bot3.player.ui.login.LoginViewModel
import dev.bot3.player.ui.player.PlayerScreen
import dev.bot3.player.ui.search.SearchScreen
import dev.bot3.player.ui.search.SearchViewModel
import dev.bot3.player.ui.series.SeriesDetailScreen
import dev.bot3.player.ui.series.SeriesDetailViewModel
import dev.bot3.player.ui.theme.Bot3Colors
import dev.bot3.player.ui.theme.ThreeBotPlayerTheme

object Routes {
    const val LOGIN = "login"
    const val HOME = "home"
    const val SERIES = "series/{seriesId}"
    const val PLAYER = "player"
    const val SEARCH = "search"
    const val FAVORITES = "favorites"
    const val HISTORY = "history"

    fun series(seriesId: Int) = "series/$seriesId"
}

class MainActivity : ComponentActivity() {

    private val container: AppContainer
        get() = (application as ThreeBotPlayerApp).container

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val appContainer = container

        setContent {
            ThreeBotPlayerTheme {
                Surface(
                    modifier = Modifier.fillMaxSize().background(Bot3Colors.Navy)
                ) {
                    val navController = rememberNavController()

                    val homeViewModel: HomeViewModel = viewModel(
                        factory = factory {
                            HomeViewModel(appContainer.sessionRepository, appContainer.libraryRepository)
                        }
                    )
                    val libraryViewModel: LibraryViewModel = viewModel(
                        factory = factory { LibraryViewModel(appContainer.libraryRepository) }
                    )
                    val searchViewModel: SearchViewModel = viewModel(
                        factory = factory { SearchViewModel(appContainer.sessionRepository) }
                    )

                    val play: (PlaybackTarget) -> Unit = { target ->
                        if (target.type == dev.bot3.player.data.xtream.ContentType.SERIES && target.episodeNumber == null) {
                            target.seriesId?.let { navController.navigate(Routes.series(it)) }
                        } else {
                            appContainer.pendingPlayback.value = target
                            navController.navigate(Routes.PLAYER)
                        }
                    }

                    NavHost(navController = navController, startDestination = Routes.LOGIN) {
                        composable(Routes.LOGIN) {
                            LoginScreen(
                                viewModel = viewModel<LoginViewModel>(factory = factory { LoginViewModel(appContainer.sessionRepository) }),
                                onLoggedIn = {
                                    navController.navigate(Routes.HOME) {
                                        popUpTo(Routes.LOGIN) { inclusive = true }
                                    }
                                }
                            )
                        }
                        composable(Routes.HOME) {
                            HomeScreen(
                                viewModel = homeViewModel,
                                onPlay = play,
                                onOpenSeries = { navController.navigate(Routes.series(it)) },
                                onOpenSearch = { navController.navigate(Routes.SEARCH) },
                                onOpenFavorites = { navController.navigate(Routes.FAVORITES) },
                                onOpenHistory = { navController.navigate(Routes.HISTORY) },
                                onLoggedOut = {
                                    appContainer.pendingPlayback.value = null
                                    navController.navigate(Routes.LOGIN) {
                                        popUpTo(Routes.HOME) { inclusive = true }
                                    }
                                }
                            )
                        }
                        composable(
                            Routes.SERIES,
                            arguments = listOf(navArgument("seriesId") { type = NavType.IntType })
                        ) { backStackEntry ->
                            val seriesId = backStackEntry.arguments?.getInt("seriesId") ?: 0
                            val detailViewModel: SeriesDetailViewModel = viewModel(
                                factory = factory { SeriesDetailViewModel(appContainer.sessionRepository) }
                            )
                            SeriesDetailScreen(
                                seriesId = seriesId,
                                viewModel = detailViewModel,
                                onPlay = play
                            )
                        }
                        composable(Routes.PLAYER) {
                            val target by appContainer.pendingPlayback.collectAsState()
                            val current = target
                            if (current != null) {
                                PlayerScreen(
                                    container = appContainer,
                                    target = current,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                        }
                        composable(Routes.SEARCH) {
                            SearchScreen(
                                viewModel = searchViewModel,
                                onPlay = play,
                                onOpenSeries = { navController.navigate(Routes.series(it)) }
                            )
                        }
                        composable(Routes.FAVORITES) {
                            FavoritesScreen(
                                viewModel = libraryViewModel,
                                onPlay = play,
                                onOpenSeries = { navController.navigate(Routes.series(it)) }
                            )
                        }
                        composable(Routes.HISTORY) {
                            HistoryScreen(
                                viewModel = libraryViewModel,
                                onPlay = play
                            )
                        }
                    }
                }
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T : ViewModel> factory(create: () -> T): ViewModelProvider.Factory =
        object : ViewModelProvider.Factory {
            override fun <VM : ViewModel> create(modelClass: Class<VM>): VM = create() as VM
        }
}
