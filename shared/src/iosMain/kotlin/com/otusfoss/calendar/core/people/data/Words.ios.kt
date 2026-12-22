package com.otusfoss.calendar.core.people.data

import kotlinx.cinterop.BetaInteropApi
import platform.Foundation.NSDiacriticInsensitiveSearch
import platform.Foundation.NSString
import platform.Foundation.create
import platform.Foundation.stringByFoldingWithOptions

@OptIn(BetaInteropApi::class)
internal actual fun String.folded(): String =
    NSString
        .create(string = this)
        .stringByFoldingWithOptions(NSDiacriticInsensitiveSearch, locale = null)
        .lowercase()
