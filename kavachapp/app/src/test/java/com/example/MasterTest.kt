package com.example

import com.example.data.SafeSites
import com.example.data.Scanner
import com.example.data.Verdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// The lists from the team's own prompt, word for word.
class MasterTest {
    private val official = ("facebook.com facebook.net fbcdn.net instagram.com cdninstagram.com whatsapp.com whatsapp.net wa.me google.com googleapis.com gstatic.com googleusercontent.com youtube.com ytimg.com " +
        "daraz.com.np daraz.com khalti.com esewa.com.np fonepay.com connectips.com connect.facebook.net api.whatsapp.net firebaselogging.googleapis.com").split(' ')
    private val mustFlag = "sdaraxz.com daraz-login.xyz daraz.com.evil.xyz khalti-bonus.top khaltii.com esewa-reward.xyz esewa.com.np.evil.com facebook-login-verify.xyz facebook.com.evil.net".split(' ')
    // Swapped, near on the keyboard, dropped, doubled, look-alike letters, and another ending.
    private val alsoFlag = "daarz.com fsraz.com draz.com dqraz.com esewq.com esewaa.com khatli.com kha1ti.com esevva.com faceb00k-login.com instagrarn-verify.com vvhatsapp-bonus.top fonepey.com conectips.com khalti.shop daraz.top xn--draz-53d.com xn--khlti-5ve.com".split(' ')
    private val honest = ("daraz.pk daraz.lk daraz.com.bd google.co.in google.co.uk hamropatro.com kathmandupost.com ekantipur.com onlinekhabar.com setopati.com nepalnews.com foodmandu.com pathao.com sastodeal.com " +
        "wikipedia.org github.com amazon.com apple.com microsoft.com netflix.com linkedin.com twitter.com x.com reddit.com telegram.org viber.com tu.edu.np ioe.edu.np nepal.gov.np dotm.gov.np " +
        "faraz.com seabond.com maras.com goggles.com faraway.com essay.com seaweed.com halting.com cancellation.com inexcel.com").split(' ')

    @Test fun `official addresses are never a copy`() = official.forEach { host ->
        assertNull(host, Scanner.pretends(host)); assertNull(host, SafeSites.doubt(host))
        listOf(host, "www.$host", "https://$host/", "https://a.b.$host/x").forEach { assertEquals(it, Verdict.CLEAR, Scanner.scan(it).verdict) }
    }

    @Test fun `copies are a scam`() = assertEquals(emptyList<String>(), (mustFlag + alsoFlag).filter { Scanner.scan("https://$it/").verdict != Verdict.DANGER })

    @Test fun `honest names are left alone`() = assertEquals(emptyList<String>(), honest.filter { Scanner.scan("https://$it/").verdict != Verdict.CLEAR })

    @Test fun `hidden addresses are opened up`() = listOf(
        "Claim at khalti-bonus[.]top now", "Claim at khalti-bonus (dot) top", "Open khalti-bonus dot top", "hxxps://khalti-bonus.top/x", "Open khalti-bonus . top to claim", "https://khalti.com@khalti-bonus.top/", "KHALTI-BONUS.TOP",
        "http://103.21.4.9/esewa/login",
    ).forEach { assertEquals(it, Verdict.DANGER, Scanner.scan(it).verdict) }

    @Test fun `it says which site it is and which it is not`() {
        val reason = Scanner.scan("https://sdaraxz.com/").reasons.first()
        assertEquals("Yo daraz.com.np hoina. Yo sdaraxz.com ho.", reason.detail.en)
        assertTrue(reason.detail.ne, "daraz.com.np" in reason.detail.ne && "sdaraxz.com" in reason.detail.ne)
    }
}
