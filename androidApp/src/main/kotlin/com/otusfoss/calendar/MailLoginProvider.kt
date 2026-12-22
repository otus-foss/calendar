package com.otusfoss.calendar

import com.otusfoss.core.jmap.login.LoginProvider
import com.otusfoss.core.jmap.login.LoginStore
import com.otusfoss.core.jmap.login.OtusApp

/** Lets Mail copy a saved login when its user picks it there. */
class MailLoginProvider : LoginProvider() {
    override val reader = OtusApp.Mail
    override val logins: LoginStore get() = (context?.applicationContext as OtusCalendarApplication).logins
}
