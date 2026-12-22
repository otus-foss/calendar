package com.otusfoss.calendar.feature.onboarding.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_arrow_outward
import com.otusfoss.core.designsystem.shared.controls.elements.Symbol
import com.otusfoss.core.designsystem.shared.overlays.components.SheetFrame
import com.otusfoss.core.designsystem.shared.pages.components.PageNote
import com.otusfoss.core.designsystem.shared.settings.components.SettingRow
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens

/** The label of the link that opens [ProvidersSheet], the same on every step that has it. */
internal const val PROVIDERS_LABEL = "Which providers work?"

/** A kind of server Calendar connects to, how well it is tested, and the page that says more about it. */
private class Provider(
    val name: String,
    val tested: String,
    val url: String,
)

private val providers =
    listOf(
        Provider("Stalwart", "Calendar is built against it", "https://stalw.art"),
        Provider("Any other JMAP server with calendars", "Should work, not tested", "https://jmap.io/software.html"),
    )

/**
 * The servers Calendar connects to, each a row that opens its page in the browser, so nobody types
 * a Google address into the sign-in and wonders. The line below says where CalDAV stands.
 */
@Composable
internal fun ProvidersSheet(onDismiss: () -> Unit) {
    val links = LocalUriHandler.current
    SheetFrame(PROVIDERS_LABEL, onDismiss = onDismiss) {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(SheetTokens.inset),
            verticalArrangement = Arrangement.spacedBy(PageTokens.rowGap),
        ) {
            providers.forEach { provider ->
                SettingRow(provider.name, { links.openUri(provider.url) }, description = provider.tested) {
                    Symbol(Res.drawable.symbol_arrow_outward)
                }
            }
            // The note is about something else than the rows, so it stands apart from them.
            Spacer(Modifier.height(SheetTokens.inset))
            PageNote("CalDAV is planned for version 2.")
        }
    }
}
