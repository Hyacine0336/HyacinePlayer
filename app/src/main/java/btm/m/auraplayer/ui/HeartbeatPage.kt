// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import btm.m.auraplayer.AuraViewModel

/** 当前生效的云端音源（底栏「心动」页用），已精简为酷狗概念版。 */
internal fun heartbeatSource(model: AuraViewModel): String = "kugou"

/** 心动：展示酷狗概念版个性化推荐。 */
@Composable
internal fun HeartbeatPage(model: AuraViewModel, padding: PaddingValues, open: (String) -> Unit) {
    KugouGuessPage(model, padding)
}