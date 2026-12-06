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

data class BeanMetaEntry(
    val processCategory: String = "",
    val flavorProfile: String = ""
)

data class LocalizedBeanView(
    val name: String,
    val roaster: String,
    val origin: String,
    val process: String,
    val variety: String,
    val tastingNotes: String,
    val processCategory: String = "",
    val flavorProfile: String = ""
)

/**
 * Backward-compatible multilingual localizer (EN / FR / ZH) for preset Substance Café
 * beans and common specialty-coffee tags. Reads i18n & metadata blocks directly from
 * assets/substance_coffees.json so existing Room DB rows, beanIds, and custom user beans
 * require zero schema migration.
 */
object BeanLocalizer {
    private const val ASSET_FILE = "substance_coffees.json"
    private val json = Json { ignoreUnknownKeys = true }

    // Keyed by lowercase English name -> Map<languageCode, BeanTranslationEntry>
    @Volatile
    private var translationsByEnglishName: Map<String, Map<String, BeanTranslationEntry>> = emptyMap()

    // Keyed by lowercase English name -> BeanMetaEntry
    @Volatile
    private var metaByEnglishName: Map<String, BeanMetaEntry> = emptyMap()

    fun initialize(context: Context) {
        val raw = runCatching {
            context.assets.open(ASSET_FILE).bufferedReader().use { it.readText() }
        }.getOrNull() ?: return
        loadFromJson(raw)
    }

    fun loadFromJson(rawJson: String) {
        val map = mutableMapOf<String, Map<String, BeanTranslationEntry>>()
        val metaMap = mutableMapOf<String, BeanMetaEntry>()
        runCatching {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val coffees = root["coffees"]?.jsonArray ?: return
            for (elem in coffees) {
                val item = runCatching { elem.jsonObject }.getOrNull() ?: continue
                val enName = item["name"]?.jsonPrimitive?.content?.trim().orEmpty()
                if (enName.isEmpty()) continue
                val key = enName.lowercase(Locale.ROOT)
                val procCat = item["processCategory"]?.jsonPrimitive?.content?.trim().orEmpty()
                val flavProf = item["flavorProfile"]?.jsonPrimitive?.content?.trim().orEmpty()
                if (procCat.isNotEmpty() || flavProf.isNotEmpty()) {
                    metaMap[key] = BeanMetaEntry(processCategory = procCat, flavorProfile = flavProf)
                }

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
                    map[key] = perLocale
                }
            }
        }
        translationsByEnglishName = map
        metaByEnglishName = metaMap
    }

    fun localize(bean: CoffeeBeanEntity, language: AppLanguage): LocalizedBeanView {
        val entry = lookupEntry(bean.name, language)
        val meta = metaByEnglishName[bean.name.trim().lowercase(Locale.ROOT)]
        val resolvedProcessCat = meta?.processCategory?.takeIf { it.isNotBlank() }
            ?: inferProcessCategory(bean.process, bean.name)
        val resolvedFlavor = meta?.flavorProfile?.takeIf { it.isNotBlank() }
            ?: inferFlavorProfile(bean.tastingNotes)
        return LocalizedBeanView(
            name = entry?.name?.takeIf { it.isNotBlank() } ?: bean.name,
            roaster = localizeRoaster(bean.roaster, language),
            origin = entry?.origin?.takeIf { it.isNotBlank() } ?: bean.origin,
            process = localizeProcess(bean.process, language),
            variety = localizeVariety(bean.variety, language),
            tastingNotes = entry?.tastingNotes?.takeIf { it.isNotBlank() } ?: bean.tastingNotes,
            processCategory = resolvedProcessCat,
            flavorProfile = resolvedFlavor
        )
    }

    fun flavorProfileLabel(flavorProfile: String, language: AppLanguage): String =
        when (flavorProfile.lowercase(Locale.ROOT)) {
            "floral" -> when (language) {
                AppLanguage.CHINESE -> "花香"
                AppLanguage.FRENCH -> "Floral"
                AppLanguage.ENGLISH -> "Floral"
            }
            "fruity" -> when (language) {
                AppLanguage.CHINESE -> "果香"
                AppLanguage.FRENCH -> "Fruité"
                AppLanguage.ENGLISH -> "Fruity"
            }
            "chocolate" -> when (language) {
                AppLanguage.CHINESE -> "巧克力"
                AppLanguage.FRENCH -> "Chocolat"
                AppLanguage.ENGLISH -> "Chocolate"
            }
            else -> ""
        }

    fun processCategoryLabel(processCategory: String, language: AppLanguage): String =
        when (processCategory.lowercase(Locale.ROOT)) {
            "washed" -> when (language) {
                AppLanguage.CHINESE -> "水洗"
                AppLanguage.FRENCH -> "Lavé"
                AppLanguage.ENGLISH -> "Washed"
            }
            "natural" -> when (language) {
                AppLanguage.CHINESE -> "日晒"
                AppLanguage.FRENCH -> "Nature"
                AppLanguage.ENGLISH -> "Natural"
            }
            "hybrid" -> when (language) {
                AppLanguage.CHINESE -> "混合处理"
                AppLanguage.FRENCH -> "Hybride"
                AppLanguage.ENGLISH -> "Hybrid"
            }
            "honey" -> when (language) {
                AppLanguage.CHINESE -> "蜜处理"
                AppLanguage.FRENCH -> "Honey"
                AppLanguage.ENGLISH -> "Honey"
            }
            else -> ""
        }

    fun inferProcessCategory(process: String, name: String = ""): String {
        val text = "$process $name".lowercase(Locale.ROOT)
        return when {
            listOf("honey", "miel", "蜜处理").any { it in text } -> "honey"
            listOf("hybrid", "hybride", "carbonic", "anaerobic", "anaérobie", "thermal", "cm").any { it in text } -> "hybrid"
            listOf("natural", "nature", "umbra", "shade dried", "日晒").any { it in text } -> "natural"
            listOf("washed", "lavé", "lave", "crd", "drd", "水洗").any { it in text } -> "washed"
            else -> ""
        }
    }

    fun inferFlavorProfile(tastingNotes: String): String {
        val text = tastingNotes.lowercase(Locale.ROOT)
        if (text.isBlank()) return ""
        val floral = listOf("floral", "jasmine", "jasmin", "violet", "rose", "blossom", "flower", "bergamot", "bergamote", "earl grey", "fleur", "茉莉", "花香").count { it in text }
        val fruity = listOf("fruit", "peach", "pêche", "mango", "mangue", "berry", "strawberry", "fraise", "blueberry", "myrtille", "passion", "lychee", "litchi", "orange", "papaya", "guava", "cherry", "grapefruit", "nectarine", "jackfruit", "果香", "白桃", "芒果", "草莓").count { it in text }
        val choco = listOf("chocolate", "chocolat", "cocoa", "cacao", "caramel", "hazelnut", "noisette", "praline", "nutty", "toffee", "可可", "巧克力", "焦糖").count { it in text }
        val best = maxOf(floral, fruity, choco)
        return when {
            best == 0 -> ""
            floral == best -> "floral"
            fruity == best -> "fruity"
            else -> "chocolate"
        }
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
                AppLanguage.CHINESE -> "已从历史记录加载参数"
                AppLanguage.FRENCH -> "Paramètres chargés depuis le journal"
                AppLanguage.ENGLISH -> "Settings loaded from log"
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
                AppLanguage.CHINESE -> "已应用你调好的参数"
                AppLanguage.FRENCH -> "Vos paramètres validés appliqués"
                AppLanguage.ENGLISH -> "Your dialed-in settings applied"
            }
            lower.contains("last brew") -> when (language) {
                AppLanguage.CHINESE -> "已应用你上次的参数"
                AppLanguage.FRENCH -> "Vos derniers paramètres appliqués"
                AppLanguage.ENGLISH -> "Your last brew settings applied"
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
