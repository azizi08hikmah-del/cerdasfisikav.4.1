package com.example.data

enum class ClassLevel(val code: String, val label: String, val tagline: String) {
    X("X", "Kelas X", "Besaran, Gerak Lurus & Hukum Newton"),
    XI("XI", "Kelas XI", "Usaha Energi, Fluida & Gelombang"),
    XII("XII", "Kelas XII", "Listrik, Elektromagnetik & Fisika Modern");

    companion object {
        fun fromCode(code: String): ClassLevel =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: X
    }
}

enum class QuestionType(val firestoreValue: String, val label: String) {
    PILIHAN_GANDA("PILIHAN_GANDA", "Pilihan Ganda (5 Opsi)"),
    KOMPLEKS("KOMPLEKS", "PG Kompleks (2–3 Jawaban)"),
    BENAR_SALAH("BENAR_SALAH", "Benar / Salah");

    companion object {
        fun fromString(raw: String): QuestionType =
            entries.firstOrNull { it.firestoreValue == raw || it.name == raw } ?: PILIHAN_GANDA
    }
}

enum class DifficultyLevel(val firestoreValue: String, val label: String, val defaultPoints: Int) {
    MUDAH("MUDAH", "Mudah", 10),
    SEDANG("SEDANG", "Sedang", 20),
    SULIT("SULIT", "Sulit", 35);

    companion object {
        fun fromString(raw: String): DifficultyLevel =
            entries.firstOrNull { it.firestoreValue == raw || it.name == raw } ?: MUDAH
    }
}

enum class InteractiveWidgetType {
    VERNIER_CALIPER_SIM,
    KINEMATICS_GLBB_SIM,
    NEWTON_FORCE_SIM,
    HYDROSTATIC_PRESSURE_SIM,
    WAVE_OSCILLATION_SIM,
    ELECTRIC_CIRCUIT_SIM,
    NONE
}

enum class AssessmentMode(val label: String, val firestoreValue: String) {
    LATIHAN("Latihan Terpandu", "LATIHAN"),
    QUIZ("Kuis 30 Kartu", "QUIZ"),
    ULANGAN("Ulangan Fisika", "ULANGAN");

    companion object {
        fun fromString(raw: String): AssessmentMode =
            entries.firstOrNull { it.firestoreValue == raw || it.name == raw } ?: LATIHAN
    }
}

data class PhysicsChapter(
    val id: String,
    val classLevel: ClassLevel,
    val number: Int,
    val title: String,
    val description: String,
)

data class PhysicsSubChapter(
    val id: String,
    val classLevel: ClassLevel,
    val chapterId: String,
    val chapterTitle: String,
    val title: String,
    val summary: String,
    val contentBody: String,
    val formula: String = "",
    val keyPoint: String = "",
    val exampleDetail: String = "",
    val estimatedMinutes: Int = 8,
    val widgetType: InteractiveWidgetType = InteractiveWidgetType.NONE,
    val imageUri: String = "",
    val videoUri: String = "",
    val simulationUrl: String = "",
    val isCustomAdmin: Boolean = false,
) {
    fun imageUriList(): List<String> = MaterialMediaListCodec.decode(imageUri)
    fun videoUriList(): List<String> = MaterialMediaListCodec.decode(videoUri)
    fun simulationUrlList(): List<String> = MaterialMediaListCodec.decode(simulationUrl)
}

object MaterialMediaListCodec {
    const val MAX_ENCODED_LENGTH = 4000
    private val SPLIT_REGEX = Regex("""[\r\n|]+""")

    fun decode(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(SPLIT_REGEX)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    fun encode(items: List<String>, maxLength: Int = MAX_ENCODED_LENGTH): String {
        val clean = items.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (clean.isEmpty()) return ""
        val builder = StringBuilder()
        for (item in clean) {
            if (builder.isEmpty()) {
                if (item.length <= maxLength) {
                    builder.append(item)
                } else {
                    builder.append(item.take(maxLength))
                    break
                }
            } else {
                if (builder.length + 1 + item.length <= maxLength) {
                    builder.append('\n').append(item)
                } else {
                    break
                }
            }
        }
        return builder.toString()
    }

    fun rewrite(raw: String?, transform: (String) -> String): String {
        val list = decode(raw).map { transform(it).trim() }.filter { it.isNotEmpty() }
        return encode(list)
    }
}

data class ChapterRenumberUpdate(
    val builtInChapterId: String?,
    val oldTitle: String,
    val newTitle: String
)

data class PhysicsQuestion(
    val id: String,
    val classLevel: ClassLevel,
    val chapterId: String,
    val subChapterId: String,
    val topicTag: String,
    val questionType: QuestionType,
    val difficultyLevel: DifficultyLevel,
    val points: Int,
    val prompt: String,
    val options: List<String>,
    val correctIndices: Set<Int>,
    val hint: String,
    val explanation: String,
    val imageUri: String = "",
) {
    fun isCorrectSelection(selected: Set<Int>): Boolean =
        selected.isNotEmpty() && selected == correctIndices

    fun withShuffledOptions(): PhysicsQuestion {
        if (questionType == QuestionType.BENAR_SALAH || options.size <= 1) return this
        val indexed = options.mapIndexed { idx, text -> idx to text }.shuffled()
        val newOptions = indexed.map { it.second }
        val newCorrect = indexed.mapIndexedNotNull { newIdx, (oldIdx, _) ->
            if (oldIdx in correctIndices) newIdx else null
        }.toSet()
        return copy(options = newOptions, correctIndices = newCorrect)
    }
}

data class UlanganChapterPackage(
    val packageKey: String,
    val classLevel: ClassLevel,
    val chapterOrderKey: String,
    val chapterTitle: String,
    val description: String,
    val subChapterIds: Set<String>,
    val chapterIds: Set<String>,
    val isBuiltIn: Boolean
)
