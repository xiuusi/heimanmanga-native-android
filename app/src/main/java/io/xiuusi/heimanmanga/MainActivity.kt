package io.xiuusi.heimanmanga

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.xiuusi.heimanmanga.ui.HeimanApp
import io.xiuusi.heimanmanga.ui.reader.ReaderVolumeKeyController

class MainActivity : ComponentActivity() {
    private val readerVolumeKeyController = ReaderVolumeKeyController()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as HeimanApplication
        setContent {
            HeimanApp(
                readerVolumeKeyController = readerVolumeKeyController,
                favoritesRepository = app.favoritesRepository,
                progressStore = app.readingProgressStore,
                progressSaveScope = app.applicationScope,
                historyRepository = app.readingHistoryRepository,
                progressWriteCoordinator = app.progressWriteCoordinator,
                imageCacheRepository = app.imageCacheRepository,
                updateRepository = app.updateRepository,
                onAwaitLegacyImport = app::awaitLegacyImport,
            )
        }
    }

    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean =
        if (readerVolumeKeyController.dispatch(event)) true else super.dispatchKeyEvent(event)
}
