package com.example.vnwidget

object Feng {
    class Menh(
        val mau: String,
        val mauSinh: String,
        val mauKhac: String,
        val so: String,
        val huong: String
    )

    val CUNG: Array<String> = arrayOf(
        "",
        "Kh\u1EA3m",
        "Kh\u00F4n",
        "Ch\u1EA5n",
        "T\u1ED1n",
        "",
        "C\u00E0n",
        "\u0110o\u00E0i",
        "C\u1EA5n",
        "Ly"
    )

    private val CUNG_HANH: Array<String> = arrayOf(
        "",
        "Th\u1EE7y",
        "Th\u1ED5",
        "M\u1ED9c",
        "M\u1ED9c",
        "",
        "Kim",
        "Kim",
        "Th\u1ED5",
        "H\u1ECFa"
    )

    private val HUONG: Array<Array<String>> = arrayOf(
        emptyArray(),
        arrayOf("\u0110\u00F4ng Nam", "\u0110\u00F4ng", "Nam", "B\u1EAFc", "T\u00E2y Nam", "\u0110\u00F4ng B\u1EAFc", "T\u00E2y B\u1EAFc", "T\u00E2y"),
        arrayOf("\u0110\u00F4ng B\u1EAFc", "T\u00E2y", "T\u00E2y B\u1EAFc", "T\u00E2y Nam", "B\u1EAFc", "\u0110\u00F4ng", "Nam", "\u0110\u00F4ng Nam"),
        arrayOf("Nam", "B\u1EAFc", "\u0110\u00F4ng Nam", "\u0110\u00F4ng", "T\u00E2y", "T\u00E2y B\u1EAFc", "\u0110\u00F4ng B\u1EAFc", "T\u00E2y Nam"),
        arrayOf("B\u1EAFc", "Nam", "\u0110\u00F4ng", "\u0110\u00F4ng Nam", "\u0110\u00F4ng B\u1EAFc", "T\u00E2y Nam", "T\u00E2y", "T\u00E2y B\u1EAFc"),
        emptyArray(),
        arrayOf("T\u00E2y", "\u0110\u00F4ng B\u1EAFc", "T\u00E2y Nam", "T\u00E2y B\u1EAFc", "Nam", "\u0110\u00F4ng Nam", "B\u1EAFc", "\u0110\u00F4ng"),
        arrayOf("T\u00E2y B\u1EAFc", "T\u00E2y Nam", "\u0110\u00F4ng B\u1EAFc", "T\u00E2y", "\u0110\u00F4ng", "Nam", "\u0110\u00F4ng Nam", "B\u1EAFc"),
        arrayOf("T\u00E2y Nam", "T\u00E2y B\u1EAFc", "T\u00E2y", "\u0110\u00F4ng B\u1EAFc", "\u0110\u00F4ng Nam", "B\u1EAFc", "\u0110\u00F4ng", "Nam"),
        arrayOf("\u0110\u00F4ng", "\u0110\u00F4ng Nam", "B\u1EAFc", "Nam", "T\u00E2y B\u1EAFc", "T\u00E2y", "T\u00E2y Nam", "\u0110\u00F4ng B\u1EAFc")
    )

    fun cungHanh(cung: Int): String = CUNG_HANH[cung]

    fun huong(cung: Int): Array<String> = HUONG[cung]

    fun cungPhi(year: Int, male: Boolean): Int {
        var n = kotlin.math.abs(year)
        var s = 0
        while (n > 0) {
            s += n % 10
            n /= 10
        }
        while (s > 9) {
            s = s / 10 + s % 10
        }
        var c = if (male) 11 - s else s + 4
        while (c > 9) c -= 9
        while (c <= 0) c += 9
        if (c == 5) {
            c = if (male) 2 else 8
        }
        return c
    }

    fun nhom(cung: Int): String = when (cung) {
        1, 3, 4, 9 -> "\u0110\u00F4ng t\u1EE9 m\u1EC7nh"
        else -> "T\u00E2y t\u1EE9 m\u1EC7nh"
    }

    fun hanhOf(napAm: String): String = napAm.trim().split(" ").last()

    fun menh(hanh: String): Menh = when (hanh) {
        "Th\u1EE7y" -> Menh(
            "\u0110en, xanh d\u01B0\u01A1ng",
            "Tr\u1EAFng, x\u00E1m (Kim sinh Th\u1EE7y)",
            "V\u00E0ng, n\u00E2u (Th\u1ED5 kh\u1EAFc Th\u1EE7y)",
            "1 v\u00E0 6",
            "B\u1EAFc"
        )
        "M\u1ED9c" -> Menh(
            "Xanh l\u00E1",
            "\u0110en, xanh d\u01B0\u01A1ng (Th\u1EE7y sinh M\u1ED9c)",
            "Tr\u1EAFng, x\u00E1m (Kim kh\u1EAFc M\u1ED9c)",
            "3 v\u00E0 8",
            "\u0110\u00F4ng, \u0110\u00F4ng Nam"
        )
        "H\u1ECFa" -> Menh(
            "\u0110\u1ECF, cam, h\u1ED3ng, t\u00EDm",
            "Xanh l\u00E1 (M\u1ED9c sinh H\u1ECFa)",
            "\u0110en, xanh d\u01B0\u01A1ng (Th\u1EE7y kh\u1EAFc H\u1ECFa)",
            "2 v\u00E0 7",
            "Nam"
        )
        "Kim" -> Menh(
            "Tr\u1EAFng, x\u00E1m, \u00E1nh kim",
            "V\u00E0ng, n\u00E2u (Th\u1ED5 sinh Kim)",
            "\u0110\u1ECF, cam, h\u1ED3ng, t\u00EDm (H\u1ECFa kh\u1EAFc Kim)",
            "4 v\u00E0 9",
            "T\u00E2y, T\u00E2y B\u1EAFc"
        )
        else -> Menh(
            "V\u00E0ng, n\u00E2u",
            "\u0110\u1ECF, cam, h\u1ED3ng, t\u00EDm (H\u1ECFa sinh Th\u1ED5)",
            "Xanh l\u00E1 (M\u1ED9c kh\u1EAFc Th\u1ED5)",
            "5 v\u00E0 0",
            "Trung t\u00E2m, T\u00E2y Nam, \u0110\u00F4ng B\u1EAFc"
        )
    }

    fun theme(hanh: String): List<String> = when (hanh) {
        "Th\u1EE7y" -> listOf("#1E3A8A", "#020617", "#FFFFFF", "#E2E8F0", "#BAE6FD")
        "M\u1ED9c" -> listOf("#34D399", "#047857", "#FFFFFF", "#FDE047", "#ECFDF5")
        "H\u1ECFa" -> listOf("#FB923C", "#BE123C", "#FFFFFF", "#FEF08A", "#FFFFFF")
        "Kim" -> listOf("#F8FAFC", "#CBD5E1", "#0F172A", "#B45309", "#334155")
        else -> listOf("#FDE68A", "#B45309", "#451A03", "#9A3412", "#78350F")
    }

    fun tuoiMu(birthYear: Int, checkYear: Int): Int = checkYear - birthYear + 1

    fun kimLau(age: Int): String? = when (age % 9) {
        1 -> "Kim L\u00E2u Th\u00E2n (\u1EA3nh h\u01B0\u1EDFng b\u1EA3n th\u00E2n gia ch\u1EE7)"
        3 -> "Kim L\u00E2u Th\u00EA (\u1EA3nh h\u01B0\u1EDFng v\u1EE3/ch\u1ED3ng)"
        6 -> "Kim L\u00E2u T\u1EED (\u1EA3nh h\u01B0\u1EDFng con c\u00E1i)"
        8 -> "Kim L\u00E2u S\u00FAc (\u1EA3nh h\u01B0\u1EDFng v\u1EADt nu\u00F4i, gia s\u00FAc)"
        else -> null
    }

    fun hoangOc(age: Int): Pair<String, Boolean> {
        val idx = if (age >= 10) {
            ((age / 10 + age % 10 - 1) % 6) + 1
        } else {
            ((age - 1).coerceAtLeast(0) % 6) + 1
        }
        return when (idx) {
            1 -> "Nh\u1EA5t Ki\u1EBFt (t\u1ED1t)" to true
            2 -> "Nh\u00EC Nghi (t\u1ED1t)" to true
            3 -> "Tam \u0110\u1ECBa S\u00E1t (x\u1EA5u)" to false
            4 -> "T\u1EE9 T\u1EA5n T\u00E0i (t\u1ED1t)" to true
            5 -> "Ng\u0169 Th\u1ECD T\u1EED (x\u1EA5u)" to false
            else -> "L\u1EE5c Hoang \u1ED0c (x\u1EA5u)" to false
        }
    }

    fun tamTai(birthYear: Int, checkYear: Int): Int {
        val bad = when ((birthYear + 8) % 12) {
            0, 4, 8 -> listOf(2, 3, 4)
            1, 5, 9 -> listOf(11, 0, 1)
            2, 6, 10 -> listOf(8, 9, 10)
            else -> listOf(5, 6, 7)
        }
        val idx = bad.indexOf((checkYear + 8) % 12)
        return if (idx < 0) 0 else idx + 1
    }
}
