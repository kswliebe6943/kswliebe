package com.zoomtech.receipt.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import com.zoomtech.receipt.BuildConfig
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

/**
 * 앱에서 Gemini API 를 직접 호출한다. PC 서버가 필요 없다.
 * 키는 빌드할 때 `BuildConfig.GEMINI_API_KEY` 로 들어간다.
 */
object GeminiReceipt {

    /** 무료 티어에서 동작하는 모델. */
    const val MODEL = "gemini-3.5-flash-lite"

    private const val ENDPOINT = "https://generativelanguage.googleapis.com/v1beta/models"
    private const val MAX_SIDE = 1600
    private const val QUALITY = 88

    private val JSON = "application/json; charset=utf-8".toMediaType()

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()

    val keyReady: Boolean get() = BuildConfig.GEMINI_API_KEY.isNotBlank()

    private val prompt = """
        이 이미지는 영수증 사진이다. 두 종류의 글자가 있다.
        1) 인쇄된 영수증 텍스트 (날짜, 상호명, 금액 등)
        2) 사람이 볼펜으로 직접 쓴 한글 손글씨 메모 (보통 위쪽이나 여백에 있다)

        아래 규칙으로 값을 뽑아라.

        - date: 인쇄된 결제일을 영수증에 적힌 표기 그대로. 예: "11/3" 또는 "2026-11-03"
        - item: 손글씨 메모 앞부분의 지출 항목만. 예: 손글씨가
          "중식(홍길동,김프로,시공팀전원) - 화랑골프 연습장 타석 AS" 이면 item 은 "중식".
        - description: 품목 뒤의 상세 내역 전체를 원문 그대로. 위 예시에서는
          "(홍길동,김프로,시공팀전원) - 화랑골프 연습장 타석 AS".
        - vendor: 영수증에 인쇄된 상호명. 예: "풍년칼국수"
        - amount: 결제 금액을 숫자만. 쉼표, 원, 공백 제거. 예: 10,000원 -> 10000

        규칙:
        - 손글씨가 없으면 item 과 description 은 빈 문자열로 둔다.
        - 값을 확신할 수 없으면 빈 문자열(금액은 0)로 두고, 추측해서 채우지 않는다.
        - description 에서 품목(item) 부분은 빼고 적는다.
    """.trimIndent()

    /** 이미지 한 장을 분석한다. 실패해도 예외를 던지지 않고 결과에 담는다. */
    fun analyze(imageBytes: ByteArray): AnalyzeOutcome {
        if (!keyReady) {
            return AnalyzeOutcome(
                success = false,
                error = "앱에 Gemini API 키가 없다. 빌드 설정에 GEMINI_API_KEY 를 넣는다.",
            )
        }

        val jpeg = runCatching { prepareImage(imageBytes) }.getOrElse {
            return AnalyzeOutcome(false, error = "사진을 읽을 수 없다: ${it.message}")
        }

        val request = Request.Builder()
            .url("$ENDPOINT/$MODEL:generateContent")
            .header("x-goog-api-key", BuildConfig.GEMINI_API_KEY)
            .post(body(jpeg).toString().toRequestBody(JSON))
            .build()

        return try {
            client.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    AnalyzeOutcome(false, error = describeError(response.code, text))
                } else {
                    parse(text)
                }
            }
        } catch (e: Exception) {
            AnalyzeOutcome(false, error = "인터넷 연결을 확인한다: ${e.message ?: "알 수 없는 오류"}")
        }
    }

    // ---------------------------------------------------------------- 요청

    private fun body(jpeg: ByteArray): JSONObject {
        val base64 = android.util.Base64.encodeToString(jpeg, android.util.Base64.NO_WRAP)

        val image = JSONObject().apply {
            put("mime_type", "image/jpeg")
            put("data", base64)
        }

        val parts = JSONArray().apply {
            put(JSONObject().put("text", prompt))
            put(JSONObject().put("inline_data", image))
        }

        val config = JSONObject().apply {
            put("temperature", 0)
            put("responseMimeType", "application/json")
            put("responseSchema", schema())
        }

        return JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().apply {
                put("role", "user")
                put("parts", parts)
            }))
            put("generationConfig", config)
        }
    }

    private fun schema(): JSONObject {
        fun field(description: String) = JSONObject()
            .put("type", "STRING")
            .put("description", description)

        val properties = JSONObject().apply {
            put("date", field("영수증에 인쇄된 결제일. 예: '11/3'"))
            put("item", field("손글씨 메모 앞부분의 지출 항목. 예: '중식'"))
            put("description", field("품목 뒤의 상세 내역 전체"))
            put("vendor", field("영수증에 인쇄된 상호명. 예: '풍년칼국수'"))
            put("amount", JSONObject()
                .put("type", "INTEGER")
                .put("description", "결제 금액 숫자만. 예: 10000"))
        }

        return JSONObject().apply {
            put("type", "OBJECT")
            put("properties", properties)
            put("required", JSONArray().apply {
                listOf("date", "item", "description", "vendor", "amount").forEach { put(it) }
            })
            put("propertyOrdering", JSONArray().apply {
                listOf("date", "item", "description", "vendor", "amount").forEach { put(it) }
            })
        }
    }

    /** 보내기 전에 사진을 줄이고 방향을 바로잡는다. */
    private fun prepareImage(bytes: ByteArray): ByteArray {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)

        var sample = 1
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        while (longest / (sample * 2) >= MAX_SIDE) sample *= 2

        val decoded = BitmapFactory.decodeByteArray(
            bytes, 0, bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample },
        ) ?: throw IllegalStateException("이미지를 열 수 없다.")

        val rotated = rotate(decoded, bytes)
        val scaled = scale(rotated)

        val output = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, QUALITY, output)
        if (scaled !== decoded) scaled.recycle()
        if (rotated !== decoded && rotated !== scaled) rotated.recycle()
        return output.toByteArray()
    }

    private fun rotate(bitmap: Bitmap, bytes: ByteArray): Bitmap {
        val orientation = runCatching {
            ExifInterface(ByteArrayInputStream(bytes))
                .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bitmap

        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun scale(bitmap: Bitmap): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= MAX_SIDE) return bitmap
        val ratio = MAX_SIDE.toFloat() / longest
        return Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * ratio).toInt().coerceAtLeast(1),
            (bitmap.height * ratio).toInt().coerceAtLeast(1),
            true,
        )
    }

    // ---------------------------------------------------------------- 응답

    private fun parse(raw: String): AnalyzeOutcome {
        val json = runCatching { JSONObject(raw) }.getOrNull()
            ?: return AnalyzeOutcome(false, error = "응답을 읽을 수 없다.")

        val candidates = json.optJSONArray("candidates")
        if (candidates == null || candidates.length() == 0) {
            return AnalyzeOutcome(false, error = "모델이 답을 주지 않았다. 사진을 다시 찍어 본다.")
        }

        val parts = candidates.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
        val text = parts?.optJSONObject(0)?.optString("text").orEmpty()
        if (text.isBlank()) {
            return AnalyzeOutcome(false, error = "모델이 빈 답을 줬다. 사진을 다시 찍어 본다.")
        }

        val fields = runCatching { JSONObject(text) }.getOrNull()
            ?: return AnalyzeOutcome(false, error = "답을 해석할 수 없다.")

        return AnalyzeOutcome(
            success = true,
            fields = ReceiptFields(
                date = ReceiptFormat.normalizeDate(fields.optString("date")),
                item = fields.optString("item").trim(),
                description = fields.optString("description").trim(),
                vendor = fields.optString("vendor").trim(),
                amount = fields.optInt("amount", 0),
            ),
        )
    }

    private fun describeError(code: Int, body: String): String {
        val message = runCatching {
            JSONObject(body).optJSONObject("error")?.optString("message")
        }.getOrNull()
        val reason = when (code) {
            400 -> "요청이 잘못됐다"
            401, 403 -> "API 키가 올바르지 않다"
            404 -> "모델을 찾을 수 없다 ($MODEL)"
            429 -> "무료 호출 한도를 넘었다. 잠시 뒤 다시 해 본다"
            in 500..599 -> "구글 서버에 문제가 있다"
            else -> "오류"
        }
        val detail = message ?: body.take(160)
        return "$reason (HTTP $code) · $detail"
    }
}
