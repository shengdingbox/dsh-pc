package com.clarklevis.dsh.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clarklevis.dsh.desktop.AppModal
import com.clarklevis.dsh.desktop.DesktopAppController
import com.clarklevis.dsh.desktop.util.methodLabel
import com.clarklevis.dsh.shared.gateway.GatewayConnectionState

@Composable
fun AppRoot(controller: DesktopAppController) {
    val palette = resolvePalette(controller.settings.theme)
    val colorScheme = if (palette.dark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            surface = palette.surfaceRaised,
            onSurface = palette.text,
            background = palette.bgTop,
            onBackground = palette.text,
            outline = palette.border
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            surface = palette.surfaceRaised,
            onSurface = palette.text,
            background = palette.bgTop,
            onBackground = palette.text,
            outline = palette.border
        )
    }
    CompositionLocalProvider(LocalPalette provides palette) {
        MaterialTheme(colorScheme = colorScheme, typography = appTypography()) {
            LaunchedEffect(Unit) { controller.autoConnectIfNeeded() }
            val density = LocalDensity.current
            val fontScale = (controller.settings.fontSize.coerceIn(85, 140) / 100f)
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                Box(Modifier.fillMaxSize()) {
                    AmbientBackground(palette)
                    Column(Modifier.fillMaxSize()) {
                        TopBar(controller, palette)
                        Row(
                            Modifier.fillMaxSize().padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Sidebar(controller, palette)
                            GlassSurface(Modifier.weight(1f).fillMaxHeight(), palette) {
                                Box(Modifier.fillMaxSize()) {
                                    when {
                                        controller.profiles.isEmpty() -> OnboardingScreen(controller, palette)
                                        controller.selectedSessionId == null -> WelcomeScreen(controller, palette)
                                        else -> ChatScreen(controller, palette)
                                    }
                                }
                            }
                        }
                    }
                    ToastOverlay(controller, palette, Modifier.align(Alignment.BottomEnd))
                    ModalOverlay(controller, palette)
                }
            }
        }
    }
}

@Composable
private fun TopBar(controller: DesktopAppController, palette: AppPalette) {
    Row(
        Modifier.fillMaxWidth().height(46.dp).padding(start = 20.dp, end = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ResourceImage("brand/app-icon.png", Modifier.size(22.dp))
        Spacer(Modifier.width(8.dp))
        Text("whaleness", color = palette.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(8.dp))
        BrandBadge(palette)
        Spacer(Modifier.weight(1f))
        val state = controller.gatewayState
        val profile = controller.activeProfile
        if (profile != null && state.connection != GatewayConnectionState.DISCONNECTED) {
            val dot: androidx.compose.ui.graphics.Color
            val text: String
            when (state.connection) {
                GatewayConnectionState.CONNECTED -> {
                    dot = palette.success
                    text = "${profile.profile.displayName} · ${methodLabel(state.endpoint)}"
                }
                GatewayConnectionState.CONNECTING, GatewayConnectionState.AUTHENTICATING -> {
                    dot = palette.warning
                    text = "正在连接…"
                }
                GatewayConnectionState.FAILED -> {
                    dot = palette.danger
                    text = "连接中断，正在重连"
                }
                else -> {
                    dot = palette.subtle
                    text = "未连接"
                }
            }
            val shape = RoundedCornerShape(99.dp)
            Row(
                Modifier.clip(shape).background(palette.surface).border(1.dp, palette.border, shape)
                    .padding(horizontal = 11.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusDot(dot, size = 7.dp)
                Spacer(Modifier.width(7.dp))
                Text(text, color = palette.muted, fontSize = 11.sp, maxLines = 1)
            }
        }
    }
}

@Composable
private fun ToastOverlay(controller: DesktopAppController, palette: AppPalette, modifier: Modifier = Modifier) {
    Column(
        modifier.padding(end = 20.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
        horizontalAlignment = Alignment.End
    ) {
        controller.toasts.forEach { toast ->
            val dotColor = when (toast.kind) {
                "error" -> palette.danger
                "success" -> palette.success
                else -> palette.accent
            }
            val shape = RoundedCornerShape(13.dp)
            Row(
                Modifier.widthIn(max = 420.dp).clip(shape).background(palette.surfaceRaised)
                    .border(1.dp, palette.borderStrong, shape)
                    .clickable { controller.dismissToast(toast.id) }
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.Top
            ) {
                Box(Modifier.padding(top = 5.dp)) { StatusDot(dotColor, size = 8.dp) }
                Spacer(Modifier.width(9.dp))
                Text(toast.text, color = palette.text, fontSize = 12.sp, lineHeight = 19.sp)
            }
        }
    }
}

@Composable
private fun ModalOverlay(controller: DesktopAppController, palette: AppPalette) {
    val modal = controller.modal ?: return
    val scrimInteraction = remember { MutableInteractionSource() }
    val cardInteraction = remember { MutableInteractionSource() }
    Box(
        Modifier.fillMaxSize().background(palette.scrim)
            .clickable(interactionSource = scrimInteraction, indication = null) { controller.closeModal() },
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.clickable(interactionSource = cardInteraction, indication = null) { }) {
            when (modal) {
                is AppModal.Hosts -> HostsDialog(controller, palette, modal)
                is AppModal.NewSession -> NewSessionDialog(controller, palette, modal)
                is AppModal.RenameSession -> RenameDialog(
                    title = "重命名会话",
                    initial = modal.value,
                    error = modal.error,
                    placeholder = "输入新的会话标题",
                    palette = palette,
                    onCancel = { controller.closeModal() },
                    onConfirm = { controller.confirmRenameSession(it) }
                )
                is AppModal.RenameProfile -> RenameDialog(
                    title = "重命名主机",
                    initial = modal.value,
                    error = null,
                    placeholder = "输入便于识别的主机别名（留空恢复默认名称）",
                    palette = palette,
                    onCancel = { controller.closeModal() },
                    onConfirm = {
                        controller.renameProfile(modal.profileId, it)
                    }
                )
                is AppModal.Settings -> SettingsDialog(controller, palette)
                is AppModal.Trajectory -> TrajectoryDialog(controller, palette, modal)
                is AppModal.WorkspaceChanges -> WorkspaceChangesDialog(controller, palette, modal)
                is AppModal.WorkspaceFiles -> WorkspaceFilesDialog(controller, palette, modal)
                is AppModal.Gallery -> GalleryDialog(controller, palette, modal)
                is AppModal.SessionGallery -> SessionGalleryDialog(controller, palette, modal)
                is AppModal.Plugins -> PluginsDialog(controller, palette)
                is AppModal.PluginDetail -> PluginDetailDialog(controller, palette, modal)
                is AppModal.Schedules -> SchedulesDialog(controller, palette)
                is AppModal.ScheduleEdit -> ScheduleEditDialog(controller, palette, modal)
                is AppModal.ImagePreview -> ImagePreviewDialog(modal.bitmap)
            }
        }
    }
}
