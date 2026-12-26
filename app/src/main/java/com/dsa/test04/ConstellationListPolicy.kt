package com.dsa.test04

import java.util.Locale

/**
 * v1.13: '별자리 목록' 대화상자의 순수 로직입니다.
 *
 * 지금 하늘 기준 고도로 정렬해(보이는 별자리 먼저, 그 안에서 높은 순)
 * 보여 주고, '지금 보이는 별자리만'을 켜면 지평선 위만 남깁니다.
 * Android 클래스에 기대지 않아 JVM 단위 테스트로 검증합니다.
 */
object ConstellationListPolicy {

    const val TITLE = "✦ 별자리 목록"
    const val ONLY_VISIBLE = "지금 보이는 별자리만"
    const val EMPTY_VISIBLE =
        "지금 지평선 위에 있는 별자리가 없습니다.\n타임머신으로 밤 시간을 맞춰 보세요."
    const val UNKNOWN_LOCATION_LABEL = "위치 확인 중"

    data class Item(
        val constellation: CatalogConstellation,
        val altitudeDeg: Double? = null,
        val azimuthDeg: Double? = null
    ) {
        fun isVisible(): Boolean = altitudeDeg != null && altitudeDeg > 0.0
        fun isBelowHorizon(): Boolean = altitudeDeg != null && altitudeDeg <= 0.0
        fun isUnknown(): Boolean = altitudeDeg == null
    }

    /**
     * 별자리 목록을 지금 하늘 기준 고도로 정렬합니다.
     * 순서: 지금 보이는 것(고도 높은 순) → 아래(고도 높은 순, 즉 0°에 가까운 것 먼저)
     * → 위치를 모르는 것(이름순). 위치가 없으면 이름순으로만 정렬합니다.
     */
    fun buildItems(
        constellations: List<CatalogConstellation>,
        nowMs: Long,
        latDeg: Double,
        lonDeg: Double,
        hasLocation: Boolean
    ): List<Item> {
        val items = constellations.map { c ->
            if (hasLocation) {
                val aa = Astronomy.altAzOf(c.centerRaDeg, c.centerDecDeg, latDeg, lonDeg, nowMs)
                Item(c, aa.altitudeDeg, aa.azimuthDeg)
            } else {
                Item(c, null, null)
            }
        }
        return items.sortedWith(
            compareBy<Item> {
                when {
                    it.isVisible() -> 0
                    it.isUnknown() -> 2
                    else -> 1
                }
            }
                .thenByDescending { it.altitudeDeg ?: -999.0 }
                .thenBy { it.constellation.koreanName }
        )
    }

    fun visibleCount(items: List<Item>): Int = items.count { it.isVisible() }

    /** '지금 보이는 별자리만'을 켜면 지평선 위만 남깁니다(위치를 모르면 원래 목록 그대로). */
    fun filter(items: List<Item>, visibleOnly: Boolean, hasLocation: Boolean): List<Item> =
        if (visibleOnly && hasLocation) items.filter { it.isVisible() } else items

    /** 목록 한 줄: "오리온자리  —  지금 보임 · 고도 34° · 남쪽" / "… 지평선 아래 · 고도 -12° · 북쪽" */
    fun label(item: Item, hasLocation: Boolean): String {
        val name = item.constellation.koreanName
        if (!hasLocation || item.altitudeDeg == null || item.azimuthDeg == null) {
            return "$name  —  $UNKNOWN_LOCATION_LABEL"
        }
        val alt = item.altitudeDeg
        val az = item.azimuthDeg
        val compass = Astronomy.compassName(az)
        return if (alt > 0.0) {
            String.format(Locale.US, "%s  —  지금 보임 · 고도 %.0f° · %s쪽", name, alt, compass)
        } else {
            String.format(Locale.US, "%s  —  지평선 아래 · 고도 %.0f° · %s쪽", name, alt, compass)
        }
    }

    /** 목록 위 요약 한 줄. */
    fun summary(visible: Int, total: Int, hasLocation: Boolean): String =
        if (!hasLocation) {
            "전체 ${total}개 · 위치를 확인하면 지금 보이는 별자리를 표시합니다"
        } else {
            "지금 보이는 별자리 ${visible}개 / 전체 ${total}개"
        }

    /** 체크박스 사용 가능 여부: 위치를 알아야 '보이는 별자리'를 가릴 수 있습니다. */
    fun visibleFilterEnabled(hasLocation: Boolean): Boolean = hasLocation
}
