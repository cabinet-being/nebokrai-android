package org.nebokrai.launcher.auth

import com.movtery.zalithlauncher.game.account.Account
import com.movtery.zalithlauncher.game.account.AccountsManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import org.nebokrai.launcher.Nebokrai

/** Our account is an upstream auth-server `Account` pointing at `{SITE}/yggdrasil`. The password is never stored. */
object NebokraiSession {
    private val _notice = MutableStateFlow<NoticeKind?>(null)

    /** A message the login screen shows once (e.g. the session expired). */
    val notice: StateFlow<NoticeKind?> = _notice.asStateFlow()

    enum class NoticeKind { SESSION_EXPIRED }

    fun consumeNotice() {
        _notice.value = null
    }

    fun Account.isNebokrai(): Boolean = otherBaseUrl?.trimEnd('/') == Nebokrai.YGGDRASIL

    /** The signed-in Nebokrai account, or null. */
    val account: Flow<Account?> = AccountsManager.accountsFlow.map { list -> list.firstOrNull { it.isNebokrai() } }

    fun current(): Account? = AccountsManager.accountsFlow.value.firstOrNull { it.isNebokrai() }

    /** Replaces any previous account of ours with the new session and makes it current. */
    suspend fun signIn(s: NkSession) {
        AccountsManager.accountsFlow.value.filter { it.isNebokrai() && it.profileId != s.profileId }
            .forEach { AccountsManager.deleteAccount(it) }
        val existing = AccountsManager.loadFromProfileID(s.profileId, Nebokrai.ACCOUNT_TYPE)
        val account = (existing ?: Account()).apply {
            accessToken = s.accessToken
            clientToken = s.clientToken
            username = s.name
            profileId = s.profileId
            otherBaseUrl = Nebokrai.YGGDRASIL
            accountType = Nebokrai.ACCOUNT_TYPE
            otherAccount = ""
            otherPassword = ""
        }
        AccountsManager.suspendSaveAccount(account)
        AccountsManager.setCurrentAccount(account)
        AccountsManager.markSessionValidated(account)
    }

    /** Removes our account(s); tells the server to drop the token (best effort). */
    suspend fun signOut(api: NebokraiAuthApi = NebokraiAuthApi()) {
        val ours = AccountsManager.accountsFlow.value.filter { it.isNebokrai() }
        ours.forEach { api.invalidate(it.accessToken, it.clientToken) }
        ours.forEach { AccountsManager.deleteAccount(it) }
    }

    /** The server rejected the stored session and we have no password: drop the account, ask for a new login. */
    fun expire() {
        AccountsManager.accountsFlow.value.filter { it.isNebokrai() }.forEach { AccountsManager.deleteAccount(it) }
        _notice.value = NoticeKind.SESSION_EXPIRED
    }
}
