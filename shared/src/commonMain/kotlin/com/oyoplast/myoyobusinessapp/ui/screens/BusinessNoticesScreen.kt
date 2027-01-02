package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessNotice
import com.oyoplast.myoyobusinessapp.data.NoticeKind
import com.oyoplast.myoyobusinessapp.ui.LocalWebPushEnabler
import com.oyoplast.myoyobusinessapp.ui.LocalWebPushState
import com.oyoplast.myoyobusinessapp.ui.WebPushState
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import com.oyoplast.myoyobusinessapp.ui.theme.OyoDangerSoft
import com.oyoplast.myoyobusinessapp.ui.theme.OyoRadius
import com.oyoplast.myoyobusinessapp.ui.theme.OyoSuccessSoft
import com.oyoplast.myoyobusinessapp.ui.theme.OyoWarningSoft

/** Visual identity per notice kind, mirrored from the approved Lovable design (notifications.tsx). */
private class NoticeStyle(val icon: String, val accent: Color, val soft: Color, val tint: Color, val ink: Color)

private fun noticeStyle(kind: NoticeKind): NoticeStyle = when (kind) {
    NoticeKind.STOCK -> NoticeStyle("box", OyoCss.destructive, OyoDangerSoft, OyoDangerSoft.copy(alpha = 0.35f), OyoCss.destructive)
    NoticeKind.SALES -> NoticeStyle("receipt", OyoCss.primary, OyoCss.primarySoft, OyoCss.card, OyoCss.primaryDeep)
    NoticeKind.PURCHASES -> NoticeStyle("truck", OyoCss.primaryStrong, OyoCss.primarySoft, OyoCss.card, OyoCss.primaryDeep)
    NoticeKind.VOUCHERS -> NoticeStyle("wallet", OyoCss.success, OyoSuccessSoft, OyoSuccessSoft.copy(alpha = 0.4f), OyoCss.success)
    NoticeKind.FINANCE -> NoticeStyle("coins", OyoCss.primary, OyoCss.primarySoft, OyoCss.card, OyoCss.primaryDeep)
    NoticeKind.SYNC -> NoticeStyle("cloud", OyoCss.warning, OyoWarningSoft, OyoWarningSoft.copy(alpha = 0.5f), Color(0xFF8A5A00))
    NoticeKind.BACKUP -> NoticeStyle("backup", OyoCss.success, OyoSuccessSoft, OyoSuccessSoft.copy(alpha = 0.4f), OyoCss.success)
    NoticeKind.EXPIRY -> NoticeStyle("calendar", OyoCss.warning, OyoWarningSoft, OyoCss.card, Color(0xFF8A5A00))
}

internal fun noticeAgo(timestamp: Long, now: Long): String {
    val seconds = ((now - timestamp).coerceAtLeast(0L)) / 1000L
    return when {
        seconds < 60L -> "الآن"
        seconds < 3600L -> {
            val minutes = seconds / 60L
            when {
                minutes == 1L -> "منذ دقيقة"
                minutes == 2L -> "منذ دقيقتين"
                minutes <= 10L -> "منذ $minutes دقائق"
                else -> "منذ $minutes دقيقة"
            }
        }
        seconds < 86_400L -> {
            val hours = seconds / 3600L
            when {
                hours == 1L -> "منذ ساعة"
                hours == 2L -> "منذ ساعتين"
                hours <= 10L -> "منذ $hours ساعات"
                else -> "منذ $hours ساعة"
            }
        }
        seconds < 172_800L -> "أمس"
        else -> {
            val days = seconds / 86_400L
            if (days <= 10L) "منذ $days أيام" else "منذ $days يومًا"
        }
    }
}

/**
 * Notification bell screen: filter sheet, mark-all-read, category cards and the
 * unread/read/total summary. Matches the Lovable reference layout.
 */
@Composable
internal fun BusinessNoticesScreen(
    notices: List<BusinessNotice>,
    readIds: Set<String>,
    inboxUnread: Int,
    inboxTotal: Int,
    now: Long,
    onRead: (String) -> Unit,
    onReadAll: () -> Unit,
    onOpen: (Int) -> Unit,
    extra: (@Composable () -> Unit)? = null,
) {
    var filter by remember { mutableStateOf("all") }
    var filterOpen by remember { mutableStateOf(false) }
    val pushEnabler = LocalWebPushEnabler.current
    val pushState = LocalWebPushState.current
    val pushHint = when (pushState) {
        WebPushState.PermissionRequired -> "إشعارات الجرس تلقائية. اسمح للمتصفح مرة واحدة لتفعيل تنبيهات الجهاز."
        WebPushState.Blocked -> "إشعارات الجرس تلقائية. التنبيهات الخارجية محظورة؛ اسمح بها من إعدادات المتصفح."
        WebPushState.Unavailable -> "إشعارات الجرس تلقائية. هذا المتصفح لا يدعم التنبيهات الخارجية."
        WebPushState.AwaitingRegistration -> "إشعارات الجرس تلقائية. يتم ربط تنبيهات الجهاز عند توفر الاتصال بحسابك."
        WebPushState.Registering -> "إشعارات الجرس تلقائية. جارٍ تسجيل الجهاز للتنبيهات الخارجية."
        WebPushState.Registered -> "إشعارات الجرس تلقائية. تم تسجيل المتصفح للتنبيهات الخارجية."
        null -> "إشعارات الجرس تلقائية. اسمح بالتنبيهات الخارجية من إعدادات الجهاز."
    }
    val pushAction = when (pushState) {
        WebPushState.PermissionRequired -> "سماح"
        WebPushState.Blocked -> "إعادة التحقق"
        WebPushState.AwaitingRegistration -> "إعادة المحاولة"
        else -> null
    }
    val filters = remember {
        listOf("all" to "جميع الإشعارات", "unread" to "غير المقروءة") +
            NoticeKind.entries.map { it.name to it.label }
    }

    val unreadNotices = notices.count { it.id !in readIds }
    val total = notices.size + inboxTotal
    val unread = (unreadNotices + inboxUnread).coerceAtMost(total)
    val readCount = (total - unread).coerceAtLeast(0)

    val shown = notices.filter { notice ->
        when (filter) {
            "all" -> true
            "unread" -> notice.id !in readIds
            else -> notice.kind.name == filter
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                Modifier.weight(1f).height(44.dp).clip(OyoRadius.cardShape)
                    .background(OyoCss.card)
                    .border(1.dp, OyoCss.border, OyoRadius.cardShape)
                    .clickable(role = Role.Button) { filterOpen = true }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Glyph("list", OyoCss.primary, Modifier.size(18.dp))
                Text(
                    filters.firstOrNull { it.first == filter }?.second ?: "جميع الإشعارات",
                    Modifier.weight(1f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    color = OyoCss.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Glyph("chevronDown", OyoCss.mutedForeground, Modifier.size(16.dp))
            }
            Row(
                Modifier.height(44.dp).clip(OyoRadius.cardShape)
                    .background(if (unread > 0) OyoCss.primary else OyoCss.primary.copy(alpha = 0.5f))
                    .clickable(enabled = unread > 0, role = Role.Button) { onReadAll() }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Glyph("check", OyoCss.primaryForeground, Modifier.size(16.dp))
                Text(
                    "تحديد الكل كمقروء", fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    color = OyoCss.primaryForeground, maxLines = 1,
                )
            }
        }

        Row(
            Modifier.fillMaxWidth().clip(OyoRadius.cardShape).background(OyoCss.primarySoft).padding(10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Glyph("bell", OyoCss.primaryStrong, Modifier.size(18.dp))
            Text(pushHint, fontSize = 12.sp, color = OyoCss.primaryDeep, modifier = Modifier.weight(1f))
            if (pushEnabler != null && pushAction != null) {
                Text(pushAction, Modifier.clip(OyoRadius.pillShape).background(OyoCss.primary)
                    .clickable(role = Role.Button) { pushEnabler() }.padding(horizontal = 12.dp, vertical = 6.dp),
                    fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }

        if (shown.isEmpty()) EmptyState("لا توجد إشعارات في هذا التصنيف", icon = "bell")
        shown.forEach { notice ->
            NoticeCard(
                notice = notice,
                read = notice.id in readIds,
                now = now,
                onRead = { onRead(notice.id) },
                onOpen = onOpen,
            )
        }

        Panel(Modifier.fillMaxWidth()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OyoPill("غير مقروءة: $unread", OyoTone.Info, "info")
                OyoPill("مقروءة: $readCount", OyoTone.Neutral, "check")
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("إجمالي الإشعارات: $total", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = OyoCss.foreground)
                Glyph("info", OyoCss.primary, Modifier.size(16.dp))
            }
        }
        extra?.invoke()
    }

    if (filterOpen) {
        OyoSheet(onDismiss = { filterOpen = false }, title = "تصفية الإشعارات") {
            SheetOptions(
                options = filters,
                value = filter,
                onSelect = { selected ->
                    filter = selected
                    filterOpen = false
                },
            )
        }
    }
}

@Composable
private fun NoticeCard(
    notice: BusinessNotice,
    read: Boolean,
    now: Long,
    onRead: () -> Unit,
    onOpen: (Int) -> Unit,
) {
    val style = noticeStyle(notice.kind)
    Row(
        Modifier.fillMaxWidth()
            .oyoCard(OyoRadius.cardShape, color = if (read) OyoCss.card else style.tint)
            .clickable(role = Role.Button) {
                if (!read) onRead()
                notice.target?.let(onOpen)
            }
            .height(IntrinsicSize.Min),
    ) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(style.accent))
        Row(
            Modifier.weight(1f).padding(12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(style.soft),
                contentAlignment = Alignment.Center,
            ) {
                Glyph(style.icon, style.accent, Modifier.size(24.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        Modifier.clip(OyoRadius.pillShape).background(style.soft)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(notice.kind.label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = style.ink, maxLines = 1)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(noticeAgo(notice.timestamp, now), fontSize = 11.sp, color = OyoCss.mutedForeground, maxLines = 1)
                        if (read) {
                            Glyph("check", OyoCss.mutedForeground, Modifier.size(14.dp))
                        } else {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(OyoCss.primary))
                        }
                    }
                }
                Text(
                    notice.title, fontSize = 15.sp,
                    fontWeight = if (read) FontWeight.SemiBold else FontWeight.Bold,
                    color = OyoCss.foreground, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    notice.body, fontSize = 13.sp, color = OyoCss.mutedForeground,
                    maxLines = 3, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
