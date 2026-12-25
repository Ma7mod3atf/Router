package com.example.network

import com.example.domain.model.RouterCredentials
import com.example.domain.model.RouterDashboardData
import com.example.domain.model.RouterProtocol
import com.example.domain.model.WifiBandConfig
import okhttp3.OkHttpClient

sealed class RouterOpResult<out T> {
    data class Success<T>(val value: T) : RouterOpResult<T>()
    data class Failure(val reason: String, val authRejected: Boolean = false) : RouterOpResult<Nothing>()
}

interface RouterDriver {
    val protocol: RouterProtocol

    fun loginAndFetch(
        client: OkHttpClient,
        cookieJar: RouterCookieJar,
        baseUrl: String,
        credentials: RouterCredentials,
        onLog: (step: String, detail: String, isError: Boolean) -> Unit
    ): RouterOpResult<RouterDashboardData>

    fun reboot(
        client: OkHttpClient,
        cookieJar: RouterCookieJar,
        baseUrl: String,
        onLog: (String, String, Boolean) -> Unit
    ): RouterOpResult<String> =
        RouterOpResult.Failure("إعادة التشغيل المباشر غير مدعومة لهذا الطراز عبر API؛ استخدم البوابة الذكية.", false)

    fun updateWifiBand(
        client: OkHttpClient,
        cookieJar: RouterCookieJar,
        baseUrl: String,
        band: WifiBandConfig,
        onLog: (String, String, Boolean) -> Unit
    ): RouterOpResult<String> =
        RouterOpResult.Failure("تعديل الواي فاي لهذا الطراز متاح عبر بوابة المتصفح الذكية المدمجة.", false)
}
