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
            "1. Espresso: Extend pre-wetting bloom (18–20s) or push ratio toward 1:2.7–1:3.",
            "2. Filter: Grind slightly finer or increase spiral agitation to reach 3:00–3:15 drawdown.",
            "3. Raise water temperature 1–2°C if beans are ultra-dense."
        )
    ),
    DialInDiagnosis(
        title = "Bitter / Slow",
        symptom = "Harsh, dry, astringent finish, or stalled drawdown.",
        steps = listOf(
            "1. Grind coarser so flow opens up cleanly.",
            "2. Filter: Use fast CAFEC Abaca papers and avoid pouring too high.",
            "3. Drop water temperature 1–2°C (e.g., 91°C → 89°C) or shorten ratio."
        )
    ),
    DialInDiagnosis(
        title = "Sour + Bitter",
        symptom = "Both sharp and astringent at once — uneven extraction / channeling.",
        steps = listOf(
            "1. Espresso: Use palm tap + Hog puck irrigator once before tamping level.",
            "2. Filter: Pour big horizontal spirals all the way to the bed edges to prevent cratering.",
            "3. Ensure a slow, even pre-wetting bloom so water saturates uniformly."
        )
    ),
    DialInDiagnosis(
        title = "Muted / Flat",
        symptom = "Balanced timing, yet lacking clarity, florals, or sparkle.",
        steps = listOf(
            "1. Check water chemistry — aim for soft water with 2GH/1KH or 1GH/1KH ratio.",
            "2. Rest beans properly: 1 week after roast for filter, 10+ days for espresso.",
            "3. Stir well and taste hot, warm, and cool — florals & sweetness open up as it cools."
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
                text = "Espresso & Filter craft inspired by Joachim Morceau (Substance Café).",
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

        // Sensory Scale (1–5) Reference Card
        GuideReferenceCard(
            eyebrow = "SENSORY SCALE (1–5)",
            title = "How to Score Your Cup",
            rows = listOf(
                "Sweetness" to "1–2: Chalky, hollow, or harsh • 3: Balanced caramel/cane • 4–5: Syrupy, ripe fruit, honey, lingering sweet finish",
                "Clarity" to "1–2: Muddy, blended together • 3: 1–2 distinct notes • 4–5: Transparent & layered — clear florals, fruit, and finish",
                "Acidity" to "1–2: Flat or muted • 3: Soft, rounded • 4–5: Vivid, juicy, sparkling (good acidity makes your mouth water; sour puckers)",
                "Body" to "1–2: Tea-like, crisp, light • 3: Silky, juicy medium • 4–5: Creamy, syrupy, velvety heavy weight"
            )
        )

        // Substance Filter V60 5-Pour Recipe Card
        GuideReferenceCard(
            eyebrow = "SUBSTANCE FILTER METHOD",
            title = "Substance V60 • 12g / 200g • 5 Pours",
            rows = listOf(
                "Gear & Water" to "Hario V60 ceramic, CAFEC Abaca paper (rinse with 100g), 91°C water (2GH/1KH)",
                "5-Pour Clock" to "0:00 → 30g bloom • 0:30 → 70g • 1:00 → 110g • 1:30 → 160g • 2:00 → 200g",
                "Agitation" to "Fast 3–4s pours with big horizontal spirals reaching the edges of the coffee bed",
                "Drawdown" to "Target 3:00–3:15 total; remove dripper 10s after water disappears from the top bed"
            )
        )

        // Substance Café Espresso Card
        GuideReferenceCard(
            eyebrow = "SUBSTANCE ESPRESSO METHOD",
            title = "Long Pre-Wetting & Clarity",
            rows = listOf(
                "Recipe" to "20g dose at 91°C, 18–20s pre-wetting bloom, then pull to 1:2.2–1:2.7 (~28s total)",
                "Puck Prep" to "Clean dry basket, palm tap distribution, Hog puck irrigator once in & out, then tamp",
                "Resting" to "Rest 1 week after roasting for filter and 10+ days for espresso; freeze doses at peak",
                "Tasting Ritual" to "Smell dry grounds, stir the cup well, and evaluate hot → warm → cold"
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
