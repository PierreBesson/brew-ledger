package com.brewledger.app.ui.i18n

import android.content.Context
import com.brewledger.app.data.BeanStorageState
import com.brewledger.app.data.CoffeeBeanEntity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale

data class BeanTranslationEntry(
    val name: String,
    val origin: String,
    val tastingNotes: String
)

data class LocalizedBeanView(
    val name: String,
    val roaster: String,
    val origin: String,
    val process: String,
    val variety: String,
    val tastingNotes: String
)

/**
 * Backward-compatible multilingual localizer (EN / FR / ZH) for preset Substance Café
 * beans and common specialty-coffee tags. Reads i18n blocks directly from
 * assets/substance_coffees.json so existing Room DB rows, beanIds, and custom user beans
 * require zero schema migration.
 */
object BeanLocalizer {
    private const val ASSET_FILE = "substance_coffees.json"
    private val json = Json { ignoreUnknownKeys = true }

    // Keyed by lowercase English name -> Map<languageCode, BeanTranslationEntry>
    @Volatile
    private var translationsByEnglishName: Map<String, Map<String, BeanTranslationEntry>> = emptyMap()

    fun initialize(context: Context) {
        val raw = runCatching {
            context.assets.open(ASSET_FILE).bufferedReader().use { it.readText() }
        }.getOrNull() ?: return
        loadFromJson(raw)
    }

    fun loadFromJson(rawJson: String) {
        val map = mutableMapOf<String, Map<String, BeanTranslationEntry>>()
        runCatching {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val coffees = root["coffees"]?.jsonArray ?: return
            for (elem in coffees) {
                val item = runCatching { elem.jsonObject }.getOrNull() ?: continue
                val enName = item["name"]?.jsonPrimitive?.content?.trim().orEmpty()
                if (enName.isEmpty()) continue
                val i18nObj = item["i18n"]?.let { runCatching { it.jsonObject }.getOrNull() } ?: continue
                val perLocale = mutableMapOf<String, BeanTranslationEntry>()
                for (code in listOf("fr", "zh")) {
                    val locObj = i18nObj[code]?.let { runCatching { it.jsonObject }.getOrNull() } ?: continue
                    perLocale[code] = BeanTranslationEntry(
                        name = locObj["name"]?.jsonPrimitive?.content?.trim().orEmpty(),
                        origin = locObj["origin"]?.jsonPrimitive?.content?.trim().orEmpty(),
                        tastingNotes = locObj["tastingNotes"]?.jsonPrimitive?.content?.trim().orEmpty()
                    )
                }
                if (perLocale.isNotEmpty()) {
                    map[enName.lowercase(Locale.ROOT)] = perLocale
                }
            }
        }
        translationsByEnglishName = map
    }

    fun localize(bean: CoffeeBeanEntity, language: AppLanguage): LocalizedBeanView {
        val entry = lookupEntry(bean.name, language)
        return LocalizedBeanView(
            name = entry?.name?.takeIf { it.isNotBlank() } ?: bean.name,
            roaster = localizeRoaster(bean.roaster, language),
            origin = entry?.origin?.takeIf { it.isNotBlank() } ?: bean.origin,
            process = localizeProcess(bean.process, language),
            variety = localizeVariety(bean.variety, language),
            tastingNotes = entry?.tastingNotes?.takeIf { it.isNotBlank() } ?: bean.tastingNotes
        )
    }

    fun localizeCoffeeName(rawName: String, language: AppLanguage): String {
        val entry = lookupEntry(rawName, language)
        return entry?.name?.takeIf { it.isNotBlank() } ?: rawName
    }

    fun localizeRoaster(rawRoaster: String, language: AppLanguage): String {
        val trimmed = rawRoaster.trim()
        if (trimmed.equals("Substance Café", ignoreCase = true) ||
            trimmed.equals("Substance Cafe", ignoreCase = true)
        ) {
            return when (language) {
                AppLanguage.CHINESE -> "巴黎 Substance"
                AppLanguage.FRENCH -> "Substance Café"
                AppLanguage.ENGLISH -> "Substance Café"
            }
        }
        return rawRoaster
    }

    fun localizeProcess(rawProcess: String, language: AppLanguage): String {
        val p = rawProcess.trim()
        if (p.isEmpty()) return ""
        val lower = p.lowercase(Locale.ROOT)
        return when {
            lower.contains("carbonic") || lower == "cm" -> when (language) {
                AppLanguage.CHINESE -> "二氧化碳浸渍（CM）"
                AppLanguage.FRENCH -> "Macération carbonique (CM)"
                AppLanguage.ENGLISH -> "Carbonic Maceration (CM)"
            }
            lower.contains("washed") && lower.contains("crd") -> when (language) {
                AppLanguage.CHINESE -> "水洗 CRD"
                AppLanguage.FRENCH -> "Lavé CRD"
                AppLanguage.ENGLISH -> "Washed CRD"
            }
            lower == "washed" || lower == "lavé" || lower == "lave" -> when (language) {
                AppLanguage.CHINESE -> "水洗"
                AppLanguage.FRENCH -> "Lavé"
                AppLanguage.ENGLISH -> "Washed"
            }
            lower == "natural" || lower == "nature" || lower.contains("shade dried natural") -> when (language) {
                AppLanguage.CHINESE -> "日晒"
                AppLanguage.FRENCH -> "Nature"
                AppLanguage.ENGLISH -> "Natural"
            }
            lower.contains("honey") -> when (language) {
                AppLanguage.CHINESE -> "蜜处理"
                AppLanguage.FRENCH -> "Honey"
                AppLanguage.ENGLISH -> "Honey"
            }
            lower.contains("anaerobic") -> when (language) {
                AppLanguage.CHINESE -> "厌氧处理"
                AppLanguage.FRENCH -> "Anaérobie"
                AppLanguage.ENGLISH -> "Anaerobic"
            }
            else -> p
        }
    }

    fun localizeVariety(rawVariety: String, language: AppLanguage): String {
        val v = rawVariety.trim()
        if (v.isEmpty()) return ""
        val lower = v.lowercase(Locale.ROOT)
        return when {
            lower == "geisha" || lower == "gesha" -> when (language) {
                AppLanguage.CHINESE -> "瑰夏"
                AppLanguage.FRENCH -> "Geisha"
                AppLanguage.ENGLISH -> "Geisha"
            }
            lower == "heirloom" -> when (language) {
                AppLanguage.CHINESE -> "埃塞原生种"
                AppLanguage.FRENCH -> "Heirloom"
                AppLanguage.ENGLISH -> "Heirloom"
            }
            lower == "pink bourbon" -> when (language) {
                AppLanguage.CHINESE -> "粉红波旁"
                AppLanguage.FRENCH -> "Bourbon Rose"
                AppLanguage.ENGLISH -> "Pink Bourbon"
            }
            else -> v
        }
    }

    fun roastAgeLabel(
        effectiveDays: Long?,
        storage: BeanStorageState,
        language: AppLanguage
    ): String = when (language) {
        AppLanguage.CHINESE -> when {
            effectiveDays == null -> "未设置烘焙日期"
            storage == BeanStorageState.FROZEN -> "冷冻（养豆 ${effectiveDays} 天）"
            effectiveDays == 0L -> "今日烘焙"
            else -> "养豆 ${effectiveDays} 天"
        }
        AppLanguage.FRENCH -> when {
            effectiveDays == null -> "Date de torréfaction non définie"
            storage == BeanStorageState.FROZEN -> "Congelé à ${effectiveDays} j"
            effectiveDays == 0L -> "Torréfié aujourd'hui"
            effectiveDays == 1L -> "1 jour depuis torréfaction"
            else -> "$effectiveDays jours depuis torréfaction"
        }
        AppLanguage.ENGLISH -> when {
            effectiveDays == null -> "Roast date not set"
            storage == BeanStorageState.FROZEN -> "Frozen at ${effectiveDays}d since roast"
            effectiveDays == 0L -> "Roasted today"
            effectiveDays == 1L -> "1 day since roast"
            else -> "$effectiveDays days since roast"
        }
    }

    fun brewThisBeanLabel(language: AppLanguage): String = when (language) {
        AppLanguage.CHINESE -> "用此豆冲煮"
        AppLanguage.FRENCH -> "Extraire ce café"
        AppLanguage.ENGLISH -> "Brew This Bean"
    }

    /**
     * Localizes default pour schedule notes into EN / FR / ZH while preserving custom user notes.
     */
    fun localizePourNote(rawNote: String, language: AppLanguage): String {
        val n = rawNote.trim()
        if (n.isEmpty()) return ""
        val lower = n.lowercase(Locale.ROOT)
        return when {
            lower == "bloom • fast spiral" -> when (language) {
                AppLanguage.CHINESE -> "闷蒸 • 快速绕圈"
                AppLanguage.FRENCH -> "Bloom • spirale rapide"
                AppLanguage.ENGLISH -> "Bloom • fast spiral"
            }
            lower == "big horizontal spiral" -> when (language) {
                AppLanguage.CHINESE -> "大范围水平绕圈"
                AppLanguage.FRENCH -> "Grande spirale horizontale"
                AppLanguage.ENGLISH -> "Big horizontal spiral"
            }
            lower == "high agitation spiral" -> when (language) {
                AppLanguage.CHINESE -> "高扰动螺旋注水"
                AppLanguage.FRENCH -> "Spirale haute agitation"
                AppLanguage.ENGLISH -> "High agitation spiral"
            }
            lower == "push to bed edges" -> when (language) {
                AppLanguage.CHINESE -> "注水至粉床边缘"
                AppLanguage.FRENCH -> "Verser jusqu'aux bords"
                AppLanguage.ENGLISH -> "Push to bed edges"
            }
            lower.startsWith("final spiral") -> when (language) {
                AppLanguage.CHINESE -> "尾段绕圈 • 3:00–3:15 完成"
                AppLanguage.FRENCH -> "Spirale finale • 3:00–3:15"
                AppLanguage.ENGLISH -> "Final spiral • draw down 3:00–3:15"
            }
            lower == "spiral pour" -> when (language) {
                AppLanguage.CHINESE -> "螺旋注水"
                AppLanguage.FRENCH -> "Versement en spirale"
                AppLanguage.ENGLISH -> "Spiral pour"
            }
            lower == "single pour" -> when (language) {
                AppLanguage.CHINESE -> "一刀流注水"
                AppLanguage.FRENCH -> "Versement unique"
                AppLanguage.ENGLISH -> "Single pour"
            }
            else -> n
        }
    }

    /**
     * Localizes default preset/ledger loaded banners in BrewTrackerScreen.
     */
    fun localizeLoadedFromLabel(rawLabel: String, language: AppLanguage): String {
        val lower = rawLabel.lowercase(Locale.ROOT)
        return when {
            lower.contains("loaded from ledger") -> when (language) {
                AppLanguage.CHINESE -> "已从历史记录加载配方"
                AppLanguage.FRENCH -> "Recette chargée depuis le journal"
                AppLanguage.ENGLISH -> rawLabel
            }
            lower.contains("substance v60") -> when (language) {
                AppLanguage.CHINESE -> "Substance V60 预设 • 12g → 200g • 5段"
                AppLanguage.FRENCH -> "Préréglage Substance V60 • 12g → 200g • 5 versements"
                AppLanguage.ENGLISH -> rawLabel
            }
            lower.contains("substance bloom") -> when (language) {
                AppLanguage.CHINESE -> "Substance Bloom 预设 • 20g → 54g • 91°C"
                AppLanguage.FRENCH -> "Préréglage Substance Bloom • 20g → 54g • 91°C"
                AppLanguage.ENGLISH -> rawLabel
            }
            lower.contains("dialed-in") -> when (language) {
                AppLanguage.CHINESE -> "已加载上次调好的配方"
                AppLanguage.FRENCH -> "Dernière recette réglée chargée"
                AppLanguage.ENGLISH -> rawLabel
            }
            lower.contains("last brew") -> when (language) {
                AppLanguage.CHINESE -> "已加载上次冲煮配方"
                AppLanguage.FRENCH -> "Dernière recette chargée"
                AppLanguage.ENGLISH -> rawLabel
            }
            else -> rawLabel
        }
    }

    /**
     * Multilingual search helper: returns all known localized strings (EN/FR/ZH name, origin,
     * tasting notes) for [englishName] so searching in any language finds matching beans & logs.
     */
    fun allSearchableTextFor(englishName: String): String {
        val locales = translationsByEnglishName[englishName.trim().lowercase(Locale.ROOT)] ?: return englishName
        return buildString {
            append(englishName)
            locales.values.forEach { entry ->
                if (entry.name.isNotBlank()) append(' ').append(entry.name)
                if (entry.origin.isNotBlank()) append(' ').append(entry.origin)
                if (entry.tastingNotes.isNotBlank()) append(' ').append(entry.tastingNotes)
            }
        }
    }

    private fun lookupEntry(rawName: String, language: AppLanguage): BeanTranslationEntry? {
        if (language == AppLanguage.ENGLISH) return null
        val key = rawName.trim().lowercase(Locale.ROOT)
        return translationsByEnglishName[key]?.get(language.code)
    }
}
