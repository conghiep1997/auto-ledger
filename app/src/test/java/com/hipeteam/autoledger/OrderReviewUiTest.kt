package com.hipeteam.autoledger

import androidx.activity.compose.setContent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.graphics.asAndroidBitmap
import com.hipeteam.autoledger.data.db.RawNotificationEntity
import com.hipeteam.autoledger.data.db.DefaultCategories
import com.hipeteam.autoledger.data.repository.ManualEntry
import com.hipeteam.autoledger.data.repository.NotificationReview
import com.hipeteam.autoledger.ui.ledger.ManualNotificationDialog
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33],application = TestAutoLedgerApplication::class,qualifiers = "vi-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OrderReviewUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    @Test fun orderReviewRequiresPaymentCheck() = verifyCheck()
    @Test @Config(qualifiers = "en-w360dp-h800dp-xxhdpi")
    fun englishOrderReviewRequiresPaymentCheck() = verifyCheck()

    private fun verifyCheck() {
        val raw = RawNotificationEntity(id = 99,deliveryIdentity = "synthetic-order",packageName = "test.rides",
            notificationKey = "order",postTime = 1000,receivedAt = 1000,source = "GENERIC",title = null,
            text = "Paid 50000 VND",bigText = null,subText = null,textLines = "",groupKey = null,groupSummary = false,
            rawText = "Paid 50000 VND",parseStatus = "AMBIGUOUS",reason = "ORDER_REQUIRES_REVIEW")
        var saved: ManualEntry? = null
        val draft = android.os.Bundle().apply {
            putLong("id",99); putString("type","EXPENSE"); putString("direction","DEBIT")
            putString("amount","50000"); putString("category","FOOD")
        }
        compose.runOnUiThread { compose.activity.setContent {
            com.hipeteam.autoledger.ui.theme.AutoLedgerTheme {
                val density = androidx.compose.ui.platform.LocalDensity.current
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(density.density,1.5f)) {
                    ManualNotificationDialog(NotificationReview(raw,null),DefaultCategories.values,"Asia/Ho_Chi_Minh",
                        false,null,{}, { saved = it },{}, {},{},initialDraft = draft,onLearn = {})
                }
            }
        } }
        val save = compose.activity.getString(R.string.ui_xac_nhan_ghi_nhan)
        compose.onNodeWithText(save).assertIsNotEnabled()
        compose.onNodeWithText(compose.activity.getString(R.string.order_payment_check)).performScrollTo().performClick()
        val locale = compose.activity.resources.configuration.locales[0].language
        val file = java.io.File("build/reports/ui-screenshots/order-review-$locale.png")
        file.parentFile?.mkdirs()
        val bitmap = compose.onNode(isDialog()).captureToImage().asAndroidBitmap()
        file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) }
        compose.onNodeWithText(save).assertIsEnabled().performClick()
        assertTrue(requireNotNull(saved).orderPaymentChecked)
        assertEquals(50000L,requireNotNull(saved).amount)
    }
}
