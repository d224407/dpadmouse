package app.dpadmouse.ui

import android.content.res.Configuration
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Sizes per screen class: TV / large landscape, tablet, phone. */
@Immutable
class Dimens(
    val marginH: Dp,
    val marginV: Dp,
    val title: TextUnit,
    val subtitle: TextUnit,
    val pageTitle: TextUnit,
    val rowTitle: TextUnit,
    val rowDesc: TextUnit,
    val rowDescLine: TextUnit,
    val rowMin: Dp,
    val rowH: Dp,
    val rowV: Dp,
    val chip: TextUnit,
    val chipH: Dp,
    val chipV: Dp,
    val section: TextUnit,
    val sectionTop: Dp,
    val button: TextUnit,
    val buttonMin: Dp,
    val buttonH: Dp,
    val contentMax: Dp
) {
    companion object {
        val Large = Dimens(48.dp, 27.dp, 38.sp, 17.sp, 30.sp, 21.sp, 16.sp, 19.sp, 76.dp, 28.dp, 18.dp, 17.sp, 18.dp, 8.dp, 16.sp, 28.dp, 18.sp, 56.dp, 28.dp, 760.dp)
        val Medium = Dimens(32.dp, 16.dp, 32.sp, 16.sp, 26.sp, 19.sp, 15.sp, 18.sp, 68.dp, 24.dp, 14.dp, 16.sp, 16.dp, 7.dp, 15.sp, 24.dp, 17.sp, 52.dp, 24.dp, 680.dp)
        val Compact = Dimens(16.dp, 8.dp, 28.sp, 15.sp, 22.sp, 17.sp, 14.sp, 17.sp, 60.dp, 18.dp, 12.dp, 15.sp, 14.dp, 6.dp, 14.sp, 20.dp, 16.sp, 48.dp, 20.dp, 600.dp)

        fun of(cfg: Configuration): Dimens = when {
            (cfg.uiMode and Configuration.UI_MODE_TYPE_MASK) == Configuration.UI_MODE_TYPE_TELEVISION -> Large
            cfg.screenWidthDp >= WIDE_DP -> Large
            cfg.screenWidthDp >= 600 -> Medium
            else -> Compact
        }

        /** From this width on the home screen uses two panes. */
        const val WIDE_DP = 840
    }
}

val LocalDimens = staticCompositionLocalOf { Dimens.Large }
