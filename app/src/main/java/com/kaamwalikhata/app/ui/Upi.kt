package com.kaamwalikhata.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import java.net.URLEncoder

/**
 * In-app UPI payment (spec scope table, "UPI payment from inside the app"). The app never moves
 * money itself: it opens the user's own UPI app (GPay, PhonePe, Paytm, BHIM) with the helper's
 * UPI ID and the amount filled in, and the user checks and approves the payment there.
 */
object Upi {
    private val ID = Regex("^[A-Za-z0-9._-]{2,256}@[A-Za-z][A-Za-z0-9.-]{1,63}$")

    /** A trimmed UPI ID such as "sunita@okaxis", or null when it isn't one. */
    fun normalise(raw: String): String? = raw.trim().takeIf { ID.matches(it) }

    /** The standard upi://pay link (NPCI deep-link spec): payee, name, amount in rupees, INR, a note. */
    fun link(upiId: String, name: String, paise: Long, note: String): String {
        fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
        val amount = "%d.%02d".format(paise / 100, paise % 100)
        return "upi://pay?pa=${enc(upiId)}&pn=${enc(name)}&am=$amount&cu=INR&tn=${enc(note)}"
    }

    /** Opens the chooser of UPI apps. Returns false when the phone has none. */
    fun open(ctx: Context, link: String, chooserTitle: String): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(link))
        if (intent.resolveActivity(ctx.packageManager) == null) return false
        return runCatching { ctx.startActivity(Intent.createChooser(intent, chooserTitle)) }.isSuccess
    }
}
