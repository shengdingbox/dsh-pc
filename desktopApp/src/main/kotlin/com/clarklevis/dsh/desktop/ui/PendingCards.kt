package com.clarklevis.dsh.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clarklevis.dsh.desktop.DesktopAppController
import com.clarklevis.dsh.desktop.util.reasonLabel
import com.clarklevis.dsh.shared.facade.SharedApprovalStatusSnapshot
import com.clarklevis.dsh.shared.facade.SharedQuestionStatusSnapshot
import com.clarklevis.dsh.shared.protocol.GatewayPendingApprovalRequest
import com.clarklevis.dsh.shared.protocol.GatewayPendingQuestionRequest
import com.clarklevis.dsh.shared.protocol.GatewayQuestion
import com.clarklevis.dsh.shared.protocol.GatewayQuestionAnswer
import com.clarklevis.dsh.shared.protocol.GatewayQuestionOption

@Composable
fun PendingCards(controller: DesktopAppController, palette: AppPalette) {
    val sessionId = controller.selectedSessionId ?: return
    val questions = controller.questions.pendingRequests.filter { it.sessionId == sessionId }
    val approvals = controller.approvals.pendingRequests.filter { it.sessionId == sessionId }
    if (questions.isEmpty() && approvals.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        questions.forEach { pending ->
            QuestionCard(
                pending = pending,
                status = controller.questions.requestStatuses[pending.rpcId],
                sessionTitle = controller.sessionTitle(pending.sessionId),
                controller = controller,
                palette = palette
            )
        }
        approvals.forEach { pending ->
            ApprovalCard(
                pending = pending,
                status = controller.approvals.requestStatuses[pending.rpcId],
                sessionTitle = controller.sessionTitle(pending.sessionId),
                controller = controller,
                palette = palette
            )
        }
    }
}

@Composable
private fun QuestionCard(
    pending: GatewayPendingQuestionRequest,
    status: SharedQuestionStatusSnapshot?,
    sessionTitle: String,
    controller: DesktopAppController,
    palette: AppPalette
) {
    val selections = remember(pending.rpcId) { mutableStateMapOf<String, Set<String>>() }
    val customs = remember(pending.rpcId) { mutableStateMapOf<String, String>() }
    val busy = status?.kind == "submitting" || status?.kind == "accepted"
    val statusText: String
    val statusOk: Boolean
    val statusError: Boolean
    when {
        status == null || status.kind == "idle" -> {
            statusText = if (pending.replay) "这是等待你回答的问题（重放）" else ""
            statusOk = false
            statusError = false
        }
        status.kind == "submitting" -> {
            statusText = if (status.action == "cancel") "正在取消…" else "正在提交回答…"
            statusOk = false
            statusError = false
        }
        status.kind == "accepted" -> {
            statusText = if (status.action == "cancel") "已取消" else "已提交，等待 Agent 继续…"
            statusOk = status.action != "cancel"
            statusError = false
        }
        else -> {
            statusText = "提交失败：${status.failureCode ?: status.failureArgument ?: "unknown"}"
            statusOk = false
            statusError = true
        }
    }
    GlassSurface(
        modifier = Modifier.fillMaxWidth(),
        palette = palette,
        raised = true,
        shape = RoundedCornerShape(15.dp),
        borderColor = palette.warning.copy(alpha = 0.34f),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.clip(RoundedCornerShape(99.dp)).background(palette.warning.copy(alpha = 0.16f))
                        .padding(horizontal = 9.dp, vertical = 3.dp)
                ) {
                    Text("Agent 需要你的回答", color = palette.warning, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.weight(1f))
                Text(sessionTitle, color = palette.subtle, fontSize = 11.sp, maxLines = 1)
            }
            pending.questions.forEach { question ->
                QuestionBlock(question, selections, customs, busy, palette)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    statusText,
                    color = when {
                        statusError -> palette.danger
                        statusOk -> palette.success
                        else -> palette.subtle
                    },
                    fontSize = 11.sp,
                    modifier = Modifier.weight(1f)
                )
                DeskButton(
                    text = "取消",
                    onClick = { controller.cancelQuestion(pending.rpcId) },
                    palette = palette,
                    kind = DeskButtonKind.GHOST,
                    enabled = !busy,
                    height = 34.dp
                )
                Spacer(Modifier.width(8.dp))
                DeskButton(
                    text = "提交回答",
                    onClick = {
                        val answers = mutableListOf<GatewayQuestionAnswer>()
                        var missing: String? = null
                        for (question in pending.questions) {
                            val selected = selections[question.id].orEmpty().toList()
                            val custom = customs[question.id]?.trim()?.takeIf { it.isNotEmpty() }
                            if (selected.isEmpty() && custom == null) {
                                missing = question.header ?: question.question
                                break
                            }
                            answers.add(GatewayQuestionAnswer(id = question.id, selected = selected, custom = custom))
                        }
                        if (missing != null) {
                            controller.toast("请先回答：$missing", "error")
                        } else {
                            controller.submitQuestion(pending.rpcId, answers)
                        }
                    },
                    palette = palette,
                    enabled = !busy,
                    height = 34.dp
                )
            }
        }
    }
}

@Composable
private fun QuestionBlock(
    question: GatewayQuestion,
    selections: MutableMap<String, Set<String>>,
    customs: MutableMap<String, String>,
    busy: Boolean,
    palette: AppPalette
) {
    val qid = question.id
    val multi = question.multiSelect == true
    val selected = selections[qid].orEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        if (!question.header.isNullOrBlank()) {
            Text(
                question.header.orEmpty().uppercase(),
                color = palette.accent,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp
            )
        }
        Text(question.question, color = palette.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, lineHeight = 21.sp)
        if (!question.detail.isNullOrBlank()) {
            Text(question.detail.orEmpty(), color = palette.muted, fontSize = 12.sp, lineHeight = 19.sp)
        }
        question.options.orEmpty().forEach { option ->
            OptionRow(
                option = option,
                checked = option.label in selected,
                multi = multi,
                enabled = !busy,
                palette = palette,
                onClick = {
                    if (busy) return@OptionRow
                    val next = if (multi) {
                        if (option.label in selected) selected - option.label else selected + option.label
                    } else {
                        setOf(option.label)
                    }
                    selections[qid] = next
                }
            )
        }
        DeskTextField(
            value = customs[qid].orEmpty(),
            onValueChange = { if (!busy) customs[qid] = it },
            placeholder = if (question.options.isNullOrEmpty()) "输入你的回答…" else "自定义回答（可选）",
            palette = palette,
            modifier = Modifier.fillMaxWidth().alpha(if (busy) 0.6f else 1f)
        )
    }
}

@Composable
private fun OptionRow(
    option: GatewayQuestionOption,
    checked: Boolean,
    multi: Boolean,
    enabled: Boolean,
    palette: AppPalette,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.6f)
            .clip(shape)
            .background(if (checked) palette.accentSoft else palette.surfaceHover)
            .border(1.dp, if (checked) palette.accent.copy(alpha = 0.5f) else palette.border, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top
    ) {
        val markShape = if (multi) RoundedCornerShape(4.dp) else CircleShape
        Box(
            Modifier.padding(top = 2.dp).size(16.dp).clip(markShape)
                .background(if (checked) palette.accent else androidx.compose.ui.graphics.Color.Transparent)
                .border(1.5.dp, if (checked) palette.accent else palette.borderStrong, markShape),
            contentAlignment = Alignment.Center
        ) {
            if (checked) {
                Text(if (multi) "✓" else "●", color = palette.onAccent, fontSize = if (multi) 10.sp else 6.sp, lineHeight = 10.sp)
            }
        }
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(option.label.ifBlank { "选项" }, color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.Medium, lineHeight = 19.sp)
            if (!option.description.isNullOrBlank()) {
                Text(option.description.orEmpty(), color = palette.subtle, fontSize = 11.sp, lineHeight = 17.sp)
            }
        }
    }
}

@Composable
private fun ApprovalCard(
    pending: GatewayPendingApprovalRequest,
    status: SharedApprovalStatusSnapshot?,
    sessionTitle: String,
    controller: DesktopAppController,
    palette: AppPalette
) {
    val busy = status?.kind == "submitting" || status?.kind == "accepted"
    val statusText: String
    val statusOk: Boolean
    val statusError: Boolean
    when {
        status == null || status.kind == "idle" -> {
            statusText = if (pending.replay) "这是等待你处理的工具审批（重放）" else ""
            statusOk = false
            statusError = false
        }
        status.kind == "submitting" -> {
            statusText = if (status.outcome == "rejected") "正在拒绝…" else "正在允许…"
            statusOk = false
            statusError = false
        }
        status.kind == "accepted" -> {
            statusText = if (status.outcome == "rejected") "已拒绝，等待 Agent 继续…" else "已允许，等待 Agent 继续…"
            statusOk = true
            statusError = false
        }
        else -> {
            statusText = "提交失败：${status.failureCode ?: status.failureArgument ?: "unknown"}"
            statusOk = false
            statusError = true
        }
    }
    val reason = reasonLabel(pending.displayReason, pending.reason)
    GlassSurface(
        modifier = Modifier.fillMaxWidth(),
        palette = palette,
        raised = true,
        shape = RoundedCornerShape(15.dp),
        borderColor = palette.danger.copy(alpha = 0.32f),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.clip(RoundedCornerShape(99.dp)).background(palette.dangerSoft)
                        .padding(horizontal = 9.dp, vertical = 3.dp)
                ) {
                    Text("工具审批请求", color = palette.danger, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.weight(1f))
                Text(sessionTitle, color = palette.subtle, fontSize = 11.sp, maxLines = 1)
            }
            Text(pending.toolName, color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontFamily = MonoFont)
            if (reason.isNotBlank()) {
                Text(reason, color = palette.muted, fontSize = 13.sp, lineHeight = 20.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    statusText,
                    color = when {
                        statusError -> palette.danger
                        statusOk -> palette.success
                        else -> palette.subtle
                    },
                    fontSize = 11.sp,
                    modifier = Modifier.weight(1f)
                )
                DeskButton(
                    text = "拒绝",
                    onClick = { controller.answerApproval(pending.rpcId, "rejected") },
                    palette = palette,
                    kind = DeskButtonKind.DANGER,
                    enabled = !busy,
                    height = 34.dp
                )
                Spacer(Modifier.width(8.dp))
                DeskButton(
                    text = "允许一次",
                    onClick = { controller.answerApproval(pending.rpcId, "allowed-once") },
                    palette = palette,
                    kind = DeskButtonKind.PRIMARY,
                    enabled = !busy,
                    height = 34.dp
                )
            }
        }
    }
}
