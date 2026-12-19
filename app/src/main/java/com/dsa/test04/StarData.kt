package com.dsa.test04

data class Star(
val name: String,
val raHours: Double,
val decDeg: Double,
val mag: Double,
val constellation: String
)

data class Constellation(
val name: String,
val koreanName: String,
val lines: List<Pair<String, String>>,
val mythology: String
)

object StarData {

val stars: List<Star> = listOf(
// Orion
Star("Betelgeuse", 5.919, 7.407, 0.50, "Orion"),
Star("Rigel", 5.242, -8.202, 0.13, "Orion"),
Star("Bellatrix", 5.419, 6.350, 1.64, "Orion"),
Star("Mintaka", 5.533, -0.299, 2.25, "Orion"),
Star("Alnilam", 5.604, -1.202, 1.69, "Orion"),
Star("Alnitak", 5.679, -1.943, 1.74, "Orion"),
Star("Saiph", 5.796, -9.670, 2.06, "Orion"),
Star("Meissa", 5.586, 9.934, 3.39, "Orion"),

// Ursa Major
Star("Dubhe", 11.062, 61.751, 1.79, "UrsaMajor"),
Star("Merak", 11.031, 56.382, 2.37, "UrsaMajor"),
Star("Phecda", 11.897, 53.695, 2.44, "UrsaMajor"),
Star("Megrez", 12.257, 57.033, 3.31, "UrsaMajor"),
Star("Alioth", 12.900, 55.960, 1.77, "UrsaMajor"),
Star("Mizar", 13.399, 54.925, 2.23, "UrsaMajor"),
Star("Alkaid", 13.792, 49.313, 1.86, "UrsaMajor"),

// Ursa Minor
Star("Polaris", 2.530, 89.264, 1.98, "UrsaMinor"),
Star("Kochab", 14.845, 74.156, 2.08, "UrsaMinor"),
Star("Pherkad", 15.345, 71.834, 3.05, "UrsaMinor"),
Star("Yildun", 17.537, 86.586, 4.36, "UrsaMinor"),
Star("EpsilonUMi", 16.766, 82.037, 4.23, "UrsaMinor"),
Star("ZetaUMi", 15.734, 77.794, 4.29, "UrsaMinor"),
Star("EtaUMi", 16.292, 75.755, 4.95, "UrsaMinor"),

// Cassiopeia
Star("Schedar", 0.675, 56.537, 2.24, "Cassiopeia"),
Star("Caph", 0.153, 59.150, 2.27, "Cassiopeia"),
Star("GammaCas", 0.945, 60.717, 2.47, "Cassiopeia"),
Star("Ruchbah", 1.430, 60.235, 2.68, "Cassiopeia"),
Star("Segin", 1.907, 63.670, 3.35, "Cassiopeia"),

// Cygnus
Star("Deneb", 20.690, 45.280, 1.25, "Cygnus"),
Star("Sadr", 20.370, 40.257, 2.23, "Cygnus"),
Star("Gienah", 20.770, 33.970, 2.46, "Cygnus"),
Star("DeltaCyg", 19.750, 45.131, 2.87, "Cygnus"),
Star("Albireo", 19.512, 27.960, 3.05, "Cygnus"),

// Lyra
Star("Vega", 18.615, 38.784, 0.03, "Lyra"),
Star("Sheliak", 18.834, 33.363, 3.52, "Lyra"),
Star("Sulafat", 18.982, 32.690, 3.25, "Lyra"),
Star("DeltaLyr", 18.908, 36.899, 4.30, "Lyra"),
Star("ZetaLyr", 18.746, 37.605, 4.36, "Lyra"),

// Aquila
Star("Altair", 19.846, 8.868, 0.77, "Aquila"),
Star("Tarazed", 19.771, 10.613, 2.72, "Aquila"),
Star("Alshain", 19.922, 6.407, 3.71, "Aquila"),
Star("DeltaAql", 19.425, 3.115, 3.36, "Aquila"),
Star("ZetaAql", 19.090, 13.863, 2.99, "Aquila"),
Star("ThetaAql", 20.188, -0.821, 3.23, "Aquila"),

// Scorpius
Star("Antares", 16.490, -26.432, 1.06, "Scorpius"),
Star("Shaula", 17.560, -37.104, 1.62, "Scorpius"),
Star("Sargas", 17.622, -42.998, 1.86, "Scorpius"),
Star("Dschubba", 16.005, -22.622, 2.29, "Scorpius"),
Star("Graffias", 16.090, -19.805, 2.56, "Scorpius"),
Star("PiSco", 15.981, -26.114, 2.89, "Scorpius"),
Star("EpsilonSco", 16.836, -34.293, 2.29, "Scorpius"),
Star("MuSco", 16.865, -38.048, 3.00, "Scorpius"),

// Leo
Star("Regulus", 10.139, 11.967, 1.40, "Leo"),
Star("Denebola", 11.818, 14.572, 2.14, "Leo"),
Star("Algieba", 10.333, 19.841, 2.08, "Leo"),
Star("Zosma", 11.235, 20.524, 2.56, "Leo"),
Star("EpsilonLeo", 9.763, 23.774, 2.98, "Leo"),
Star("ZetaLeo", 10.278, 23.417, 3.44, "Leo"),

// Virgo
Star("Spica", 13.420, -11.161, 0.98, "Virgo"),
Star("Porrima", 12.694, -1.449, 2.74, "Virgo"),
Star("Vindemiatrix", 13.036, 10.959, 2.83, "Virgo"),
Star("Zavijava", 11.845, 1.765, 3.59, "Virgo"),
Star("Heze", 13.578, -0.596, 3.38, "Virgo"),

// Gemini
Star("Castor", 7.577, 31.888, 1.58, "Gemini"),
Star("Pollux", 7.755, 28.026, 1.14, "Gemini"),
Star("Alhena", 6.629, 16.399, 1.93, "Gemini"),
Star("Wasat", 7.335, 21.982, 3.53, "Gemini"),
Star("Mebsuta", 6.732, 25.131, 3.06, "Gemini"),
Star("MuGem", 6.383, 22.514, 2.87, "Gemini"),
Star("Propus", 6.248, 22.507, 3.31, "Gemini"),

// Taurus
Star("Aldebaran", 4.599, 16.509, 0.85, "Taurus"),
Star("Elnath", 5.438, 28.608, 1.65, "Taurus"),
Star("Alcyone", 3.791, 24.105, 2.87, "Taurus"),
Star("ZetaTau", 5.627, 21.143, 3.00, "Taurus"),
Star("ThetaTau", 4.478, 15.871, 3.40, "Taurus"),

// Perseus
Star("Mirfak", 3.405, 49.861, 1.79, "Perseus"),
Star("Algol", 3.136, 40.956, 2.09, "Perseus"),
Star("ZetaPer", 3.902, 31.884, 2.85, "Perseus"),
Star("EpsilonPer", 3.964, 40.010, 2.90, "Perseus"),
Star("GammaPer", 3.080, 53.506, 2.93, "Perseus"),

// Andromeda
Star("Alpheratz", 0.140, 29.091, 2.06, "Andromeda"),
Star("Mirach", 1.162, 35.621, 2.05, "Andromeda"),
Star("Almach", 2.065, 42.330, 2.10, "Andromeda"),
Star("DeltaAnd", 0.655, 30.861, 3.27, "Andromeda"),
Star("MuAnd", 0.947, 38.499, 3.86, "Andromeda"),

// Pegasus
Star("Markab", 23.079, 15.205, 2.49, "Pegasus"),
Star("Scheat", 23.063, 28.083, 2.42, "Pegasus"),
Star("Algenib", 0.220, 15.184, 2.83, "Pegasus"),
Star("Enif", 21.736, 9.875, 2.39, "Pegasus"),
Star("Homam", 22.691, 10.831, 3.41, "Pegasus")
)

val constellations: List<Constellation> = listOf(
Constellation(
name = "Orion",
koreanName = "오리온자리",
lines = listOf(
"Betelgeuse" to "Bellatrix",
"Bellatrix" to "Mintaka",
"Mintaka" to "Alnilam",
"Alnilam" to "Alnitak",
"Alnitak" to "Betelgeuse",
"Mintaka" to "Rigel",
"Rigel" to "Saiph",
"Saiph" to "Alnitak"
),
mythology = "오리온은 그리스 신화의 거인 사냥꾼이다. 그는 사냥의 여신 아르테미스와 함께 사냥을 즐겼으나, 아르테미스가 보낸 전갈에게 물려 죽었다고 전해진다. 제우스는 오리온과 전갈을 함께 밤하늘에 올려 별자리로 만들었다. 오리온자리는 겨울철 밤하늘에서 가장 눈에 띄는 별자리 중 하나다."
),
Constellation(
name = "UrsaMajor",
koreanName = "큰곰자리",
lines = listOf(
"Dubhe" to "Merak",
"Merak" to "Phecda",
"Phecda" to "Megrez",
"Megrez" to "Dubhe",
"Megrez" to "Alioth",
"Alioth" to "Mizar",
"Mizar" to "Alkaid"
),
mythology = "큰곰자리는 제우스가 사랑한 님프 칼리스토가 헤라의 질투로 곰으로 변한 뒤 하늘로 올라간 모습이라는 이야기가 있다. 칼리스토의 아들 아르카스가 사냥 중에 어머니를 죽이려 하자 제우스가 둘을 별자리로 만들었다는 전설도 있다. 국자 모양의 일곱 별은 북두칠성으로 불린다."
),
Constellation(
name = "UrsaMinor",
koreanName = "작은곰자리",
lines = listOf(
"Polaris" to "Yildun",
"Yildun" to "EpsilonUMi",
"EpsilonUMi" to "ZetaUMi",
"ZetaUMi" to "Kochab",
"Kochab" to "Pherkad",
"Pherkad" to "EtaUMi",
"EtaUMi" to "ZetaUMi"
),
mythology = "작은곰자리는 칼리스토의 아들 아르카스가 변한 모습이라고도 하고, 크레타의 왕녀 이다가 제우스를 숨겨 키운 보답으로 하늘에 올라갔다는 이야기도 있다. 꼬리 끝의 북극성은 오랫동안 항해자들의 길잡이 역할을 했다."
),
Constellation(
name = "Cassiopeia",
koreanName = "카시오페이아자리",
lines = listOf(
"Caph" to "Schedar",
"Schedar" to "GammaCas",
"GammaCas" to "Ruchbah",
"Ruchbah" to "Segin"
),
mythology = "카시오페이아는 에티오피아의 왕 케페우스의 아내이자 안드로메다의 어머니였다. 그녀는 자신과 딸이 바다의 님프들보다 아름답다고 자랑했고, 이에 분노한 포세이돈이 괴물을 보내 왕국을 위협했다. 카시오페이아는 하늘에 올려져 북쪽 밤하늘에서 'W'자 모양으로 보인다."
),
Constellation(
name = "Cygnus",
koreanName = "백조자리",
lines = listOf(
"Deneb" to "Sadr",
"Sadr" to "Albireo",
"Gienah" to "Sadr",
"Sadr" to "DeltaCyg"
),
mythology = "백조자리는 여러 신화와 연결된다. 제우스가 백조로 변신해 레다에게 접근했다는 이야기, 혹은 음악가 오르페우스가 죽어 백조가 되어 하늘에 올라갔다는 이야기가 전해진다. 여름철 은하수 사이에서 십자가 모양으로 빛난다."
),
Constellation(
name = "Lyra",
koreanName = "거문고자리",
lines = listOf(
"Vega" to "ZetaLyr",
"ZetaLyr" to "DeltaLyr",
"DeltaLyr" to "Sulafat",
"Sulafat" to "Sheliak",
"Sheliak" to "ZetaLyr",
"Vega" to "DeltaLyr"
),
mythology = "거문고자리는 천재 음악가 오르페우스의 악기에서 유래했다. 오르페우스는 아내 에우리디케를 잃고 슬퍼하며 지하 세계까지 내려갔으나, 뒤돌아보지 말라는 조건을 어겨 아내를 다시 잃었다. 제우스는 그의 거문고를 하늘에 올려 별자리로 삼았다. 직녀성으로 알려진 베가는 여름철 대삼각형의 한 꼭짓점이다."
),
Constellation(
name = "Aquila",
koreanName = "독수리자리",
lines = listOf(
"Altair" to "Tarazed",
"Altair" to "Alshain",
"Altair" to "ZetaAql",
"Altair" to "DeltaAql",
"DeltaAql" to "ThetaAql"
),
mythology = "독수리자리는 제우스의 상징인 독수리에서 비롯되었다. 이 독수리는 제우스의 번개를 옮기거나, 프로메테우스의 간을 쪼아 먹는 역할을 했다는 이야기가 있다. 견우성으로 불리는 알타이르는 여름철 밤하늘에서 밝게 빛난다."
),
Constellation(
name = "Scorpius",
koreanName = "전갈자리",
lines = listOf(
"Graffias" to "Dschubba",
"Dschubba" to "PiSco",
"PiSco" to "Antares",
"Antares" to "EpsilonSco",
"EpsilonSco" to "MuSco",
"MuSco" to "Shaula",
"Shaula" to "Sargas"
),
mythology = "전갈자리는 사냥꾼 오리온을 물어 죽인 전갈이다. 제우스는 오리온과 전갈을 각각 하늘 반대편에 두어 둘이 다시 만나지 못하게 했다. 심장 부근의 안타레스는 붉은빛으로 유명하다."
),
Constellation(
name = "Leo",
koreanName = "사자자리",
lines = listOf(
"Regulus" to "Algieba",
"Algieba" to "ZetaLeo",
"ZetaLeo" to "EpsilonLeo",
"Algieba" to "Zosma",
"Zosma" to "Denebola",
"Regulus" to "Denebola"
),
mythology = "사자자리는 헤라클레스가 열두 번째 과업으로 퇴치한 네메아의 사자에서 유래했다. 이 사자는 화살도 칼도 통하지 않는 단단한 가죽을 지녔다고 한다. 레굴루스는 '작은 왕'이라는 뜻으로, 사자자리의 심장에 해당한다."
),
Constellation(
name = "Virgo",
koreanName = "처녀자리",
lines = listOf(
"Spica" to "Porrima",
"Porrima" to "Vindemiatrix",
"Porrima" to "Zavijava",
"Porrima" to "Heze"
),
mythology = "처녀자리는 정의와 순결의 여신 아스트라이아, 또는 농업의 여신 데메테르와 연관된다. 아스트라이아는 인간의 타락에 실망해 하늘로 올라가 처녀자리가 되었다고 한다. 밝은 별 스피카는 '이삭'이라는 뜻이다."
),
Constellation(
name = "Gemini",
koreanName = "쌍둥이자리",
lines = listOf(
"Castor" to "Pollux",
"Castor" to "Mebsuta",
"Mebsuta" to "MuGem",
"MuGem" to "Propus",
"Pollux" to "Wasat",
"Wasat" to "Alhena"
),
mythology = "쌍둥이자리는 제우스와 레다 사이에서 태어난 카스토르와 폴룩스 형제를 나타낸다. 한쪽이 죽자 다른 쪽도 함께 죽기를 바랐고, 제우스는 둘을 하늘에 올려 번갈아 불멸을 누리게 했다. 카스토르와 폴룩스는 항해자들의 수호신으로 여겨졌다."
),
Constellation(
name = "Taurus",
koreanName = "황소자리",
lines = listOf(
"Aldebaran" to "ThetaTau",
"Aldebaran" to "ZetaTau",
"ZetaTau" to "Elnath"
),
mythology = "황소자리는 제우스가 페니키아 공주 에우로파를 납치하기 위해 황소로 변신했다는 이야기와 연결된다. 또는 크레타의 괴물 미노타우로스의 아버지가 된 황소이기도 하다. 알데바란은 황소의 붉은 눈으로 불린다."
),
Constellation(
name = "Perseus",
koreanName = "페르세우스자리",
lines = listOf(
"Mirfak" to "GammaPer",
"Mirfak" to "EpsilonPer",
"Mirfak" to "Algol",
"Algol" to "ZetaPer",
"EpsilonPer" to "ZetaPer"
),
mythology = "페르세우스는 메두사를 퇴치한 영웅이다. 그는 하늘의 신들의 도움으로 메두사의 목을 베었고, 이때 흘린 피에서 페가수스가 태어났다. 페르세우스자리의 알골은 '악마의 별'이라는 별칭이 있다."
),
Constellation(
name = "Andromeda",
koreanName = "안드로메다자리",
lines = listOf(
"Alpheratz" to "DeltaAnd",
"DeltaAnd" to "Mirach",
"Mirach" to "Almach",
"Mirach" to "MuAnd"
),
mythology = "안드로메다는 카시오페이아의 딸로, 어머니의 자만 때문에 바다 괴물에게 제물로 바쳐질 위기에 처했다. 페르세우스가 그녀를 구출하고 아내로 삼았다. 안드로메다자리는 페가수스자리와 이어져 있다."
),
Constellation(
name = "Pegasus",
koreanName = "페가수스자리",
lines = listOf(
"Markab" to "Scheat",
"Scheat" to "Alpheratz",
"Alpheratz" to "Algenib",
"Algenib" to "Markab",
"Markab" to "Homam",
"Homam" to "Enif"
),
mythology = "페가수스는 페르세우스가 메두사를 베었을 때 태어난 날개 달린 말이다. 벨레로폰이 페가수스를 타고 키마이라를 물리쳤다는 이야기가 있다. 페가수스자리의 사각형은 가을철 밤하늘의 뚜렷한 표지다."
)
)

private val starByName: Map<String, Star> = stars.associateBy { it.name }

fun star(name: String): Star? = starByName[name]

fun constellationByName(name: String): Constellation? =
constellations.firstOrNull { it.name == name }
}
