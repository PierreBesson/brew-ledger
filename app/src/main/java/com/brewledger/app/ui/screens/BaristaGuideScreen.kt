package com.brewledger.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private data class DialInDiagnosis(
    val title: String,
    val symptom: String,
    val steps: List<String>
)

private val diagnoses = listOf(
    DialInDiagnosis(
        title = "Sour / Fast",
        symptom = "Sharp acidity, thin body, or under-developed sweetness.",
        steps = listOf(
            "1. Extend your Pre-Infusion / Bloom (15–20s) to wet the puck evenly before main flow.",
            "2. Push to a longer ratio (1:2.5 to 1:3) — especially for light/ultra-light washed beans.",
            "3. Grind finer or raise water temperature by 1°C (93.5–95°C for dense light roasts)."
        )
    ),
    DialInDiagnosis(
        title = "Bitter / Slow",
        symptom = "Harsh, dry, astringent finish, or choked flow.",
        steps = listOf(
            "1. Grind coarser and lower peak pressure (try 6 bar or a Turbo Shot).",
            "2. Add a bottom Paper Filter (PF) to speed flow and cut harsh fines.",
            "3. Shorten ratio slightly or lower water temperature by 1–2°C."
        )
    ),
    DialInDiagnosis(
        title = "Sour + Bitter",
        symptom = "Both sharp and astringent at once — uneven extraction / channeling.",
        steps = listOf(
            "1. Use thorough WDT or controlled vertical prep (Hog/needle) + gentle, level tamp.",
            "2. Try a slower, lower-pressure bloom so water doesn't fracture the puck.",
            "3. Check basket headspace and pair a top Puck Screen (PS) with even distribution."
        )
    ),
    DialInDiagnosis(
        title = "Muted / Flat",
        symptom = "Balanced timing, yet lacking clarity, florals, or sparkle.",
        steps = listOf(
            "1. Check water chemistry — high alkalinity/hardness buffers acidity. Aim for soft 30–60 ppm water.",
            "2. Rest ultra-light beans 2–5 weeks, then vacuum-freeze single doses at peak flavor.",
            "3. Stir the espresso thoroughly and let it cool 60s — delicate fruit & floral notes open up warm."
        )
    )
)

@Composable
fun BaristaGuideScreen(
    modifier: Modifier = Modifier
) {
    var selectedDiagnosisIndex by remember { mutableStateOf(0) }
    val selected = diagnoses[selectedDiagnosisIndex]

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column {
            Text("Barista Dial-In Guide", style = MaterialTheme.typography.headlineSmall)
            Text(
                text = "Clarity-first espresso craft inspired by Home Cafe & Substance Café.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Interactive Taste-to-Adjustment Compass
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "ADJUST BY TASTE",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    diagnoses.take(2).forEachIndexed { idx, item ->
                        FilterChip(
                            selected = selectedDiagnosisIndex == idx,
                            onClick = { selectedDiagnosisIndex = idx },
                            label = { Text(item.title) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    diagnoses.drop(2).forEachIndexed { offset, item ->
                        val idx = offset + 2
                        FilterChip(
                            selected = selectedDiagnosisIndex == idx,
                            onClick = { selectedDiagnosisIndex = idx },
                            label = { Text(item.title) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = selected.symptom,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        selected.steps.forEach { step ->
                            Text(
                                text = step,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Substance Café Method Card
        GuideReferenceCard(
            eyebrow = "SUBSTANCE CAFÉ PHILOSOPHY",
            title = "Clarity-First Modern Espresso",
            rows = listOf(
                "Long Bloom + High Ratio" to "Try a 15–20s bloom followed by rapid flow to 1:2.5–1:3.5 to unlock juicy fruit & florals without harshness",
                "Rest & Freeze at Peak" to "Let ultra-light beans rest 3–6 weeks, then freeze single doses and grind frozen for uniform particles",
                "Smell, Stir & Let Cool" to "Always smell dry grounds first, stir the espresso to homogenize layers, and judge sweetness as it cools"
            )
        )

        // Water & Milk Craft Card
        GuideReferenceCard(
            eyebrow = "WATER & MILK CRAFT",
            title = "Ingredients Beyond the Bean",
            rows = listOf(
                "Soft Water (30–60 ppm)" to "Low-alkalinity, low-mineral water keeps acidity transparent instead of chalky or muted",
                "Freeze-Distilled Milk" to "Concentrating fresh whole milk (never UHT) creates dessert-like natural sweetness for cortados & flat whites"
            )
        )

        // Ratio Reference Card
        GuideReferenceCard(
            eyebrow = "ESPRESSO RATIOS",
            title = "Style by Brew Ratio",
            rows = listOf(
                "Ristretto (1:1.5)" to "Syrupy, intense, sweet — classic for darker roasts & milk drinks",
                "Normale (1:2.0)" to "Balanced everyday espresso in 24–34s",
                "Substance Bloom (1:3.0)" to "High clarity, tea-like sweetness for light single-origins",
                "Concentrate (1:4.0)" to "Concentrated filter-style soup shot for ultra-light lots"
            )
        )

        // Puck Prep Card
        GuideReferenceCard(
            eyebrow = "PUCK PREP (PF, PS & HOG)",
            title = "Even Extraction Tools",
            rows = listOf(
                "Bottom Paper Filter (PF)" to "Speeds flow and reduces micro-fines, allowing higher extraction yields with cleaner finish",
                "Puck Screen (PS)" to "Diffuses shower-screen impact and keeps puck top intact during bloom",
                "WDT & Controlled Prep" to "Eliminate clumps and uneven density before tamping; keep headspace consistent"
            )
        )

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun GuideReferenceCard(
    eyebrow: String,
    title: String,
    rows: List<Pair<String, String>>
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = eyebrow,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
                fontWeight = FontWeight.Bold
            )
            Text(title, style = MaterialTheme.typography.titleLarge)
            rows.forEach { (key, desc) ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = key,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = desc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
