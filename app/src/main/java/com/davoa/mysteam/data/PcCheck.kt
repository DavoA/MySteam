package com.davoa.mysteam.data

/**
 * Rough "will it run on my PC" check. It compares the video card and RAM named in
 * Steam's requirements with the user's PC using an approximate performance score.
 */
object PcCheck {

    enum class Verdict { RECOMMENDED, MINIMUM, BELOW, UNKNOWN }

    data class Result(
        val verdict: Verdict,
        val myGpu: Int?,
        val minGpu: Int?,
        val recGpu: Int?,
        val minRam: Int?,
        val recRam: Int?,
        val myRam: Int,
    )

    private data class Model(val regex: Regex, val score: Int, val length: Int)

    private fun nv(base: String, suffix: String?, score: Int) = model("(?:GTX|RTX|GT)\\s*", base, suffix, score)
    private fun amd(base: String, suffix: String?, score: Int) = model("RX\\s*", base, suffix, score)

    private fun model(prefix: String, base: String, suffix: String?, score: Int): Model {
        val tail = if (suffix != null) {
            "\\s*-?\\s*$suffix(?![A-Z0-9])"
        } else {
            "(?!\\s*-?\\s*(?:TI|SUPER|XTX|XT|GRE))(?![A-Z0-9])"
        }
        return Model(Regex("(?<![A-Z0-9])$prefix$base$tail"), score, base.length + (suffix?.length ?: 0))
    }

    private val MODELS: List<Model> = listOf(
        // NVIDIA
        nv("710", null, 3), nv("730", null, 4), nv("1030", null, 8),
        nv("650", null, 6), nv("650", "TI", 8), nv("660", null, 9), nv("660", "TI", 10), nv("670", null, 11), nv("680", null, 12),
        nv("750", null, 8), nv("750", "TI", 10), nv("760", null, 11), nv("770", null, 13), nv("780", null, 16), nv("780", "TI", 19),
        nv("950", null, 14), nv("960", null, 17), nv("970", null, 25), nv("980", null, 30), nv("980", "TI", 38),
        nv("1050", null, 17), nv("1050", "TI", 21), nv("1060", null, 34), nv("1070", null, 46), nv("1070", "TI", 51),
        nv("1080", null, 56), nv("1080", "TI", 72),
        nv("1630", null, 15), nv("1650", null, 28), nv("1650", "SUPER", 36), nv("1660", null, 40),
        nv("1660", "SUPER", 45), nv("1660", "TI", 46),
        nv("2060", null, 58), nv("2060", "SUPER", 67), nv("2070", null, 70), nv("2070", "SUPER", 78),
        nv("2080", null, 83), nv("2080", "SUPER", 87), nv("2080", "TI", 105),
        nv("3050", null, 50), nv("3060", null, 72), nv("3060", "TI", 90), nv("3070", null, 105), nv("3070", "TI", 112),
        nv("3080", null, 130), nv("3080", "TI", 145), nv("3090", null, 150), nv("3090", "TI", 160),
        nv("4060", null, 85), nv("4060", "TI", 100), nv("4070", null, 128), nv("4070", "SUPER", 146),
        nv("4070", "TI", 155), nv("4080", null, 190), nv("4080", "SUPER", 195), nv("4090", null, 250),
        nv("5050", null, 75), nv("5060", null, 100), nv("5060", "TI", 115), nv("5070", null, 160), nv("5070", "TI", 190),
        nv("5080", null, 215), nv("5090", null, 300),
        // AMD
        amd("460", null, 12), amd("470", null, 22), amd("480", null, 27), amd("550", null, 10), amd("560", null, 14),
        amd("570", null, 29), amd("580", null, 32), amd("590", null, 35),
        model("RADEON\\s*", "VEGA\\s*56", null, 45), model("RADEON\\s*", "VEGA\\s*64", null, 52),
        model("(?:RADEON\\s*)?", "VEGA\\s*56", null, 45), model("(?:RADEON\\s*)?", "VEGA\\s*64", null, 52),
        amd("5500", "XT", 33), amd("5600", "XT", 55), amd("5700", null, 62), amd("5700", "XT", 70),
        amd("6400", null, 20), amd("6500", "XT", 27), amd("6600", null, 68), amd("6600", "XT", 78), amd("6650", "XT", 82),
        amd("6700", null, 92), amd("6700", "XT", 100), amd("6750", "XT", 105), amd("6800", null, 125),
        amd("6800", "XT", 145), amd("6900", "XT", 155), amd("6950", "XT", 165),
        amd("7600", null, 82), amd("7600", "XT", 88), amd("7700", "XT", 120), amd("7800", "XT", 145),
        amd("7900", "GRE", 160), amd("7900", "XT", 185), amd("7900", "XTX", 215),
        amd("9060", "XT", 110), amd("9070", null, 170), amd("9070", "XT", 195),
        model("R9\\s*", "290X?", null, 25), model("R9\\s*", "390X?", null, 30), model("R9\\s*", "380X?", null, 18),
        model("R9\\s*", "280X?", null, 17), model("R9\\s*", "270X?", null, 13), model("R7\\s*", "370", null, 13),
        model("R7\\s*", "260X?", null, 9), model("HD\\s*", "7970", null, 20), model("HD\\s*", "7950", null, 17),
        model("HD\\s*", "7870", null, 14), model("HD\\s*", "7850", null, 12), model("HD\\s*", "7770", null, 8),
        // Intel
        model("ARC\\s*", "A380", null, 20), model("ARC\\s*", "A580", null, 50), model("ARC\\s*", "A750", null, 60),
        model("ARC\\s*", "A770", null, 68), model("ARC\\s*", "B570", null, 72), model("ARC\\s*", "B580", null, 82),
    ).sortedByDescending { it.length }

    /** All GPU scores named in a text, longer model names first so "1660 TI" wins over "1660". */
    private fun gpuScores(text: String): List<Int> {
        val upper = text.uppercase()
        val taken = ArrayList<IntRange>()
        val scores = ArrayList<Int>()
        for (m in MODELS) {
            for (match in m.regex.findAll(upper)) {
                if (taken.any { it.first <= match.range.last && match.range.first <= it.last }) continue
                taken += match.range
                scores += m.score
            }
        }
        if (scores.isEmpty() && Regex("INTEL\\s*(UHD|HD|IRIS)").containsMatchIn(upper)) scores += 4
        return scores
    }

    private fun section(text: String, vararg labels: String): String {
        val lines = text.lines()
        val line = lines.firstOrNull { l -> labels.any { l.contains(it, ignoreCase = true) } } ?: return ""
        return line
    }

    private fun ramGb(text: String): Int? {
        val line = section(text, "Memory", "Оперативная память", "ОЗУ", "RAM")
        val m = Regex("(\\d+(?:[.,]\\d+)?)\\s*(GB|ГБ|MB|МБ)", RegexOption.IGNORE_CASE).find(line) ?: return null
        val value = m.groupValues[1].replace(',', '.').toFloatOrNull() ?: return null
        val unit = m.groupValues[2].uppercase()
        return if (unit == "MB" || unit == "МБ") (value / 1024f).toInt().coerceAtLeast(1) else value.toInt()
    }

    private fun gpuNeed(text: String): Int? {
        val line = section(text, "Graphics", "Видеокарта", "Видео", "GPU")
        return gpuScores(line.ifBlank { text }).minOrNull()
    }

    fun userGpu(spec: PcSpec): Int? = gpuScores(spec.gpu).maxOrNull()

    fun check(spec: PcSpec, minText: String?, recText: String?): Result {
        val my = userGpu(spec)
        val minGpu = minText?.let { gpuNeed(it) }
        val recGpu = recText?.let { gpuNeed(it) }
        val minRam = minText?.let { ramGb(it) }
        val recRam = recText?.let { ramGb(it) }

        fun passes(gpu: Int?, ram: Int?): Boolean? {
            if (gpu == null && ram == null) return null
            val gpuOk = if (gpu == null) true else (my != null && my >= gpu)
            val ramOk = if (ram == null) true else spec.ramGb >= ram
            if (gpu != null && my == null) return null
            return gpuOk && ramOk
        }

        val rec = passes(recGpu, recRam)
        val min = passes(minGpu, minRam)
        val verdict = when {
            rec == true -> Verdict.RECOMMENDED
            min == true -> Verdict.MINIMUM
            min == false -> Verdict.BELOW
            rec == false -> Verdict.MINIMUM
            else -> Verdict.UNKNOWN
        }
        return Result(verdict, my, minGpu, recGpu, minRam, recRam, spec.ramGb)
    }
}
