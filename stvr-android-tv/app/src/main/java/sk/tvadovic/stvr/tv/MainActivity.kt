package sk.tvadovic.stvr.tv

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import sk.tvadovic.stvr.core.Show
import sk.tvadovic.stvr.tv.player.PlayerActivity
import androidx.compose.ui.res.stringResource
import sk.tvadovic.stvr.tv.ui.Browse
import sk.tvadovic.stvr.tv.ui.BrowseScreen
import sk.tvadovic.stvr.tv.ui.CalendarScreen
import sk.tvadovic.stvr.tv.ui.GenreScreen
import sk.tvadovic.stvr.tv.ui.HomeScreen
import sk.tvadovic.stvr.tv.ui.SearchScreen
import sk.tvadovic.stvr.tv.ui.ShowScreen
import sk.tvadovic.stvr.tv.ui.StvrTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            StvrTheme {
                val nav = rememberNavController()
                val openShow = { show: Show ->
                    nav.navigate("show/${show.id}?title=${Uri.encode(show.title)}&image=${Uri.encode(show.image)}")
                }
                val openGenre = { path: String, title: String ->
                    nav.navigate("genre?path=${Uri.encode(path)}&title=${Uri.encode(title)}")
                }
                val openFilteredGenre = { path: String, title: String, filter: String ->
                    nav.navigate(
                        "genre?path=${Uri.encode(path)}&title=${Uri.encode(title)}&filter=${Uri.encode(filter)}",
                    )
                }
                val play = { episode: SavedEpisode -> startActivity(PlayerActivity.archive(this@MainActivity, episode)) }
                NavHost(navController = nav, startDestination = "home") {
                    composable("home") {
                        HomeScreen(
                            onLive = { channel, name -> startActivity(PlayerActivity.live(this@MainActivity, channel, name)) },
                            onShow = openShow,
                            onGenre = openGenre,
                            onSearch = { nav.navigate("search") },
                            onEpisode = play,
                            onCalendar = { nav.navigate("calendar") },
                            onBrowse = { nav.navigate("browse/${it.name}") },
                        )
                    }
                    composable(
                        "genre?path={path}&title={title}&filter={filter}",
                        arguments = listOf(
                            navArgument("path") { type = NavType.StringType; defaultValue = "" },
                            navArgument("title") { type = NavType.StringType; defaultValue = "" },
                            navArgument("filter") { type = NavType.StringType; defaultValue = "" },
                        ),
                    ) { entry ->
                        GenreScreen(
                            path = entry.arguments?.getString("path").orEmpty(),
                            title = entry.arguments?.getString("title").orEmpty(),
                            onGenre = openGenre,
                            onShow = openShow,
                            filter = entry.arguments?.getString("filter").orEmpty(),
                        )
                    }
                    composable("calendar") {
                        CalendarScreen(onEpisode = play)
                    }
                    composable("browse/{kind}", arguments = listOf(navArgument("kind") { type = NavType.StringType })) { entry ->
                        val browse = Browse.entries.firstOrNull { it.name == entry.arguments?.getString("kind") } ?: Browse.LETTERS
                        val title = stringResource(
                            when (browse) {
                                Browse.LETTERS -> R.string.letters
                                Browse.CHANNELS -> R.string.channels
                                Browse.KIDS -> R.string.kids
                                Browse.EU -> R.string.eu
                            },
                        )
                        BrowseScreen(browse, title, onShow = openShow, onGenre = openFilteredGenre)
                    }
                    composable(
                        "show/{id}?title={title}&image={image}",
                        arguments = listOf(
                            navArgument("id") { type = NavType.StringType },
                            navArgument("title") { type = NavType.StringType; defaultValue = "" },
                            navArgument("image") { type = NavType.StringType; defaultValue = "" },
                        ),
                    ) { entry ->
                        ShowScreen(
                            showId = entry.arguments?.getString("id").orEmpty(),
                            title = entry.arguments?.getString("title").orEmpty(),
                            image = entry.arguments?.getString("image").orEmpty(),
                            onEpisode = play,
                        )
                    }
                    composable("search") {
                        SearchScreen(onShow = openShow)
                    }
                }
            }
        }
    }
}
