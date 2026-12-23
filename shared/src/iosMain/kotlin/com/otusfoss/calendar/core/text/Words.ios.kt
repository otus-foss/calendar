package com.otusfoss.calendar.core.text

import kotlinx.cinterop.BetaInteropApi
import platform.Foundation.NSDiacriticInsensitiveSearch
import platform.Foundation.NSString
import platform.Foundation.create
import platform.Foundation.stringByFoldingWithOptions

@OptIn(BetaInteropApi::class)
internal actual fun String.withoutAccents(): String =
    NSString
        .create(string = this)
        .stringByFoldingWithOptions(NSDiacriticInsensitiveSearch, locale = null)
