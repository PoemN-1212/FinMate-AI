package com.example.pjmobile.data.remote

import com.example.pjmobile.BuildConfig
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.lang.reflect.Type
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

class SupabaseClient(
    private val accessTokenProvider: () -> String?,
    private val onRefreshToken: (suspend () -> Boolean)? = null,
    private val supabaseUrl: String = BuildConfig.SUPABASE_URL.trimEnd('/'),
    private val publishableKey: String = BuildConfig.SUPABASE_PUBLISHABLE_KEY,
    private val gson: Gson = Gson(),
) {
    // PostgREST bulk upsert REQUIRES every JSON object in the array to have the exact same keys
    // (otherwise HTTP 400 PGRST102: "All object keys must match"). serializeNulls() guarantees
    // uniform keys across rows AND ensures nullable fields (deleted_at, linked_transaction_id, etc.)
    // are explicitly cleared in Postgres during resolution=merge-duplicates.
    private val upsertGson: Gson = GsonBuilder().serializeNulls().create()
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    // ==================== AUTH (/auth/v1/*) ====================

    suspend fun signUp(email: String, password: String, fullName: String): SupabaseAuthResponseDto =
        execute(
            method = "POST",
            path = "/auth/v1/signup",
            body = mapOf(
                "email" to email,
                "password" to password,
                "data" to mapOf("full_name" to fullName),
            ),
            responseType = SupabaseAuthResponseDto::class.java,
            useBearer = false,
            allowRetryRefresh = false,
        )

    suspend fun signInWithPassword(email: String, password: String): SupabaseAuthResponseDto =
        execute(
            method = "POST",
            path = "/auth/v1/token?grant_type=password",
            body = mapOf("email" to email, "password" to password),
            responseType = SupabaseAuthResponseDto::class.java,
            useBearer = false,
            allowRetryRefresh = false,
        )

    suspend fun refreshSession(refreshToken: String): SupabaseAuthResponseDto =
        execute(
            method = "POST",
            path = "/auth/v1/token?grant_type=refresh_token",
            body = mapOf("refresh_token" to refreshToken),
            responseType = SupabaseAuthResponseDto::class.java,
            useBearer = false,
            allowRetryRefresh = false,
        )

    suspend fun signOut() {
        runCatching {
            executeRaw("POST", "/auth/v1/logout", emptyMap<String, Any>(), useBearer = true, allowRetryRefresh = false)
        }
    }

    suspend fun updateAuthPassword(newPassword: String) {
        executeRaw(
            method = "PUT",
            path = "/auth/v1/user",
            body = mapOf("password" to newPassword),
            useBearer = true,
        )
    }

    // ==================== PROFILES & SECURITY RPC ====================

    suspend fun fetchProfile(userId: String, explicitToken: String? = null): ProfileDto? {
        val listType = object : TypeToken<List<ProfileDto>>() {}.type
        val rows: List<ProfileDto> = execute(
            method = "GET",
            path = "/rest/v1/profiles?id=eq.$userId&select=*",
            body = null,
            responseType = listType,
            useBearer = true,
            explicitBearer = explicitToken,
        )
        return rows.firstOrNull()
    }

    suspend fun updateProfile(userId: String, fields: Map<String, Any>) {
        executeRaw(
            method = "PATCH",
            path = "/rest/v1/profiles?id=eq.$userId",
            body = fields,
            useBearer = true,
            extraHeaders = mapOf("Prefer" to "return=minimal"),
        )
    }

    suspend fun setSecurityQuestion(question: String, answer: String, explicitToken: String? = null) {
        executeRaw(
            method = "POST",
            path = "/rest/v1/rpc/set_my_security_question",
            body = mapOf("p_question" to question, "p_answer" to answer),
            useBearer = true,
            explicitBearer = explicitToken,
        )
    }

    suspend fun getSecurityQuestion(email: String): String {
        val raw = executeRaw(
            method = "POST",
            path = "/rest/v1/rpc/get_security_question",
            body = mapOf("p_email" to email),
            useBearer = false,
            allowRetryRefresh = false,
        )
        return gson.fromJson(raw, String::class.java)
            ?: throw SupabaseException("Không tìm thấy câu hỏi bảo mật cho email này.")
    }

    suspend fun resetPasswordWithSecurityAnswer(email: String, answer: String, newPassword: String) {
        executeRaw(
            method = "POST",
            path = "/rest/v1/rpc/reset_password_with_security_answer",
            body = mapOf(
                "p_email" to email,
                "p_answer" to answer,
                "p_new_password" to newPassword,
            ),
            useBearer = false,
            allowRetryRefresh = false,
        )
    }

    suspend fun promoteFirstAdminIfNone(): Boolean {
        val raw = executeRaw(
            method = "POST",
            path = "/rest/v1/rpc/promote_first_admin_if_none",
            body = emptyMap<String, Any>(),
            useBearer = true,
        )
        return gson.fromJson(raw, Boolean::class.java) ?: false
    }

    suspend fun insertAuditLog(actorUserId: String, actorEmail: String, action: String, targetInfo: String) {
        runCatching {
            executeRaw(
                method = "POST",
                path = "/rest/v1/audit_logs",
                body = mapOf(
                    "actor_user_id" to actorUserId,
                    "actor_email" to actorEmail,
                    "action" to action,
                    "target_info" to targetInfo,
                    "created_at" to System.currentTimeMillis(),
                ),
                useBearer = true,
                extraHeaders = mapOf("Prefer" to "return=minimal"),
            )
        }
    }

    // ==================== ADMIN RPC ====================

    suspend fun adminGetStats(): AdminStatsDto =
        execute(
            method = "POST",
            path = "/rest/v1/rpc/admin_get_dashboard_stats",
            body = emptyMap<String, Any>(),
            responseType = AdminStatsDto::class.java,
            useBearer = true,
        )

    suspend fun adminListUsers(): List<AdminUserRowDto> {
        val listType = object : TypeToken<List<AdminUserRowDto>>() {}.type
        return execute(
            method = "POST",
            path = "/rest/v1/rpc/admin_list_users",
            body = emptyMap<String, Any>(),
            responseType = listType,
            useBearer = true,
        )
    }

    suspend fun adminSetUserStatus(targetUserId: String, status: String) {
        executeRaw(
            method = "POST",
            path = "/rest/v1/rpc/admin_set_user_status",
            body = mapOf("p_target_user_id" to targetUserId, "p_status" to status),
            useBearer = true,
        )
    }

    suspend fun adminSetUserRole(targetUserId: String, role: String) {
        executeRaw(
            method = "POST",
            path = "/rest/v1/rpc/admin_set_user_role",
            body = mapOf("p_target_user_id" to targetUserId, "p_role" to role),
            useBearer = true,
        )
    }

    suspend fun adminFetchAuditLogs(limit: Int = 50): List<AuditLogDto> {
        val listType = object : TypeToken<List<AuditLogDto>>() {}.type
        return execute(
            method = "GET",
            path = "/rest/v1/audit_logs?select=*&order=created_at.desc&limit=$limit",
            body = null,
            responseType = listType,
            useBearer = true,
        )
    }

    // ==================== DELTA SYNC (PostgREST) ====================

    suspend fun <T> upsertRows(table: String, rows: List<T>, batchSize: Int = 200) {
        if (rows.isEmpty()) return
        for (chunk in rows.chunked(batchSize.coerceAtLeast(1))) {
            executeRaw(
                method = "POST",
                path = "/rest/v1/$table?on_conflict=id",
                body = chunk,
                useBearer = true,
                extraHeaders = mapOf("Prefer" to "resolution=merge-duplicates,return=minimal"),
                serializer = upsertGson,
            )
        }
    }

    internal fun <T> serializeForUpsert(rows: List<T>): String = upsertGson.toJson(rows)

    suspend fun <T> pullRowsSince(
        table: String,
        sinceMs: Long,
        listType: Type,
    ): List<T> = execute(
        method = "GET",
        path = "/rest/v1/$table?select=*&updated_at=gt.$sinceMs&order=updated_at.asc",
        body = null,
        responseType = listType,
        useBearer = true,
    )

    // ==================== STORAGE (/storage/v1/object/receipts/*) ====================

    suspend fun uploadReceiptImage(
        userId: String,
        transactionId: String,
        jpegBytes: ByteArray,
    ): String = withContext(Dispatchers.IO) {
        val objectPath = "$userId/$transactionId.jpg"
        val url = "$supabaseUrl/storage/v1/object/receipts/$objectPath"
        val jpegType = "image/jpeg".toMediaType()

        fun buildReq(token: String?): Request {
            val builder = Request.Builder()
                .url(url)
                .header("apikey", publishableKey)
                .header("x-upsert", "true")
                .post(jpegBytes.toRequestBody(jpegType))
            if (!token.isNullOrBlank()) {
                builder.header("Authorization", "Bearer $token")
            }
            return builder.build()
        }

        val first = runCall(buildReq(accessTokenProvider()))
        if (first.first == 401 && onRefreshToken != null) {
            val refreshed = runCatching { onRefreshToken.invoke() }.getOrDefault(false)
            if (refreshed) {
                val second = runCall(buildReq(accessTokenProvider()))
                unwrapOrThrow(second.first, second.second)
                return@withContext "receipts/$objectPath"
            }
        }
        unwrapOrThrow(first.first, first.second)
        "receipts/$objectPath"
    }

    suspend fun downloadReceiptImage(receiptPath: String): ByteArray? = withContext(Dispatchers.IO) {
        val cleanPath = receiptPath.trimStart('/')
        val url = "$supabaseUrl/storage/v1/object/authenticated/$cleanPath"

        fun buildReq(token: String?): Request {
            val builder = Request.Builder()
                .url(url)
                .header("apikey", publishableKey)
                .get()
            if (!token.isNullOrBlank()) {
                builder.header("Authorization", "Bearer $token")
            }
            return builder.build()
        }

        fun runBinary(req: Request): Pair<Int, ByteArray?> = try {
            client.newCall(req).execute().use { res ->
                res.code to if (res.isSuccessful) res.body?.bytes() else null
            }
        } catch (_: IOException) {
            0 to null
        }

        val first = runBinary(buildReq(accessTokenProvider()))
        if (first.first == 401 && onRefreshToken != null) {
            val refreshed = runCatching { onRefreshToken.invoke() }.getOrDefault(false)
            if (refreshed) {
                return@withContext runBinary(buildReq(accessTokenProvider())).second
            }
        }
        first.second
    }

    // ==================== CORE HTTP ====================

    private suspend fun <T> execute(
        method: String,
        path: String,
        body: Any?,
        responseType: Type,
        useBearer: Boolean,
        explicitBearer: String? = null,
        allowRetryRefresh: Boolean = true,
    ): T {
        val raw = executeRaw(method, path, body, useBearer, explicitBearer, emptyMap(), allowRetryRefresh)
        return parseJson(raw, responseType)
    }

    internal fun <T> parseJson(raw: String, responseType: Type): T {
        return try {
            val parsed: T? = gson.fromJson<T>(raw, responseType)
            parsed ?: throw SupabaseException("Phản hồi từ Supabase rỗng.")
        } catch (e: SupabaseException) {
            throw e
        } catch (e: Exception) {
            throw SupabaseException("Lỗi đọc dữ liệu từ Supabase: ${e.localizedMessage ?: "JSON invalid"}")
        }
    }

    private suspend fun executeRaw(
        method: String,
        path: String,
        body: Any?,
        useBearer: Boolean,
        explicitBearer: String? = null,
        extraHeaders: Map<String, String> = emptyMap(),
        allowRetryRefresh: Boolean = true,
        serializer: Gson = gson,
    ): String = withContext(Dispatchers.IO) {
        val url = "$supabaseUrl$path"

        fun buildReq(token: String?): Request {
            val builder = Request.Builder()
                .url(url)
                .header("apikey", publishableKey)
                .header("Accept", "application/json")

            if (useBearer && !token.isNullOrBlank()) {
                builder.header("Authorization", "Bearer $token")
            }
            for ((k, v) in extraHeaders) {
                builder.header(k, v)
            }

            when (method) {
                "GET" -> builder.get()
                "POST" -> builder.post(serializer.toJson(body ?: emptyMap<String, Any>()).toRequestBody(jsonMediaType))
                "PUT" -> builder.put(serializer.toJson(body ?: emptyMap<String, Any>()).toRequestBody(jsonMediaType))
                "PATCH" -> builder.patch(serializer.toJson(body ?: emptyMap<String, Any>()).toRequestBody(jsonMediaType))
                "DELETE" -> builder.delete()
                else -> throw IllegalArgumentException("Unsupported method $method")
            }
            return builder.build()
        }

        val currentToken = explicitBearer ?: accessTokenProvider()
        val firstResponse = runCall(buildReq(currentToken))

        if (firstResponse.first == 401 && useBearer && explicitBearer == null && allowRetryRefresh && onRefreshToken != null) {
            val refreshed = runCatching { onRefreshToken.invoke() }.getOrDefault(false)
            if (refreshed) {
                val secondResponse = runCall(buildReq(accessTokenProvider()))
                return@withContext unwrapOrThrow(secondResponse.first, secondResponse.second)
            }
        }

        unwrapOrThrow(firstResponse.first, firstResponse.second)
    }

    private fun runCall(request: Request): Pair<Int, String> {
        try {
            client.newCall(request).execute().use { res ->
                return res.code to (res.body?.string().orEmpty())
            }
        } catch (e: UnknownHostException) {
            throw SupabaseException("Không có kết nối Internet. Đang chạy ở chế độ Offline.", isNetworkError = true)
        } catch (e: ConnectException) {
            throw SupabaseException("Không thể kết nối tới Supabase Cloud.", isNetworkError = true)
        } catch (e: SocketTimeoutException) {
            throw SupabaseException("Kết nối Supabase quá thời gian chờ.", isNetworkError = true)
        } catch (e: IOException) {
            throw SupabaseException("Lỗi mạng: ${e.localizedMessage ?: "Không thể gửi yêu cầu."}", isNetworkError = true)
        }
    }

    private fun unwrapOrThrow(code: Int, rawBody: String): String {
        if (code in 200..299) return rawBody
        val err = runCatching { gson.fromJson(rawBody, SupabaseErrorDto::class.java) }.getOrNull()
        val rawMsg = listOfNotNull(err?.message, err?.msg, err?.errorDescription, err?.error)
            .firstOrNull { it.isNotBlank() }
            ?: "Supabase trả về lỗi HTTP $code"
        throw SupabaseException(
            message = mapFriendlyVietnameseError(rawMsg, err?.code, code),
            statusCode = code,
            errorCode = err?.code,
        )
    }

    private fun mapFriendlyVietnameseError(raw: String, code: String?, http: Int): String {
        val lower = raw.lowercase()
        return when {
            lower.contains("invalid login credentials") -> "Email hoặc mật khẩu không chính xác."
            lower.contains("email not confirmed") ->
                "Email chưa được xác nhận. Hãy tắt 'Confirm email' trong Supabase Dashboard (Authentication → Providers → Email)."
            lower.contains("user already registered") || lower.contains("already been registered") ->
                "Email này đã được đăng ký. Vui lòng đăng nhập."
            lower.contains("could not find the table") || code == "42P01" || code == "PGRST205" ->
                "Chưa khởi tạo đủ bảng trên Supabase. Hãy chạy file SQL trong thư mục supabase/migrations/."
            lower.contains("transactions_source_check") || code == "23514" ->
                "Schema Supabase chưa cập nhật nguồn dữ liệu mới (DEBT). Hãy chạy file supabase/migrations/002_phase6_debts_and_personal_nlp.sql."
            lower.contains("all object keys must match") || code == "PGRST102" ->
                "Dữ liệu đồng bộ không đồng nhất trường JSON (PGRST102)."
            lower.contains("row-level security") || code == "42501" ->
                "Không có quyền truy cập (có thể tài khoản đang bị khóa hoặc chưa chạy đủ RLS)."
            http == 401 -> "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại."
            http == 403 -> "Bạn không có quyền thực hiện thao tác này."
            else -> raw
        }
    }
}
