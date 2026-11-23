package com.hipeteam.autoledger

import com.hipeteam.autoledger.data.db.CategoryEntity
import com.hipeteam.autoledger.data.db.DefaultCategories
import com.hipeteam.autoledger.i18n.*
import com.hipeteam.autoledger.ui.ledger.money
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33],application = TestAutoLedgerApplication::class)
class LocalizationTest {
    @Test @Config(qualifiers = "en") fun englishLabelsMoneyAndDiagnosticsKeepUserData() {
        assertEquals("Settings",tr(R.string.ui_cai_at))
        assertEquals("Food",categoryLabel(DefaultCategories.values.first { it.id == "FOOD" }))
        assertEquals("Ăn uống của tôi",categoryLabel(CategoryEntity("mine","Ăn uống của tôi")))
        assertEquals("50,000 VND",money(50000L))
        assertEquals("Needs review • 1 notification",AppText.quantity(R.plurals.notifications_to_review,1))
        assertEquals("Needs review • 2 notifications",AppText.quantity(R.plurals.notifications_to_review,2))
        assertEquals("Notification service connected",AppText.localizeMessage("Đã kết nối dịch vụ thông báo"))
        assertEquals("Processed 3 / 10 notifications",AppText.localizeMessage("Đã xử lý 3 / 10 thông báo"))
        assertEquals("The category has been hidden. Choose another category.",AppText.localizeMessage("Danh mục đã bị ẩn. Chọn danh mục khác."))
    }
    @Test @Config(qualifiers = "vi") fun vietnameseLabelsAndMoneyRemainSupported() {
        assertEquals("Cài đặt",tr(R.string.ui_cai_at))
        assertEquals("Ăn uống",categoryLabel(DefaultCategories.values.first { it.id == "FOOD" }))
        assertEquals("50.000 đ",money(50000L))
        assertEquals("Đã kết nối dịch vụ thông báo",AppText.localizeMessage("Notification service connected"))
    }
    @Test fun translationsHaveMatchingKeysAndFormatArguments() {
        fun strings(folder: String): Map<String,String> {
            return java.io.File("src/main/res/$folder").listFiles()!!.filter { it.extension == "xml" }.flatMap { file ->
                val doc = javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
                val nodes = doc.getElementsByTagName("string")
                (0 until nodes.length).map { i ->
                    val node = nodes.item(i) as org.w3c.dom.Element
                    node.getAttribute("name") to node.textContent
                }
            }.toMap()
        }
        val fallback = strings("values"); val vi = strings("values-vi"); val en = strings("values-en")
        assertEquals(fallback,vi); assertEquals(vi.keys,en.keys)
        val argument = Regex("%[0-9]+\\\$[sd]")
        vi.forEach { (key,value) ->
            assertTrue("Empty English resource: $key",en.getValue(key).isNotBlank())
            assertEquals("Format arguments: $key",argument.findAll(value).map { it.value }.sorted().toList(),
                argument.findAll(en.getValue(key)).map { it.value }.sorted().toList())
        }
    }

    @Test @Config(qualifiers = "en") fun notificationRepositoryErrorsRespectEnglishLocale() = kotlinx.coroutines.runBlocking {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val db = androidx.room.Room.inMemoryDatabaseBuilder(context, com.hipeteam.autoledger.data.db.AutoLedgerDatabase::class.java).build()
        try {
            val repo = com.hipeteam.autoledger.data.repository.NotificationRepository(db)
            val error = assertThrows(IllegalArgumentException::class.java) {
                kotlinx.coroutines.runBlocking { repo.rawDetail(999L) }
            }
            assertEquals("The notification has been deleted.", error.message)
        } finally {
            db.close()
        }
    }
}
