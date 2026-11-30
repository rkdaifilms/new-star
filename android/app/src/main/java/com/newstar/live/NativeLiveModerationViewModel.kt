package com.newstar.live

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class NativeLiveModerationUiState(
    val members: List<NativeLiveMember> = emptyList(),
    val actorRole: String = "viewer",
    val loading: Boolean = false,
    val busyUserId: String? = null,
    val error: String = "",
    val notice: String = ""
)

internal class NativeLiveModerationViewModel : ViewModel() {
    private val mutableState = MutableStateFlow(NativeLiveModerationUiState())
    val state: StateFlow<NativeLiveModerationUiState> = mutableState.asStateFlow()

    private var pollJob: Job? = null
    private var refreshJob: Job? = null
    private var actionJob: Job? = null
    private var roomId: String? = null
    private var session: NativeSession? = null

    fun start(activeRoomId: String, activeSession: NativeSession) {
        if (activeRoomId.isBlank()) return
        if (
            roomId == activeRoomId &&
            session?.userId == activeSession.userId &&
            session?.accessToken == activeSession.accessToken &&
            pollJob?.isActive == true
        ) return

        stop()
        roomId = activeRoomId
        session = activeSession
        mutableState.value = NativeLiveModerationUiState(loading = true)
        pollJob = viewModelScope.launch {
            while (isActive) {
                refresh()
                delay(5_000)
            }
        }
    }

    fun refresh() {
        val activeRoom = roomId ?: return
        val activeSession = session ?: return
        if (refreshJob?.isActive == true) return

        mutableState.update { it.copy(loading = true, error = "") }
        refreshJob = viewModelScope.launch {
            try {
                val (role, members) = NativeLiveRepository.listModerationMembers(activeRoom, activeSession)
                if (isCurrent(activeRoom, activeSession)) {
                    mutableState.update {
                        it.copy(members = members, actorRole = role, loading = false, error = "")
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (isCurrent(activeRoom, activeSession)) {
                    mutableState.update {
                        it.copy(
                            loading = false,
                            error = error.message ?: "LIVE participants लोड नहीं हुए।"
                        )
                    }
                }
            } finally {
                if (isCurrent(activeRoom, activeSession)) {
                    mutableState.update { it.copy(loading = false) }
                }
            }
        }
    }

    private fun isCurrent(activeRoom: String, activeSession: NativeSession): Boolean =
        roomId == activeRoom &&
            session?.userId == activeSession.userId &&
            session?.accessToken == activeSession.accessToken

    fun setPermission(userId: String, permission: String, allowed: Boolean) {
        perform(userId) { activeRoom, activeSession ->
            NativeLiveRepository.manageLiveMemberPermission(
                activeRoom, userId, permission, allowed, activeSession
            )
        }
    }

    fun admitGuest(member: NativeLiveMember) {
        if (member.participantId.isBlank() || member.status != "requested") return
        perform(member.userId) { activeRoom, activeSession ->
            NativeLiveRepository.admitGuest(activeRoom, member.participantId, activeSession)
        }
    }

    fun setModerator(userId: String, moderator: Boolean) {
        perform(userId) { activeRoom, activeSession ->
            NativeLiveRepository.manageLiveMember(
                activeRoom, userId, "set-moderator", moderator, activeSession
            )
        }
    }

    fun removeMember(userId: String) {
        perform(userId) { activeRoom, activeSession ->
            NativeLiveRepository.manageLiveMember(
                activeRoom, userId, "remove-member", session = activeSession
            )
        }
    }

    /**
     * Bind every moderation action to the room and authenticated session that
     * initiated it. If the host switches rooms while a request is in flight,
     * the old response must never update the new room's UI state.
     */
    private fun perform(
        userId: String,
        action: suspend (activeRoom: String, activeSession: NativeSession) -> Unit
    ) {
        val activeRoom = roomId ?: return
        val activeSession = session ?: return
        if (userId.isBlank() || mutableState.value.busyUserId != null) return

        mutableState.update { it.copy(busyUserId = userId, error = "", notice = "") }
        actionJob = viewModelScope.launch {
            try {
                action(activeRoom, activeSession)
                if (isCurrent(activeRoom, activeSession)) {
                    mutableState.update { it.copy(notice = "Participant settings updated.") }
                    refresh()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (isCurrent(activeRoom, activeSession)) {
                    mutableState.update {
                        it.copy(error = error.message ?: "Participant action पूरी नहीं हुई।")
                    }
                }
            } finally {
                if (isCurrent(activeRoom, activeSession)) {
                    mutableState.update { it.copy(busyUserId = null) }
                }
            }
        }
    }

    fun stop() {
        pollJob?.cancel()
        pollJob = null
        refreshJob?.cancel()
        refreshJob = null
        actionJob?.cancel()
        actionJob = null
        roomId = null
        session = null
    }

    override fun onCleared() {
        stop()
        super.onCleared()
    }
}
