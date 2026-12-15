package com.zoomtech.receipt.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.PathData
import androidx.compose.ui.unit.dp

/**
 * 앱 전용 아이콘.
 *
 * 둥근 선으로 그린다. `Icon` 이 색을 입히므로 선 색은 검정으로 둔다.
 * 24x24 칸에 맞춰 그린다.
 */
object AppIcons {

    private fun icon(name: String, width: Float = 1.85f, block: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            addPath(
                pathData = PathData(block),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = width,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                fill = null,
            )
        }.build()

    /** 영수증 (톱니 아래, 줄 세 개) */
    val Receipt: ImageVector by lazy {
        icon("Receipt") {
            moveTo(6f, 2.6f)
            lineTo(18f, 2.6f)
            lineTo(18f, 21.4f)
            lineTo(16f, 20f)
            lineTo(14f, 21.4f)
            lineTo(12f, 20f)
            lineTo(10f, 21.4f)
            lineTo(8f, 20f)
            lineTo(6f, 21.4f)
            close()
            moveTo(9f, 7.4f)
            lineTo(15f, 7.4f)
            moveTo(9f, 11.2f)
            lineTo(15f, 11.2f)
            moveTo(9f, 15f)
            lineTo(13f, 15f)
        }
    }

    /** 카메라 */
    val Camera: ImageVector by lazy {
        icon("Camera") {
            moveTo(3.6f, 20f)
            lineTo(3.6f, 9.2f)
            lineTo(7.2f, 9.2f)
            lineTo(8.8f, 6.4f)
            lineTo(15.2f, 6.4f)
            lineTo(16.8f, 9.2f)
            lineTo(20.4f, 9.2f)
            lineTo(20.4f, 20f)
            close()
            moveTo(8.4f, 14.4f)
            arcTo(3.6f, 3.6f, 0f, true, true, 15.6f, 14.4f)
            arcTo(3.6f, 3.6f, 0f, true, true, 8.4f, 14.4f)
            close()
        }
    }

    /** 사진 여러 장 (겹친 사진) */
    val Gallery: ImageVector by lazy {
        icon("Gallery") {
            moveTo(7.4f, 4.2f)
            lineTo(19.4f, 4.2f)
            lineTo(19.4f, 6.8f)
            moveTo(4.6f, 7.4f)
            lineTo(16.6f, 7.4f)
            lineTo(16.6f, 19.4f)
            lineTo(4.6f, 19.4f)
            close()
            moveTo(4.6f, 15.8f)
            lineTo(8.6f, 11.8f)
            lineTo(11f, 14.2f)
            lineTo(13f, 12.2f)
            lineTo(16.6f, 15.8f)
            moveTo(12.6f, 10.4f)
            arcTo(1.3f, 1.3f, 0f, true, true, 15.2f, 10.4f)
        }
    }

    /** 사진 한 장 */
    val Photo: ImageVector by lazy {
        icon("Photo") {
            moveTo(4.4f, 5.6f)
            lineTo(19.6f, 5.6f)
            lineTo(19.6f, 18.4f)
            lineTo(4.4f, 18.4f)
            close()
            moveTo(4.4f, 15.2f)
            lineTo(9f, 10.6f)
            lineTo(11.8f, 13.4f)
            lineTo(14f, 11.2f)
            lineTo(19.6f, 16.8f)
            moveTo(15.2f, 9.2f)
            arcTo(1.4f, 1.4f, 0f, true, true, 18f, 9.2f)
        }
    }

    /** 엑셀 문서 (표 격자) */
    val Excel: ImageVector by lazy {
        icon("Excel") {
            moveTo(6f, 2.8f)
            lineTo(18f, 2.8f)
            lineTo(18f, 21.2f)
            lineTo(6f, 21.2f)
            close()
            moveTo(6f, 8.2f)
            lineTo(18f, 8.2f)
            moveTo(6f, 13.4f)
            lineTo(18f, 13.4f)
            moveTo(6f, 18f)
            lineTo(18f, 18f)
            moveTo(12f, 8.2f)
            lineTo(12f, 21.2f)
        }
    }

    /** 다른 앱으로 열기 (상자 밖으로 나가는 화살표) */
    val Open: ImageVector by lazy {
        icon("Open") {
            moveTo(12.6f, 3.4f)
            lineTo(20.6f, 3.4f)
            lineTo(20.6f, 11.4f)
            moveTo(20.6f, 3.4f)
            lineTo(10.8f, 13.2f)
            moveTo(9.2f, 5.8f)
            lineTo(4.4f, 5.8f)
            lineTo(4.4f, 19.6f)
            lineTo(18.2f, 19.6f)
            lineTo(18.2f, 14.8f)
        }
    }

    /** 내보내기 (아래로 내려놓는 화살표) */
    val Export: ImageVector by lazy {
        icon("Export") {
            moveTo(12f, 3.4f)
            lineTo(12f, 14.6f)
            moveTo(7.8f, 10.4f)
            lineTo(12f, 14.6f)
            lineTo(16.2f, 10.4f)
            moveTo(4.4f, 16.8f)
            lineTo(4.4f, 20.2f)
            lineTo(19.6f, 20.2f)
            lineTo(19.6f, 16.8f)
        }
    }

    /** 엑셀 저장 (표 + 아래 화살표) */
    val Save: ImageVector by lazy {
        icon("Save") {
            moveTo(4.4f, 4.6f)
            lineTo(19.6f, 4.6f)
            lineTo(19.6f, 13.6f)
            lineTo(4.4f, 13.6f)
            close()
            moveTo(4.4f, 9.1f)
            lineTo(19.6f, 9.1f)
            moveTo(11f, 9.1f)
            lineTo(11f, 13.6f)
            moveTo(12f, 16.2f)
            lineTo(12f, 21.2f)
            moveTo(9.4f, 18.6f)
            lineTo(12f, 21.2f)
            lineTo(14.6f, 18.6f)
        }
    }

    /** 중복 경고 (세모 + 느낌표) */
    val Warning: ImageVector by lazy {
        icon("Warning") {
            moveTo(12f, 3.4f)
            lineTo(21.2f, 20f)
            lineTo(2.8f, 20f)
            close()
            moveTo(12f, 9f)
            lineTo(12f, 13.8f)
            moveTo(12f, 16.6f)
            lineTo(12f, 16.7f)
        }
    }

    /** 뒤로 */
    val Back: ImageVector by lazy {
        icon("Back", 2.1f) {
            moveTo(14.6f, 4.8f)
            lineTo(7.4f, 12f)
            lineTo(14.6f, 19.2f)
        }
    }

    /** 앞으로 */
    val Forward: ImageVector by lazy {
        icon("Forward", 2.1f) {
            moveTo(9.4f, 4.8f)
            lineTo(16.6f, 12f)
            lineTo(9.4f, 19.2f)
        }
    }

    /** 다시 분석 (도는 화살표) */
    val Retry: ImageVector by lazy {
        icon("Retry") {
            moveTo(19.6f, 12f)
            curveTo(19.6f, 7.8f, 16.2f, 4.4f, 12f, 4.4f)
            curveTo(7.8f, 4.4f, 4.4f, 7.8f, 4.4f, 12f)
            curveTo(4.4f, 16.2f, 7.8f, 19.6f, 12f, 19.6f)
            curveTo(14.6f, 19.6f, 16.9f, 18.3f, 18.3f, 16.4f)
            moveTo(15.3f, 15.8f)
            lineTo(18.4f, 16.4f)
            lineTo(19f, 13.3f)
        }
    }

    /** 직접 입력 (연필) */
    val Edit: ImageVector by lazy {
        icon("Edit") {
            moveTo(4.4f, 19.6f)
            lineTo(5.2f, 15.6f)
            lineTo(15.9f, 4.9f)
            lineTo(19.1f, 8.1f)
            lineTo(8.4f, 18.8f)
            close()
            moveTo(13.8f, 7f)
            lineTo(17f, 10.2f)
        }
    }

    /** 스캔 (네 모서리 틀 + 가운데 스캔 줄) */
    val Scan: ImageVector by lazy {
        icon("Scan", 1.9f) {
            moveTo(4.4f, 8.6f)
            lineTo(4.4f, 4.4f)
            lineTo(8.6f, 4.4f)
            moveTo(15.4f, 4.4f)
            lineTo(19.6f, 4.4f)
            lineTo(19.6f, 8.6f)
            moveTo(4.4f, 15.4f)
            lineTo(4.4f, 19.6f)
            lineTo(8.6f, 19.6f)
            moveTo(15.4f, 19.6f)
            lineTo(19.6f, 19.6f)
            lineTo(19.6f, 15.4f)
            moveTo(6.4f, 12f)
            lineTo(17.6f, 12f)
        }
    }

    /** 저장 확인 */
    val Check: ImageVector by lazy {
        icon("Check", 2.2f) {
            moveTo(4.8f, 12.6f)
            lineTo(9.6f, 17.4f)
            lineTo(19.2f, 6.4f)
        }
    }

    /** 공유 (점 세 개를 선으로 연결) */
    val Share: ImageVector by lazy {
        icon("Share") {
            moveTo(14.8f, 5.8f)
            arcTo(2.6f, 2.6f, 0f, true, true, 20f, 5.8f)
            arcTo(2.6f, 2.6f, 0f, true, true, 14.8f, 5.8f)
            close()
            moveTo(4f, 12f)
            arcTo(2.6f, 2.6f, 0f, true, true, 9.2f, 12f)
            arcTo(2.6f, 2.6f, 0f, true, true, 4f, 12f)
            close()
            moveTo(14.8f, 18.2f)
            arcTo(2.6f, 2.6f, 0f, true, true, 20f, 18.2f)
            arcTo(2.6f, 2.6f, 0f, true, true, 14.8f, 18.2f)
            close()
            moveTo(8.9f, 10.9f)
            lineTo(15.1f, 6.9f)
            moveTo(8.9f, 13.1f)
            lineTo(15.1f, 17.1f)
        }
    }

    /** 밝게 (해) — 화이트 모드로 바꿀 때 */
    val Sun: ImageVector by lazy {
        icon("Sun") {
            moveTo(7.2f, 12f)
            arcTo(4.8f, 4.8f, 0f, true, true, 16.8f, 12f)
            arcTo(4.8f, 4.8f, 0f, true, true, 7.2f, 12f)
            close()
            moveTo(12f, 2.4f)
            lineTo(12f, 4.2f)
            moveTo(12f, 19.8f)
            lineTo(12f, 21.6f)
            moveTo(2.4f, 12f)
            lineTo(4.2f, 12f)
            moveTo(19.8f, 12f)
            lineTo(21.6f, 12f)
            moveTo(5.2f, 5.2f)
            lineTo(6.5f, 6.5f)
            moveTo(17.5f, 17.5f)
            lineTo(18.8f, 18.8f)
            moveTo(18.8f, 5.2f)
            lineTo(17.5f, 6.5f)
            moveTo(6.5f, 17.5f)
            lineTo(5.2f, 18.8f)
        }
    }

    /** 어둡게 (달) — 다크 모드로 바꿀 때 */
    val Moon: ImageVector by lazy {
        icon("Moon") {
            moveTo(19.4f, 14.6f)
            curveTo(18.1f, 15.1f, 16.7f, 15.4f, 15.2f, 15.4f)
            curveTo(10.1f, 15.4f, 6f, 11.3f, 6f, 6.2f)
            curveTo(6f, 5.4f, 6.1f, 4.6f, 6.3f, 3.9f)
            curveTo(3.9f, 5.2f, 2.4f, 7.8f, 2.4f, 10.7f)
            curveTo(2.4f, 14.9f, 5.8f, 18.3f, 10f, 18.3f)
            curveTo(13.3f, 18.3f, 16.1f, 16.3f, 17.4f, 13.4f)
            moveTo(17.4f, 13.4f)
            curveTo(18.3f, 13.9f, 19f, 14.4f, 19.4f, 14.6f)
        }
    }

    /** 목록에서 빼기 (휴지통) */
    val Delete: ImageVector by lazy {
        icon("Delete") {
            moveTo(4.4f, 6.6f)
            lineTo(19.6f, 6.6f)
            moveTo(9.4f, 6.6f)
            lineTo(9.4f, 4f)
            lineTo(14.6f, 4f)
            lineTo(14.6f, 6.6f)
            moveTo(6.4f, 6.6f)
            lineTo(7.4f, 20f)
            lineTo(16.6f, 20f)
            lineTo(17.6f, 6.6f)
            moveTo(10.4f, 10f)
            lineTo(10.7f, 16.6f)
            moveTo(13.6f, 10f)
            lineTo(13.3f, 16.6f)
        }
    }
}
