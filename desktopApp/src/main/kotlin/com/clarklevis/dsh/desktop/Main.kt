package com.clarklevis.dsh.desktop

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.clarklevis.dsh.desktop.platform.DesktopImages
import com.clarklevis.dsh.desktop.ui.AppRoot
import java.awt.Dimension
import java.awt.datatransfer.DataFlavor
import java.awt.dnd.DnDConstants
import java.awt.dnd.DropTarget
import java.awt.dnd.DropTargetAdapter
import java.awt.dnd.DropTargetDropEvent
import java.io.File

fun main() = application {
    val smokeEnv = remember { SmokeEnv.fromEnv() }
    val controller = remember {
        if (smokeEnv != null) seedSmokeConfig(smokeEnv)
        DesktopAppController()
    }
    val windowState = rememberWindowState(width = 1320.dp, height = 860.dp, placement = WindowPlacement.Floating)
    val icon = remember {
        DesktopImages.loadResource("brand/app-icon.png")?.let { DesktopImages.decode(it) }?.let(::BitmapPainter)
    }
    Window(
        onCloseRequest = {
            controller.dispose()
            exitApplication()
        },
        title = "Whaleness Desktop",
        icon = icon,
        state = windowState
    ) {
        LaunchedEffect(Unit) {
            window.minimumSize = Dimension(980, 640)
        }
        DisposableEffect(Unit) {
            val content = window.contentPane
            val dropTarget = DropTarget(
                content,
                DnDConstants.ACTION_COPY,
                object : DropTargetAdapter() {
                    override fun drop(event: DropTargetDropEvent) {
                        event.acceptDrop(DnDConstants.ACTION_COPY)
                        val dropped = runCatching {
                            val transferable = event.transferable
                            if (!transferable.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) return@runCatching emptyList<File>()
                            @Suppress("UNCHECKED_CAST")
                            val list = transferable.getTransferData(DataFlavor.javaFileListFlavor) as? List<File>
                            list.orEmpty()
                        }.getOrDefault(emptyList())
                        event.dropComplete(true)
                        if (dropped.isNotEmpty()) controller.handleDroppedFiles(dropped)
                    }
                },
                true
            )
            content.dropTarget = dropTarget
            onDispose {
                content.dropTarget = null
                controller.dispose()
            }
        }
        if (smokeEnv != null) {
            LaunchedEffect(Unit) {
                runSmokeScenario(smokeEnv, controller, window) { exitApplication() }
            }
        }
        AppRoot(controller)
    }
}
