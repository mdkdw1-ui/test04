package com.dsa.test04

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * v1.12: 야간 시야·야간 촬영·권한/위치 안내에 쓰는 순수 정책.
 *
 * Android API에 의존하지 않으므로 JVM 단위 테스트로 검증한다.
 */

/** 카메라 노출 보정(EV)과 CameraX 노출 보정 인덱스 사이의 변환. */
object ExposureComp {

    /** CameraX는 노출 보정을 지원하지 않는 기기에서 범위(0,0)와 단계 0을 준다. */
    fun isSupported(minIndex: Int, maxIndex: Int, stepEv: Double): Boolean =
        maxIndex > minIndex && stepEv > 0.0001

    /** 인덱스 -> EV. */
    fun evForIndex(index: Int, stepEv: Double): Double = index * stepEv

    /** 희망 EV -> 인덱스. 범위 밖이면 가장 가까운 허용 인덱스로 자른다. */
    fun indexForEv(ev: Double, stepEv: Double, minIndex: Int, maxIndex: Int): Int {
        if (stepEv <= 0.0001 || maxIndex < minIndex) return 0
        val raw = (ev / stepEv).roundToInt()
        return raw.coerceIn(minIndex, maxIndex)
    }

    /** 기기가 허용하는 EV 범위 안으로 자른다. 미지원이면 0 EV. */
    fun clampEv(ev: Double, stepEv: Double, minIndex: Int, maxIndex: Int): Double {
        if (!isSupported(minIndex, maxIndex, stepEv)) return 0.0
        val lo = evForIndex(minIndex, stepEv)
        val hi = evForIndex(maxIndex, stepEv)
        return ev.coerceIn(lo, hi)
    }

    /** "+0.7 EV" / "0.0 EV" / "-1.0 EV" 표기. */
    fun formatEv(ev: Double): String {
        val rounded = (ev * 10.0).roundToInt() / 10.0
        if (abs(rounded) < 0.05) return "0.0 EV"
        return String.format(Locale.US, "%s%.1f EV", if (rounded > 0) "+" else "", rounded)
    }

    /** 슬라이더 progress(0..max) -> 인덱스. progress = index - minIndex. */
    fun indexForProgress(progress: Int, minIndex: Int, maxIndex: Int): Int {
        if (maxIndex < minIndex) return 0
        return (minIndex + progress).coerceIn(minIndex, maxIndex)
    }

    /** 인덱스 -> 슬라이더 progress. */
    fun progressForIndex(index: Int, minIndex: Int, maxIndex: Int): Int {
        if (maxIndex < minIndex) return 0
        return index.coerceIn(minIndex, maxIndex) - minIndex
    }
}

/** AR 촬영 결과물 아래에 찍는 워터마크 문구. */
object CaptureWatermark {
    fun build(
        stampText: String,
        compassName: String?,
        altitudeDeg: Double?,
        timeMachine: Boolean
    ): String {
        val sb = StringBuilder("✦ 별자리 카메라 · ").append(stampText)
        if (!compassName.isNullOrBlank() && altitudeDeg != null && !altitudeDeg.isNaN()) {
            sb.append(" · ").append(compassName).append("쪽 고도 ")
            sb.append(Astronomy.formatAltitude(altitudeDeg))
        }
        if (timeMachine) sb.append(" (타임머신)")
        return sb.toString()
    }
}

/**
 * 나침반(회전벡터·자기장) 정확도 안내.
 * 값은 android.hardware.SensorManager.SENSOR_STATUS_* 와 같은 0..3 체계다.
 */
object CompassGuidance {
    const val UNRELIABLE = 0
    const val LOW = 1
    const val MEDIUM = 2
    const val HIGH = 3

    fun isLow(accuracy: Int): Boolean = accuracy in 0..LOW

    /** 정확도가 낮을 때만 보여줄 팁. 충분하면 null. */
    fun tip(accuracy: Int): String? = when {
        accuracy == UNRELIABLE -> "🧭 나침반 보정 필요 · 폰을 8자 모양으로 흔들어 주세요"
        accuracy == LOW -> "🧭 나침반 정확도 낮음 · 폰을 8자 모양으로 흔들어 보정하세요"
        else -> null
    }

    /** 설정 화면에 보여줄 정확도 한 줄. */
    fun label(accuracy: Int): String = when {
        accuracy < 0 -> "나침반 정확도: 확인 중"
        accuracy == UNRELIABLE -> "나침반 정확도: 불안정 · 8자 흔들기 보정 필요"
        accuracy == LOW -> "나침반 정확도: 낮음"
        accuracy == MEDIUM -> "나침반 정확도: 보통"
        else -> "나침반 정확도: 높음"
    }
}

/** 위치를 찾는 동안의 상태와 안내 문구. */
object LocationGuidance {
    /** 첫 위치를 이만큼 기다려도 못 받으면 실외/창가 안내를 띄운다. */
    const val SLOW_HINT_AFTER_MS = 12_000L

    enum class State { OK, SEARCHING, SLOW, PROVIDER_OFF }

    fun state(hasFix: Boolean, anyProviderEnabled: Boolean, waitedMs: Long): State = when {
        hasFix -> State.OK
        !anyProviderEnabled -> State.PROVIDER_OFF
        waitedMs >= SLOW_HINT_AFTER_MS -> State.SLOW
        else -> State.SEARCHING
    }

    fun tip(state: State): String = when (state) {
        State.OK -> ""
        State.SEARCHING -> "위치를 확인하는 중입니다…"
        State.SLOW -> "위치를 찾는 중입니다 · 실내라면 창가나 야외로 나가 보세요"
        State.PROVIDER_OFF -> "위치 서비스가 꺼져 있습니다 · 설정에서 위치를 켜 주세요"
    }
}

/** 권한이 없을 때의 안내 문구·버튼 구성. */
object PermissionGuidance {
    data class Prompt(val message: String, val showSettings: Boolean, val buttonLabel: String)

    fun cameraDenied(permanentlyDenied: Boolean): Prompt =
        if (permanentlyDenied) Prompt(
            "카메라 권한이 꺼져 있습니다.\n앱 설정 → 권한에서 카메라를 허용해 주세요.",
            showSettings = true,
            buttonLabel = "권한 다시 요청"
        ) else Prompt(
            "별을 비추는 카메라 권한이 필요합니다.\n카메라는 이 기기 안에서만 사용됩니다.",
            showSettings = true,
            buttonLabel = "카메라 권한 허용"
        )

    fun locationDenied(permanentlyDenied: Boolean): Prompt =
        if (permanentlyDenied) Prompt(
            "위치 권한이 꺼져 있습니다.\n앱 설정 → 권한에서 위치를 허용해 주세요.",
            showSettings = true,
            buttonLabel = "권한 다시 요청"
        ) else Prompt(
            "현재 위치의 밤하늘을 계산하려면 위치 권한이 필요합니다.\n위치 정보는 기기 밖으로 보내지 않습니다.",
            showSettings = true,
            buttonLabel = "위치 권한 허용"
        )

    fun bothMissing(): Prompt = Prompt(
        "밤하늘을 비추는 카메라와 현재 위치가 필요합니다.\n권한은 이 기기 안에서만 사용됩니다.",
        showSettings = false,
        buttonLabel = "권한 허용"
    )

    fun cameraStartFailed(detail: String?): Prompt = Prompt(
        "카메라를 시작하지 못했습니다." +
            (if (!detail.isNullOrBlank()) "\n$detail" else "") +
            "\n잠시 후 다시 시도하거나 앱 설정에서 권한을 확인해 주세요.",
        showSettings = true,
        buttonLabel = "다시 시도"
    )
}
