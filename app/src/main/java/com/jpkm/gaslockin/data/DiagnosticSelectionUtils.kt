package com.jpkm.gaslockin.data

enum class DiagnosticPreset(
    val label: String,
    val targetQuestions: Int,
    val durationMinutes: Int
) {
    QUICK("Quick", 6, 9),
    BALANCED("Balanced", 8, 12),
    EXTENDED("Extended", 12, 18)
}

data class PlannedDiagnosticItem(
    val unit: UnitEntity,
    val material: MaterialEntity,
    val format: String,
    val orderIndex: Int
)

object DiagnosticSelectionUtils {

    private val FORMAT_CYCLE = listOf(
        QuestionFormat.MULTIPLE_CHOICE,
        QuestionFormat.FILL_BLANK,
        QuestionFormat.MULTIPLE_CHOICE,
        QuestionFormat.SHORT_ANSWER
    )

    fun matchMaterialForUnit(
        unit: UnitEntity,
        materials: List<MaterialEntity>
    ): MaterialEntity {
        require(materials.isNotEmpty()) { "At least one uploaded file is required." }

        val ref = unit.sourceReference.lowercase()
        val slides = materials.filter { it.kind == MaterialKind.SLIDE }

        findByExactName(ref, slides)?.let { return it }
        findByExactName(ref, materials)?.let { return it }
        findByStem(ref, slides)?.let { return it }
        findByStem(ref, materials)?.let { return it }

        return slides.firstOrNull() ?: materials.first()
    }

    fun selectDiagnosticItems(
        units: List<UnitEntity>,
        materials: List<MaterialEntity>,
        targetCount: Int
    ): List<PlannedDiagnosticItem> {
        if (units.isEmpty() || materials.isEmpty() || targetCount <= 0) {
            return emptyList()
        }

        val confirmedUnits = units.filter { it.isConfirmed }.ifEmpty { units }
        val limit = minOf(targetCount, confirmedUnits.size)

        val unitToMaterial = confirmedUnits.associateWith { unit ->
            matchMaterialForUnit(unit, materials)
        }

        val sortedGroups = confirmedUnits
            .groupBy { unit -> unitToMaterial.getValue(unit).id }
            .values
            .map { group ->
                group.sortedWith(
                    compareByDescending<UnitEntity> { it.pastPaperWeight ?: -1 }
                        .thenBy { it.sortOrder }
                        .thenBy { it.id }
                ).toMutableList()
            }
            .sortedWith(
                compareByDescending<MutableList<UnitEntity>> { group ->
                    group.maxOfOrNull { it.pastPaperWeight ?: -1 } ?: -1
                }.thenBy { group ->
                    unitToMaterial.getValue(group.first()).id
                }
            )

        val selectedUnits = mutableListOf<UnitEntity>()
        while (selectedUnits.size < limit) {
            var addedInPass = false
            for (group in sortedGroups) {
                if (group.isNotEmpty() && selectedUnits.size < limit) {
                    selectedUnits.add(group.removeAt(0))
                    addedInPass = true
                }
            }
            if (!addedInPass) break
        }

        val formats = assignFormats(selectedUnits.size)
        return selectedUnits.mapIndexed { index, unit ->
            PlannedDiagnosticItem(
                unit = unit,
                material = unitToMaterial.getValue(unit),
                format = formats[index],
                orderIndex = index
            )
        }
    }

    fun formatSecondsAsClock(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        val minutes = safe / 60
        val seconds = safe % 60
        return "%02d:%02d".format(minutes, seconds)
    }

    internal fun assignFormats(count: Int): List<String> {
        return when (count) {
            0 -> emptyList()
            1 -> listOf(QuestionFormat.MULTIPLE_CHOICE)
            2 -> listOf(QuestionFormat.MULTIPLE_CHOICE, QuestionFormat.FILL_BLANK)
            3 -> listOf(
                QuestionFormat.MULTIPLE_CHOICE,
                QuestionFormat.FILL_BLANK,
                QuestionFormat.SHORT_ANSWER
            )
            else -> List(count) { index -> FORMAT_CYCLE[index % FORMAT_CYCLE.size] }
        }
    }

    private fun findByExactName(refLower: String, candidates: List<MaterialEntity>): MaterialEntity? {
        return candidates
            .sortedByDescending { it.displayName.length }
            .firstOrNull { refLower.contains(it.displayName.lowercase()) }
    }

    private fun findByStem(refLower: String, candidates: List<MaterialEntity>): MaterialEntity? {
        return candidates
            .map { it to it.displayName.substringBeforeLast('.').trim().lowercase() }
            .filter { (_, stem) -> stem.length >= 3 }
            .sortedByDescending { (_, stem) -> stem.length }
            .firstOrNull { (_, stem) -> refLower.contains(stem) }
            ?.first
    }
}
