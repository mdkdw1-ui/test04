package com.dsa.test04

/**
 * 화면 위 라벨(별 이름·별자리 이름·메시에·행성·태양·달·찾아가기 타겟)의
 * 바운딩 박스 충돌을 관리하는 순수 정책.
 *
 * Android에 의존하지 않으므로 JVM 단위 테스트로 배치 순서·오프셋 재시도·
 * 생략 규칙을 검증한다. 화면 좌표 단위는 px다.
 */
data class LabelBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top

    fun shifted(dx: Float, dy: Float) = LabelBox(left + dx, top + dy, right + dx, bottom + dy)

    /** gap(px)만큼 여유를 두고 겹치는지. 경계가 정확히 맞닿는 것은 겹침으로 보지 않는다. */
    fun overlaps(other: LabelBox, gap: Float = 0f): Boolean =
        left < other.right + gap && right > other.left - gap &&
            top < other.bottom + gap && bottom > other.top - gap
}

enum class LabelStyle { PILL, PLAIN }

/** 한 프레임에서 그릴 라벨 후보. nominal은 오프셋 전 기준 위치의 바운딩 박스다. */
data class LabelCandidate(
    val text: String,
    val style: LabelStyle,
    val anchorX: Float,
    val anchorY: Float,
    val nominal: LabelBox,
    val priority: Int,
    val order: Float = 0f,
    val color: Int = 0,
    val textSizePx: Float = 0f,
    val selected: Boolean = false
)

/** 라벨 우선순위. 숫자가 작을수록 먼저 자리를 잡는다. */
object LabelPriority {
    /** ① 사용자가 선택한 검색 타겟 / 북극성 */
    const val TARGET = 1

    /** ② 태양·달·행성 */
    const val SOLAR_SYSTEM = 2

    /** ③ 1등성 이상 밝은 별 / 별자리 이름 */
    const val BRIGHT_FIRST_MAG = 3

    /** ④ 일반 별·메시에 */
    const val GENERAL = 4

    fun forStar(mag: Double): Int = if (mag < 1.5) BRIGHT_FIRST_MAG else GENERAL

    fun forConstellation(): Int = BRIGHT_FIRST_MAG

    fun forMessier(): Int = GENERAL

    /** 우선순위 오름차순, 같은 우선순위 안에서는 order 오름차순(밝은 별 먼저). 안정 정렬. */
    fun ordered(candidates: List<LabelCandidate>): List<LabelCandidate> =
        candidates.sortedWith(compareBy<LabelCandidate> { it.priority }.thenBy { it.order })
}

/**
 * 이미 배치된 라벨 박스와 겹치면 위 → 아래 → 왼쪽 → 오른쪽 오프셋을 차례로
 * 시도하고, 모두 막히면 그 라벨을 생략한다.
 */
class LabelCollisionPolicy(var gapPx: Float = 0f) {

    private val placed = ArrayList<LabelBox>()

    val placedCount: Int get() = placed.size

    fun placedBoxes(): List<LabelBox> = placed.toList()

    fun clear() {
        placed.clear()
    }

    /** gap을 두고 어느 배치 박스와도 겹치지 않으면 true. */
    fun isFree(box: LabelBox): Boolean = placed.none { it.overlaps(box, gapPx) }

    /** 충돌 검사 없이 자리를 점유한다(예: 지평선 방위 라벨·최우선 타겟). */
    fun reserve(box: LabelBox) {
        placed.add(box)
    }

    /**
     * 기준 위치 → 위 → 아래 → 왼쪽 → 오른쪽 순으로 빈 자리를 찾는다.
     * 찾으면 그 박스를 점유하고 돌려주며, 모두 막히면 null(생략).
     */
    fun tryPlace(base: LabelBox): LabelBox? {
        for (candidate in candidates(base, gapPx)) {
            if (isFree(candidate)) {
                placed.add(candidate)
                return candidate
            }
        }
        return null
    }

    companion object {
        fun candidates(base: LabelBox, gap: Float = 0f): List<LabelBox> {
            val stepY = base.height + gap + 2f
            val stepX = base.width + gap + 2f
            return listOf(
                base,
                base.shifted(0f, -stepY),
                base.shifted(0f, stepY),
                base.shifted(-stepX, 0f),
                base.shifted(stepX, 0f)
            )
        }
    }
}
