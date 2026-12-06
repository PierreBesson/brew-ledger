package com.brewledger.app.ui.i18n

import com.brewledger.app.data.BeanStorageState
import com.brewledger.app.data.CoffeeBeanEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BeanLocalizerTest {

    private val sampleJson = """
        {
          "coffees": [
            {
              "name": "Ethiopia Bedaye",
              "i18n": {
                "fr": {
                  "name": "Éthiopie Bedaye",
                  "origin": "Éthiopie — Guji, Oromia",
                  "tastingNotes": "Chaud : pêche blanche."
                },
                "zh": {
                  "name": "埃塞俄比亚 博达耶",
                  "origin": "埃塞俄比亚 — 古吉 (Guji)",
                  "tastingNotes": "热饮：白桃、芒果。"
                }
              }
            }
          ]
        }
    """.trimIndent()

    @Test
    fun localize_translatesPresetBeanInZhAndFr_andFallsBackForCustomBeans() {
        BeanLocalizer.loadFromJson(sampleJson)

        val preset = CoffeeBeanEntity(
            name = "Ethiopia Bedaye",
            roaster = "Substance Café",
            origin = "Ethiopia — Oromia",
            process = "Natural",
            variety = "Heirloom",
            tastingNotes = "Peach and orange"
        )

        val zh = BeanLocalizer.localize(preset, AppLanguage.CHINESE)
        assertEquals("埃塞俄比亚 博达耶", zh.name)
        assertEquals("巴黎 Substance", zh.roaster)
        assertEquals("埃塞俄比亚 — 古吉 (Guji)", zh.origin)
        assertEquals("日晒", zh.process)
        assertEquals("埃塞原生种", zh.variety)
        assertTrue(zh.tastingNotes.contains("白桃"))

        val fr = BeanLocalizer.localize(preset, AppLanguage.FRENCH)
        assertEquals("Éthiopie Bedaye", fr.name)
        assertEquals("Substance Café", fr.roaster)
        assertEquals("Nature", fr.process)

        val custom = CoffeeBeanEntity(
            name = "My Home Roast",
            roaster = "Local Roaster",
            origin = "Colombia",
            process = "Washed",
            variety = "Geisha",
            tastingNotes = "Caramel"
        )
        val customZh = BeanLocalizer.localize(custom, AppLanguage.CHINESE)
        assertEquals("My Home Roast", customZh.name)
        assertEquals("水洗", customZh.process)
        assertEquals("瑰夏", customZh.variety)
    }

    @Test
    fun roastAgeAndSearch_workAcrossLanguages() {
        BeanLocalizer.loadFromJson(sampleJson)

        assertEquals("养豆 12 天", BeanLocalizer.roastAgeLabel(12L, BeanStorageState.PEAK_OPEN, AppLanguage.CHINESE))
        assertEquals("12 days since roast", BeanLocalizer.roastAgeLabel(12L, BeanStorageState.PEAK_OPEN, AppLanguage.ENGLISH))
        assertEquals("用此豆冲煮", BeanLocalizer.brewThisBeanLabel(AppLanguage.CHINESE))

        val searchable = BeanLocalizer.allSearchableTextFor("Ethiopia Bedaye")
        assertTrue(searchable.contains("Ethiopia Bedaye"))
        assertTrue(searchable.contains("博达耶"))
        assertTrue(searchable.contains("Éthiopie Bedaye"))
    }
}
