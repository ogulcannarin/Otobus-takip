package com.example.myapplication

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.view.WindowCompat
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.myapplication.ui.MapScreen
import com.example.myapplication.ui.LineMovementsScreen
import com.example.myapplication.ui.SearchScreen
import com.example.myapplication.ui.StopDetailScreen
import com.example.myapplication.ui.ModernBusTrackerApp
import com.example.myapplication.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Status bar ve navigation bar görünümünü iyileştir
        WindowCompat.setDecorFitsSystemWindows(window, false)

        setContent {
            MyApplicationTheme {
                ModernBusTrackerApp()
            }
        }
    }
}

@Composable
fun TransportApp() {
    val navController = rememberNavController()

    // Ana container - Material Design 3 Surface kullanımı
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            containerColor = MaterialTheme.colorScheme.background
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                NavHost(
                    navController = navController,
                    startDestination = "search",
                    modifier = Modifier.fillMaxSize(),
                    // Animasyonlar ekleyelim
                    enterTransition = {
                        slideIntoContainer(
                            towards = AnimatedContentTransitionScope.SlideDirection.Left,
                            animationSpec = tween(300)
                        ) + fadeIn(animationSpec = tween(300))
                    },
                    exitTransition = {
                        slideOutOfContainer(
                            towards = AnimatedContentTransitionScope.SlideDirection.Left,
                            animationSpec = tween(300)
                        ) + fadeOut(animationSpec = tween(300))
                    },
                    popEnterTransition = {
                        slideIntoContainer(
                            towards = AnimatedContentTransitionScope.SlideDirection.Right,
                            animationSpec = tween(300)
                        ) + fadeIn(animationSpec = tween(300))
                    },
                    popExitTransition = {
                        slideOutOfContainer(
                            towards = AnimatedContentTransitionScope.SlideDirection.Right,
                            animationSpec = tween(300)
                        ) + fadeOut(animationSpec = tween(300))
                    }
                ) {
                    // Ana arama ekranı
                    composable("search") {
                        SearchScreen(
                            onOpenStop = { stopId ->
                                navController.navigate("stop/$stopId")
                            },
                            onOpenMap = {
                                navController.navigate("map")
                            },
                            onOpenLines = {
                                navController.navigate("lines/Hat 10")
                            }
                        )
                    }

                    // Harita ekranı
                    composable("map") {
                        MapScreen(
                            onBack = {
                                navController.popBackStack()
                            }
                        )
                    }

                    // Hat hareketleri ekranı
                    composable("lines/{lineName}") { backStackEntry ->
                        val lineName = backStackEntry.arguments?.getString("lineName")
                            ?: "Bilinmeyen Hat"
                        LineMovementsScreen(
                            lineName = lineName,
                            onBack = {
                                navController.popBackStack()
                            }
                        )
                    }

                    // Durak detay ekranı
                    composable("stop/{stopId}") { backStackEntry ->
                        val stopId = backStackEntry.arguments?.getString("stopId")
                            ?: "0"
                        StopDetailScreen(
                            stopId = stopId,
                            onBack = {
                                navController.popBackStack()
                            }
                        )
                    }
                }
            }
        }
    }
}

// Preview fonksiyonunu da güncelleyelim
@Preview(
    showBackground = true,
    name = "Transport App Preview"
)
@Composable
fun TransportAppPreview() {
    MyApplicationTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            val navController = rememberNavController()
            NavHost(
                navController = navController,
                startDestination = "search"
            ) {
                composable("search") {
                    SearchScreen(
                        onOpenStop = {},
                        onOpenMap = {},
                        onOpenLines = {}
                    )
                    }
                composable("map") {
                    MapScreen(onBack = {})
                }
                composable("lines/{lineName}") {
                    LineMovementsScreen(
                        lineName = "Hat 10",
                        onBack = {}
                    )
                }
                composable("stop/{stopId}") {
                    StopDetailScreen(
                        stopId = "123",
                        onBack = {}
                    )
                }
            }
        }
    }
}