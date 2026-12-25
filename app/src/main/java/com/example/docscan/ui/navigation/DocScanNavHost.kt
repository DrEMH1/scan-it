package com.example.docscan.ui.navigation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.docscan.ui.camera.CameraScreen
import com.example.docscan.ui.editor.CropEditorScreen
import com.example.docscan.ui.editor.FilterEditorScreen
import com.example.docscan.ui.home.HomeScreen
import com.example.docscan.ui.pages.PageManagementScreen
import com.example.docscan.ui.session.ScanSessionViewModel

object Routes {
    const val HOME = "home"
    const val CAMERA = "camera"
    const val CROP = "crop/{sourceUri}?pageId={pageId}"
    const val FILTERS = "filters/{pageId}"
    const val PAGES = "pages?documentId={documentId}"

    fun crop(sourceUri: String, pageId: String = "") =
        "crop/${Uri.encode(sourceUri)}?pageId=${Uri.encode(pageId)}"

    fun filters(pageId: String) = "filters/$pageId"
    fun pages(documentId: String = "") = "pages?documentId=${Uri.encode(documentId)}"
}

private fun NavHostController.returnToPages(documentId: String = "") {
    if (!popBackStack(Routes.PAGES, inclusive = false)) {
        navigate(Routes.pages(documentId)) { popUpTo(Routes.HOME) }
    }
}

@Composable
fun DocScanNavHost() {
    val navController = rememberNavController()
    val scanSession: ScanSessionViewModel = hiltViewModel()

    NavHost(navController = navController, startDestination = Routes.HOME) {

        composable(Routes.HOME) {
            HomeScreen(
                onScan = {
                    scanSession.startNewSession()
                    navController.navigate(Routes.CAMERA)
                },
                onImportGallery = { uris ->
                    scanSession.startNewSession()
                    val first = scanSession.enqueueGalleryImports(uris)
                    if (first != null) navController.navigate(Routes.crop(first))
                },
                onEditDocument = { id -> navController.navigate(Routes.pages(id)) }
            )
        }

        composable(Routes.CAMERA) {
            CameraScreen(
                onAutoCropped = { pageId -> navController.navigate(Routes.filters(pageId)) },
                onOpenManualCrop = { uri -> navController.navigate(Routes.crop(uri.toString())) },
                onGalleryPicked = { uris ->
                    val first = scanSession.enqueueGalleryImports(uris)
                    if (first != null) navController.navigate(Routes.crop(first))
                },
                onOpenPages = { navController.returnToPages() },
                onClose = {
                    if (scanSession.hasPages()) navController.returnToPages()
                    else navController.popBackStack()
                }
            )
        }

        composable(
            Routes.CROP,
            arguments = listOf(
                navArgument("sourceUri") { type = NavType.StringType },
                navArgument("pageId") {
                    type = NavType.StringType
                    defaultValue = ""
                }
            )
        ) {
            CropEditorScreen(
                onPageCropped = { pageId ->
                    navController.navigate(Routes.filters(pageId)) {
                        popUpTo(Routes.CROP) { inclusive = true }
                    }
                },
                onBack = {
                    scanSession.clearImports()
                    navController.popBackStack()
                }
            )
        }

        composable(
            Routes.FILTERS,
            arguments = listOf(navArgument("pageId") { type = NavType.StringType })
        ) {
            FilterEditorScreen(
                onRecrop = { sourcePath, pageId ->
                    navController.navigate(Routes.crop(Uri.fromFile(java.io.File(sourcePath)).toString(), pageId))
                },
                onDone = {
                    val next = scanSession.nextImport()
                    if (next != null) {
                        navController.navigate(Routes.crop(next)) {
                            popUpTo(Routes.FILTERS) { inclusive = true }
                        }
                    } else {
                        navController.returnToPages()
                    }
                },
                onBack = {
                    scanSession.clearImports()
                    navController.returnToPages()
                }
            )
        }

        composable(
            Routes.PAGES,
            arguments = listOf(
                navArgument("documentId") {
                    type = NavType.StringType
                    defaultValue = ""
                }
            )
        ) {
            PageManagementScreen(
                onAddWithCamera = { navController.navigate(Routes.CAMERA) },
                onEditPage = { pageId -> navController.navigate(Routes.filters(pageId)) },
                onStartCrop = { uri -> navController.navigate(Routes.crop(uri)) },
                onFinished = { navController.popBackStack(Routes.HOME, inclusive = false) },
                onBack = { navController.popBackStack() }
            )
        }
    }
}
