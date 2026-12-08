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
import sk.tvadovic.stvr.tv.ui.GenreScreen
import sk.tvadovic.stvr.tv.ui.HomeScreen
import sk.tvadovic.stvr.tv.ui.SearchScreen
import sk.tvadovic.stvr.tv.ui.ShowScreen
import sk.tvadovic.stvr.tv.ui.StvrTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Favorites.init(this)
        setContent {
            StvrTheme {
                val nav = rememberNavController()
                val openShow = { show: Show ->
                    nav.navigate("show/${show.id}?title=${Uri.encode(show.title)}&image=${Uri.encode(show.image)}")
                }
                val openGenre = { path: String, title: String ->
                    nav.navigate("genre?path=${Uri.encode(path)}&title=${Uri.encode(title)}")
                }
                NavHost(navController = nav, startDestination = "home") {
                    composable("home") {
                        HomeScreen(
                            onLive = { channel, name -> startActivity(PlayerActivity.live(this@MainActivity, channel, name)) },
                            onShow = openShow,
                            onGenre = openGenre,
                            onSearch = { nav.navigate("search") },
                        )
                    }
                    composable(
                        "genre?path={path}&title={title}",
                        arguments = listOf(
                            navArgument("path") { type = NavType.StringType; defaultValue = "" },
                            navArgument("title") { type = NavType.StringType; defaultValue = "" },
                        ),
                    ) { entry ->
                        GenreScreen(
                            path = entry.arguments?.getString("path").orEmpty(),
                            title = entry.arguments?.getString("title").orEmpty(),
                            onGenre = openGenre,
                            onShow = openShow,
                        )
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
                            onEpisode = { episode ->
                                startActivity(PlayerActivity.archive(this@MainActivity, episode.id, episode.name))
                            },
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
