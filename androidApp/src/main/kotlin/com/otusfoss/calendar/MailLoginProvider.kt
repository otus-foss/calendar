package com.otusfoss.calendar

import com.otusfoss.calendar.app.accountPicture
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.core.jmap.login.LoginProvider
import com.otusfoss.core.jmap.login.LoginStore
import com.otusfoss.core.jmap.login.OtusApp

/** Lets Mail copy a saved login when its user picks it there. */
class MailLoginProvider : LoginProvider() {
    override val reader = OtusApp.Mail
    override val logins: LoginStore get() = app.logins
    private val app get() = context?.applicationContext as OtusCalendarApplication

    override suspend fun picture(login: JmapLogin): ByteArray? = app.services.accountPicture(login.id)
}
