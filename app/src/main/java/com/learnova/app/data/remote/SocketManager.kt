package com.learnova.app.data.remote

import android.util.Log
import com.google.gson.Gson
import com.learnova.app.data.local.PrefsManager
import com.learnova.app.data.model.MessageDto
import io.socket.client.IO
import io.socket.client.Socket
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class IncomingCallEvent(
    val from: String,
    val name: String,
    val signalType: String,
    val sdp: String
)

data class CallAcceptedEvent(
    val signalType: String,
    val sdp: String
)

object SocketManager {
    private const val TAG = "SocketManager"
    private var socket: Socket? = null
    private var connectedUserId: String? = null
    private val gson = Gson()

    private val _onlineUsers = MutableStateFlow<Set<String>>(emptySet())
    val onlineUsers = _onlineUsers.asStateFlow()

    private val _newMessages = MutableSharedFlow<MessageDto>(extraBufferCapacity = 32)
    val newMessages = _newMessages.asSharedFlow()

    private val _typingUsers = MutableStateFlow<Set<String>>(emptySet())
    val typingUsers = _typingUsers.asStateFlow()

    private val _timerUpdates = MutableSharedFlow<Long>(extraBufferCapacity = 8)
    val timerUpdates = _timerUpdates.asSharedFlow()

    private val _incomingCalls = MutableSharedFlow<IncomingCallEvent>(extraBufferCapacity = 8)
    val incomingCalls = _incomingCalls.asSharedFlow()

    private val _callAccepted = MutableSharedFlow<CallAcceptedEvent>(extraBufferCapacity = 8)
    val callAccepted = _callAccepted.asSharedFlow()

    private val _callRejected = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val callRejected = _callRejected.asSharedFlow()

    private val _callEnded = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val callEnded = _callEnded.asSharedFlow()

    fun connect(userId: String) {
        if (userId.isBlank()) return
        if (socket?.connected() == true && connectedUserId == userId) return

        disconnect()
        connectedUserId = userId

        try {
            val baseUrl = PrefsManager.baseUrl.trimEnd('/')
            val opts = IO.Options().apply {
                query = "userId=$userId"
                reconnection = true
            }
            val s = IO.socket(baseUrl, opts)

            s.on(Socket.EVENT_CONNECT) {
                Log.d(TAG, "Socket connected for user=$userId")
            }

            s.on("getOnlineUsers") { args ->
                val arr = args.firstOrNull() as? JSONArray ?: return@on
                val ids = mutableSetOf<String>()
                for (i in 0 until arr.length()) {
                    ids.add(arr.optString(i))
                }
                _onlineUsers.value = ids
            }

            s.on("newMessage") { args ->
                val obj = args.firstOrNull() as? JSONObject ?: return@on
                try {
                    val msg = gson.fromJson(obj.toString(), MessageDto::class.java)
                    _newMessages.tryEmit(msg)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to parse newMessage", e)
                }
            }

            s.on("userTyping") { args ->
                val obj = args.firstOrNull() as? JSONObject ?: return@on
                val from = obj.optString("from")
                if (from.isNotEmpty()) {
                    _typingUsers.value = _typingUsers.value + from
                }
            }

            s.on("userStoppedTyping") { args ->
                val obj = args.firstOrNull() as? JSONObject ?: return@on
                val from = obj.optString("from")
                if (from.isNotEmpty()) {
                    _typingUsers.value = _typingUsers.value - from
                }
            }

            s.on("timer-update") { args ->
                val obj = args.firstOrNull() as? JSONObject ?: return@on
                val endTime = obj.optLong("endTime", 0L)
                if (endTime > 0L) {
                    _timerUpdates.tryEmit(endTime)
                }
            }

            s.on("callUser") { args ->
                val obj = args.firstOrNull() as? JSONObject ?: return@on
                val from = obj.optString("from")
                val name = obj.optString("name", "Caller")
                val signalObj = obj.optJSONObject("signal")
                val type = signalObj?.optString("type") ?: ""
                val sdp = signalObj?.optString("sdp") ?: ""
                if (from.isNotEmpty() && sdp.isNotEmpty()) {
                    _incomingCalls.tryEmit(IncomingCallEvent(from, name, type, sdp))
                }
            }

            s.on("callAccepted") { args ->
                val signalObj = args.firstOrNull() as? JSONObject ?: return@on
                val type = signalObj.optString("type")
                val sdp = signalObj.optString("sdp")
                if (sdp.isNotEmpty()) {
                    _callAccepted.tryEmit(CallAcceptedEvent(type, sdp))
                }
            }

            s.on("callRejected") {
                _callRejected.tryEmit(Unit)
            }

            s.on("callEnded") {
                _callEnded.tryEmit(Unit)
            }

            s.connect()
            socket = s
        } catch (e: Exception) {
            Log.e(TAG, "Socket connect error", e)
        }
    }

    fun emitTyping(toUserId: String) {
        socket?.emit("typing", JSONObject().put("to", toUserId))
    }

    fun emitStopTyping(toUserId: String) {
        socket?.emit("stopTyping", JSONObject().put("to", toUserId))
    }

    fun emitStartTimer(toUserId: String, durationMinutes: Int) {
        val data = JSONObject()
            .put("to", toUserId)
            .put("duration", durationMinutes)
        socket?.emit("timer-start", data)
    }

    fun emitCallUser(userToCall: String, from: String, name: String, sdpType: String, sdp: String) {
        val signal = JSONObject()
            .put("type", sdpType)
            .put("sdp", sdp)
        val data = JSONObject()
            .put("userToCall", userToCall)
            .put("from", from)
            .put("name", name)
            .put("signalData", signal)
        socket?.emit("callUser", data)
    }

    fun emitAnswerCall(to: String, sdpType: String, sdp: String) {
        val signal = JSONObject()
            .put("type", sdpType)
            .put("sdp", sdp)
        val data = JSONObject()
            .put("to", to)
            .put("signal", signal)
        socket?.emit("answerCall", data)
    }

    fun emitRejectCall(to: String) {
        socket?.emit("rejectCall", JSONObject().put("to", to))
    }

    fun emitEndCall(to: String) {
        socket?.emit("endCall", JSONObject().put("to", to))
    }

    fun disconnect() {
        socket?.disconnect()
        socket?.off()
        socket = null
        connectedUserId = null
        _onlineUsers.value = emptySet()
        _typingUsers.value = emptySet()
    }
}
