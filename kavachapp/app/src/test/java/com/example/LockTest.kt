package com.example

import com.example.data.Scanner
import org.junit.Assert.assertEquals
import org.junit.Test

/** The scores shown on stage. A change to any of these changes the pitch. */
class LockTest {
    private fun lock(score: Int, text: String) = assertEquals(text, score, Scanner.scan(text).score)

    @Test fun demoScores() {
        lock(100, "Congratulations! You won Rs 5000 eSewa reward. Claim within 10 minutes: http://esewa-reward.top and send your OTP")
        lock(100, "Badhai cha! Tapaile eSewa bata Rs 5000 jitnu bhayo. 10 minute bhitra OTP pathaunus: esewa-reward.top")
        lock(0, "Dear customer, your account statement for Mangsir is ready. Open the bank's app or visit your branch. We never ask for your OTP or PIN.")
        lock(90, "Your IPO allotment is confirmed. Verify now to receive shares: http://meroshare-allotment.xyz")
        lock(85, "Your parcel is held at customs. Pay the clearance fee today: bit.ly/np-parcel")
        lock(0, "Your OTP is 482913. Do not share it with anyone.")
        lock(35, "00020101021226250007fonepay01109841000000520400005303524540450005802NP5910R SHRESTHA6009KATHMANDU6304DEC5")
    }

    /** The two codes in demo-qr-print.png. A personal code without an amount scores 25 and shows green, so the printed one has an amount. */
    @Test fun printedDemoCodes() {
        lock(35, "00020101021226280007fonepay0113DEMO-NOT-REAL52040000530352454038505802NP5913SUNITA SHARMA6007ITAHARI63047604")
        lock(0, "00020101021126280007fonepay0113DEMO-NOT-REAL5204541153035245802NP5914ITAHARI KIRANA6007ITAHARI6304573A")
        lock(25, "00020101021126280007fonepay0113DEMO-NOT-REAL5204000053035245802NP5913SUNITA SHARMA6007ITAHARI630466D8")
    }
}
