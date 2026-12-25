package com.example.domain.analyzer

import com.example.domain.model.DslStats
import com.example.domain.model.HealthLevel
import com.example.domain.model.LineHealthAnalysis
import com.example.domain.model.LineTechnology
import kotlin.math.roundToInt

object DslAnalyzer {

    fun analyze(stats: DslStats): LineHealthAnalysis {
        if (stats.technology == LineTechnology.FIBER_GPON) {
            return LineHealthAnalysis(
                stabilityScore = 98,
                overallHealth = HealthLevel.EXCELLENT,
                snrHealth = HealthLevel.EXCELLENT,
                attenuationHealth = HealthLevel.EXCELLENT,
                estimatedDistanceMeters = 0,
                recommendedPackage = "يدعم جميع باقات الفايبر (حتى 200+ Mbps)",
                lineEfficiencyPercent = 100,
                summaryArabic = "خط فايبر ضوئي ممتاز بدون تشويش نحاسي.",
                tips = listOf("احرص على استخدام شبكة 5GHz للحصول على أقصى سرعة فعلية.")
            )
        }

        val snr = stats.downstreamSnrDb
        val atten = stats.downstreamAttenuationDb
        val maxMbps = stats.downstreamMaxMbps
        val syncMbps = stats.downstreamMbps

        val snrHealth = when {
            snr >= 18.0 -> HealthLevel.EXCELLENT
            snr >= 12.0 -> HealthLevel.GOOD
            snr >= 8.0 -> HealthLevel.FAIR
            snr >= 6.0 -> HealthLevel.POOR
            else -> HealthLevel.CRITICAL
        }

        val isVdsl = stats.technology.name.startsWith("VDSL")
        val attenuationHealth = when {
            isVdsl && atten <= 10.0 -> HealthLevel.EXCELLENT
            isVdsl && atten <= 18.0 -> HealthLevel.GOOD
            isVdsl && atten <= 28.0 -> HealthLevel.FAIR
            isVdsl && atten <= 38.0 -> HealthLevel.POOR
            !isVdsl && atten <= 20.0 -> HealthLevel.EXCELLENT
            !isVdsl && atten <= 35.0 -> HealthLevel.GOOD
            !isVdsl && atten <= 45.0 -> HealthLevel.FAIR
            !isVdsl && atten <= 55.0 -> HealthLevel.POOR
            else -> HealthLevel.CRITICAL
        }

        // Approximate loop length in meters from attenuation (standard copper ~13.8 dB/km ADSL, ~22 dB/km VDSL2 avg)
        val estimatedDistanceMeters = if (atten <= 0.0) {
            0
        } else {
            val dbPerKm = if (isVdsl) 22.0 else 13.8
            ((atten / dbPerKm) * 1000.0).roundToInt().coerceIn(20, 6500)
        }

        val efficiency = if (maxMbps > 0.0) {
            ((syncMbps / maxMbps) * 100.0).roundToInt().coerceIn(0, 100)
        } else 0

        val snrScore = when (snrHealth) {
            HealthLevel.EXCELLENT -> 45
            HealthLevel.GOOD -> 38
            HealthLevel.FAIR -> 28
            HealthLevel.POOR -> 18
            HealthLevel.CRITICAL -> 8
        }
        val attenScore = when (attenuationHealth) {
            HealthLevel.EXCELLENT -> 35
            HealthLevel.GOOD -> 29
            HealthLevel.FAIR -> 21
            HealthLevel.POOR -> 13
            HealthLevel.CRITICAL -> 5
        }
        val crcPenalty = when {
            stats.crcErrorsDown > 2000 -> -15
            stats.crcErrorsDown > 500 -> -8
            stats.crcErrorsDown > 100 -> -4
            else -> 0
        }
        val speedScore = when {
            maxMbps >= 70.0 -> 20
            maxMbps >= 35.0 -> 16
            maxMbps >= 18.0 -> 12
            maxMbps >= 8.0 -> 8
            else -> 4
        }
        val stabilityScore = (snrScore + attenScore + speedScore + crcPenalty).coerceIn(5, 100)

        val overallHealth = when {
            stabilityScore >= 85 -> HealthLevel.EXCELLENT
            stabilityScore >= 70 -> HealthLevel.GOOD
            stabilityScore >= 52 -> HealthLevel.FAIR
            stabilityScore >= 35 -> HealthLevel.POOR
            else -> HealthLevel.CRITICAL
        }

        val recommendedPackage = when {
            maxMbps >= 135.0 && snr >= 10.0 -> "حتى 100 أو 200 Mbps (ممتاز)"
            maxMbps >= 85.0 && snr >= 8.0 -> "حتى 70 Mbps (مناسب ومستقر)"
            maxMbps >= 38.0 && snr >= 7.0 -> "باقة 30 Mbps (الأكثر استقراراً)"
            maxMbps >= 16.0 -> "باقة 15–20 Mbps (حد أقصى عملي)"
            maxMbps > 0.0 -> "تحتاج فحص السلك/الكابينة قبل الترقية"
            else -> "لم يتم قراءة سرعة الخط بعد"
        }

        val tips = mutableListOf<String>()
        if (snr < 8.0 && snr > 0.0) {
            tips.add("هامش التشويش (SNR) منخفض؛ قد يحدث تقطيع. تأكد من سلامة الإسبلتر (Splitter) والسلك الأرضي المباشر من البوكس.")
        }
        if (stats.crcErrorsDown > 300) {
            tips.add("أخطاء CRC مرتفعة (${stats.crcErrorsDown})؛ يُنصح بفحص اللحامات في السلك الخارجي أو التواصل مع دعم الشركة لعمل Reset Port.")
        }
        if (isVdsl && maxMbps in 1.0..28.0) {
            tips.add("الخط يعمل بتقنية VDSL لكن السرعة القصوى محدودة بسبب المسافة أو جودة السلك النحاسي.")
        }
        if (!isVdsl && stats.technology == LineTechnology.ADSL2_PLUS) {
            tips.add("خطك يعمل حالياً على ADSL2+؛ يمكنك طلب التحويل لمنفذ VDSL من شركة الإنترنت لمضاعفة السرعة إن كانت الكابينة تدعم ذلك.")
        }
        if (maxMbps > syncMbps * 1.4 && syncMbps > 0.0) {
            tips.add("خطك يتحمل سرعة أعلى (${String.format("%.1f", maxMbps)} Mbps) مقارنة بالسرعة المفعلة حالياً (${String.format("%.1f", syncMbps)} Mbps).")
        }
        if (tips.isEmpty()) {
            tips.add("جودة الخط مستقرة جداً! لا توجد مؤشرات تشويش أو أعطال حالياً.")
        }

        val summary = when (overallHealth) {
            HealthLevel.EXCELLENT -> "الخط ممتاز ومستقر تماماً وجاهز للسرعات العالية."
            HealthLevel.GOOD -> "جودة الخط جيدة جداً مع استقرار مناسب للاستخدام اليومي والألعاب."
            HealthLevel.FAIR -> "الخط مقبول وقد تظهر بعض التذبذبات البسيطة في أوقات الذروة."
            HealthLevel.POOR -> "الخط يعاني من تشويش أو بُعد ملحوظ عن الكابينة ويحتاج فحصاً."
            HealthLevel.CRITICAL -> "الخط في حالة حرجة وعرضة للانقطاع المتكرر؛ افحص التوصيلات فوراً."
        }

        return LineHealthAnalysis(
            stabilityScore = stabilityScore,
            overallHealth = overallHealth,
            snrHealth = snrHealth,
            attenuationHealth = attenuationHealth,
            estimatedDistanceMeters = estimatedDistanceMeters,
            recommendedPackage = recommendedPackage,
            lineEfficiencyPercent = efficiency,
            summaryArabic = summary,
            tips = tips
        )
    }
}
