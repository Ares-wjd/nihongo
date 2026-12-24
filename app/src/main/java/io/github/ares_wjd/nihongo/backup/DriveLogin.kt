package io.github.ares_wjd.nihongo.backup

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

sealed interface Login {
    /** 잠깐 쓰는 접근 토큰. 어디에도 저장하지 않는다. */
    class Allowed(val token: String) : Login

    /** 사용자가 계정을 고르고 허락해야 한다. */
    class NeedsConsent(val screen: PendingIntent) : Login
    data object Failed : Login
}

/** 구글 계정으로 앱 전용 폴더를 쓸 허락을 받는다. */
interface DriveLogin {
    suspend fun authorize(): Login

    /** 허락 화면에서 돌아온 결과. */
    fun result(data: Intent?): Login

    /** 만료된 토큰을 버려 다음에 새로 받게 한다. */
    suspend fun forget(token: String)
}

/**
 * 구글이 권하는 AuthorizationClient. 앱은 패키지 이름과 서명으로만 확인되므로 클라이언트 비밀 값이 없다(docs/drive.md).
 * 이미 허락했으면 화면 없이 새 토큰을 받는다.
 */
class GoogleDriveLogin(private val context: Context) : DriveLogin {
    private val client by lazy { Identity.getAuthorizationClient(context) }

    override suspend fun authorize(): Login = attempt {
        client.authorize(AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(APP_FOLDER))).build()).await()
    }

    override fun result(data: Intent?): Login = runCatching { read(client.getAuthorizationResultFromIntent(data ?: return Login.Failed)) }.getOrDefault(Login.Failed)

    override suspend fun forget(token: String) {
        runCatching { client.clearToken(ClearTokenRequest.builder().setToken(token).build()).await() }
    }

    private suspend fun attempt(block: suspend () -> AuthorizationResult?): Login =
        // 구글 서비스가 없는 기기나 Google Cloud에 등록하지 않은 앱이면 실패한다.
        try { block()?.let(::read) ?: Login.Failed } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { Login.Failed }

    private fun read(result: AuthorizationResult): Login {
        val screen = result.pendingIntent
        val token = result.accessToken
        return when {
            result.hasResolution() && screen != null -> Login.NeedsConsent(screen)
            // 허락 화면에서 권한 칸을 끄고 넘어올 수 있다.
            token == null || APP_FOLDER !in result.grantedScopes -> Login.Failed
            else -> Login.Allowed(token)
        }
    }

    private suspend fun <T> Task<T>.await(): T? = suspendCancellableCoroutine { continuation ->
        addOnCompleteListener { continuation.resume(if (it.isSuccessful) it.result else null) }
    }

    private companion object {
        /** 앱 전용 폴더만. 사용자의 다른 파일은 볼 수 없다. */
        const val APP_FOLDER = "https://www.googleapis.com/auth/drive.appdata"
    }
}
