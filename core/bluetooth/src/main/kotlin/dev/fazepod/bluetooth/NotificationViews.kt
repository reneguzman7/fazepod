package dev.fazepod.bluetooth

import android.content.Context
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews

private class Cell(val block: Int, val icon: Int, val mark: Int, val percent: Int, val name: Int, val detail: Int)

private val leftCell = Cell(
    R.id.notification_left, R.id.notification_left_icon, R.id.notification_left_mark,
    R.id.notification_left_percent, R.id.notification_left_name, R.id.notification_left_detail,
)
private val caseCell = Cell(
    R.id.notification_case, R.id.notification_case_icon, R.id.notification_case_mark,
    R.id.notification_case_percent, R.id.notification_case_name, R.id.notification_case_detail,
)
private val rightCell = Cell(
    R.id.notification_right, R.id.notification_right_icon, R.id.notification_right_mark,
    R.id.notification_right_percent, R.id.notification_right_name, R.id.notification_right_detail,
)

/** The text keeps a contrast above 4.5 in both themes. */
private const val DIMMED = .66f

/** Headphones use the first cell, and the others leave the row. */
private val NotificationSlot.cell: Cell
    get() = when (this) {
        NotificationSlot.LEFT, NotificationSlot.HEADPHONES -> leftCell
        NotificationSlot.CASE -> caseCell
        NotificationSlot.RIGHT -> rightCell
    }

private val NotificationSlot.label: Int
    get() = when (this) {
        NotificationSlot.LEFT -> R.string.notification_left
        NotificationSlot.CASE -> R.string.notification_case_name
        NotificationSlot.RIGHT -> R.string.notification_right
        NotificationSlot.HEADPHONES -> R.string.notification_headphones
    }

private fun Context.detail(block: NotificationBlock): String? = when {
    block.remembered -> R.string.notification_last_known
    block.mark == NotificationMark.CHARGING -> R.string.notification_charging
    block.mark == NotificationMark.WORN_ESTIMATE -> R.string.notification_in_ear_estimate
    block.mark == NotificationMark.WORN && block.slot == NotificationSlot.HEADPHONES -> R.string.notification_worn
    block.mark == NotificationMark.WORN -> R.string.notification_in_ear
    else -> null
}?.let { getString(it) }

/** One phrase, such as "Case 60%, last known". */
private fun Context.spoken(block: NotificationBlock): String {
    val name = getString(block.slot.label)
    val level = when {
        block.percent == null -> getString(R.string.notification_unknown, name)
        block.approximate -> getString(R.string.notification_estimate, name, block.percent)
        else -> getString(R.string.notification_level, name, block.percent)
    }
    return listOfNotNull(level, detail(block)).joinToString()
}

/** The whole notification in words, for watches, cars, lock screens and the plain version. */
internal fun Context.notificationText(blocks: List<NotificationBlock>): String =
    if (blocks.all { it.percent == null }) getString(R.string.notification_connected)
    else blocks.joinToString("  ·  ") { spoken(it) }

/**
 * The drawings for System UI. They are inflated here first with the same class and method checks, because a mistake
 * would otherwise surface there and take the foreground service down. Throws a RuntimeException in that case.
 */
internal fun Context.notificationViews(blocks: List<NotificationBlock>, expanded: Boolean): RemoteViews {
    val layout = if (expanded) R.layout.notification_session_expanded else R.layout.notification_session
    val views = RemoteViews(packageName, layout)
    val shown = blocks.map { it.slot.cell }
    listOf(leftCell, caseCell, rightCell).forEach {
        views.setViewVisibility(it.block, if (it in shown) View.VISIBLE else View.GONE)
    }
    blocks.forEach { block ->
        val cell = block.slot.cell
        views.setContentDescription(cell.block, spoken(block))
        views.setFloat(cell.block, "setAlpha", if (block.remembered) DIMMED else 1f)
        views.setImageViewResource(cell.icon, block.icon)
        views.setTextViewText(cell.percent, block.percentText)
        views.setViewVisibility(cell.mark, if (block.mark == null) View.GONE else View.VISIBLE)
        if (block.mark != null) {
            views.setImageViewResource(
                cell.mark,
                if (block.mark == NotificationMark.CHARGING) R.drawable.ic_notification_charging
                else R.drawable.ic_notification_worn,
            )
            views.setFloat(cell.mark, "setAlpha", if (block.mark == NotificationMark.WORN_ESTIMATE) DIMMED else 1f)
        }
        if (expanded) {
            val condition = detail(block)
            views.setTextViewText(cell.name, getString(block.slot.label))
            views.setTextViewText(cell.detail, condition.orEmpty().replaceFirstChar { it.uppercase() })
            views.setViewVisibility(cell.detail, if (condition == null) View.GONE else View.VISIBLE)
        }
    }
    views.apply(this, FrameLayout(this))
    return views
}
