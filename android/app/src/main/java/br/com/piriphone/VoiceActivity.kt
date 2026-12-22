package br.com.piriphone

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.RingtoneManager
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.*
import com.telnyx.webrtc.sdk.Call
import com.telnyx.webrtc.sdk.CredentialConfig
import com.telnyx.webrtc.sdk.TelnyxClient
import com.telnyx.webrtc.sdk.model.CallState
import com.telnyx.webrtc.sdk.model.ConnectionStatus
import com.telnyx.webrtc.sdk.model.SocketMethod
import com.telnyx.webrtc.sdk.model.SocketStatus
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collect
import java.util.UUID

/** Personal, foreground-only WebRTC client. No account-wide API keys or saved SIP passwords. */
class VoiceActivity : Activity() {
    private val dark = 0xff080b19.toInt()
    private val panel = 0xff111a2e.toInt()
    private val cyan = 0xff55f5dd.toInt()
    private val text = 0xfff0f8ff.toInt()
    private val muted = 0xffa6b5d1.toInt()
    private val violet = 0xffa78bfa.toInt()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var sessionJob: Job? = null
    private var callJob: Job? = null
    private var client: TelnyxClient? = null
    private var currentId: UUID? = null
    private var incoming = false
    private var active = false
    private var ready = false
    private var connected = false
    private var micMuted = false
    private var speaker = false
    private var peer = ""
    private val recent = mutableListOf<String>()
    private lateinit var root: LinearLayout
    private lateinit var username: EditText
    private lateinit var password: EditText
    private lateinit var destination: EditText
    private lateinit var status: TextView
    private lateinit var callStatus: TextView
    private lateinit var history: TextView
    private lateinit var connect: Button
    private lateinit var dial: Button
    private lateinit var answer: Button
    private lateinit var end: Button
    private lateinit var mute: Button
    private lateinit var loud: Button

    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()
    private fun surface(color: Int, corner: Int = 14) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(corner).toFloat()
    }
    private fun line(s: String, size: Int = 15, color: Int = text, bold: Boolean = false) =
        TextView(this).apply {
            this.text = s; textSize = size.toFloat(); setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }
    private fun action(s: String, primary: Boolean = false) = Button(this).apply {
        text = s; isAllCaps = false; textSize = 15f
        setTextColor(if (primary) dark else cyan)
        background = surface(if (primary) cyan else 0xff162b3d.toInt())
        minHeight = dp(48)
    }
    private fun column() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(16), dp(16), dp(16))
        background = surface(panel, 20)
    }
    private fun add(parent: LinearLayout, view: View, margin: Int = 8) {
        parent.addView(view, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(margin) })
    }
    private fun field(hint: String, type: Int): EditText = EditText(this).apply {
        this.hint = hint; inputType = type; setSingleLine(true); isSaveEnabled = false
        setTextColor(this@VoiceActivity.text); setHintTextColor(muted); background = surface(dark)
        setPadding(dp(12), dp(12), dp(12), dp(12))
    }
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.statusBarColor = dark; window.navigationBarColor = dark
        window.decorView.systemUiVisibility = 0
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        val scroll = ScrollView(this).apply { setBackgroundColor(dark); isFillViewport = true }
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(24))
            setOnApplyWindowInsetsListener { v, i ->
                v.setPadding(dp(20), dp(20) + i.systemWindowInsetTop, dp(20), dp(24) + i.systemWindowInsetBottom)
                i.consumeSystemWindowInsets()
            }
        }
        scroll.addView(root); setContentView(scroll)
        add(root, action("‹ Voltar para números").apply { setOnClickListener { finish() } }, 0)
        add(root, line("PiriPhone • Voz", 32, text, true), 20)
        add(root, line("WebRTC · Telnyx", 14, cyan, true))
        add(root, line("Chamadas reais pela internet. Use uma credencial SIP própria e uma conexão autorizada para voz. Chamadas podem gerar tarifas. Esta versão recebe chamadas apenas com esta tela aberta.", 14, muted))
        val login = column(); add(root, login, 18)
        add(login, line("Conectar à telefonia", 21, violet, true), 0)
        username = field("Usuário SIP", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
        password = field("Senha SIP (não é a chave API)", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        add(login, username); add(login, password)
        status = line("Desconectado", 15, muted, true); add(login, status)
        connect = action("Conectar", true); add(login, connect)
        connect.setOnClickListener { if (client != null) disconnect("Desconectado") else beginConnection() }

        val phone = column(); add(root, phone, 16)
        add(phone, line("Discador", 21, text, true), 0)
        destination = field("+55 DDD número", InputType.TYPE_CLASS_PHONE); add(phone, destination)
        for (keys in listOf(listOf("1","2","3"), listOf("4","5","6"), listOf("7","8","9"), listOf("+","0","⌫"))) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
            for (digit in keys) {
                val key = action(digit).apply { textSize = 22f }
                key.setOnClickListener {
                    if (digit == "⌫") {
                        if (destination.length() > 0) destination.text.delete(destination.length()-1, destination.length())
                    } else if (destination.length() < 16) destination.append(digit)
                }
                row.addView(key, LinearLayout.LayoutParams(0, dp(52), 1f).apply {
                    setMargins(dp(3), dp(3), dp(3), dp(3))
                })
            }
            add(phone, row, 0)
        }
        dial = action("Ligar", true); add(phone,dial)
        dial.setOnClickListener { confirmDial() }
        callStatus = line("Nenhuma chamada", 18, text, true); add(phone, callStatus, 16)
        answer = action("Atender", true); add(phone, answer)
        answer.setOnClickListener { accept() }
        end = action("Desligar / recusar").apply { setTextColor(0xffff9da1.toInt()) }; add(phone,end)
        end.setOnClickListener { terminate() }
        mute = action("Silenciar"); add(phone,mute)
        mute.setOnClickListener {
            val call = currentCall() ?: return@setOnClickListener
            runCatching { call.setMuteState(!micMuted) }.onSuccess {
                micMuted = !micMuted; mute.text = if (micMuted) "Reativar microfone" else "Silenciar"
            }.onFailure { callStatus.text = "Não foi possível alterar microfone." }
        }
        loud = action("Viva-voz"); add(phone,loud)
        loud.setOnClickListener {
            val call = currentCall() ?: return@setOnClickListener
            runCatching { call.onLoudSpeakerPressed() }.onSuccess {
                speaker = !speaker; loud.text = if (speaker) "Desativar viva-voz" else "Viva-voz"
            }.onFailure { callStatus.text = "Não foi possível alterar áudio." }
        }
        val log = column(); add(root,log,16)
        add(log,line("Histórico desta sessão", 19, text, true),0)
        history = line("Nenhuma chamada registrada.", 14, muted); add(log, history)
        add(log, action("Limpar histórico").apply {
            setOnClickListener { recent.clear(); renderHistory() }
        })
        refresh()
    }

    private fun refresh() {
        status.setTextColor(if (ready) cyan else muted)
        connect.text = if (client == null) "Conectar" else "Desconectar"
        username.isEnabled = client == null; password.isEnabled = client == null
        dial.isEnabled = ready && currentId == null
        answer.isEnabled = ready && incoming && currentId != null
        answer.visibility = if (incoming) View.VISIBLE else View.GONE
        end.isEnabled = currentId != null
        mute.isEnabled = active; loud.isEnabled = active
    }

    private fun beginConnection() {
        if (username.text.isBlank() || password.text.isBlank()) {
            status.text = "Informe usuário e senha SIP."; return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 10); return
        }
        val user = username.text.toString().trim()
        val secret = password.text.toString()
        password.text.clear()
        val instance = try { TelnyxClient(applicationContext) } catch (_: Exception) {
            status.text = "Não foi possível iniciar o SDK."; return
        }
        client = instance; connected = false; ready = false
        status.text = "Registrando na Telnyx…"; refresh()
        val job = SupervisorJob(scope.coroutineContext[Job]); sessionJob = job
        val session = CoroutineScope(scope.coroutineContext + job)
        session.launch {
            instance.connectionStatusFlow.collect { state ->
                if (client !== instance) return@collect
                ready = state == ConnectionStatus.CLIENT_READY
                if (ready) connected = true
                status.text = when {
                    ready -> "Conectado · pronto para ligar"
                    state == ConnectionStatus.RECONNECTING -> "Reconectando…"
                    state == ConnectionStatus.DISCONNECTED && connected -> "Conexão encerrada"
                    else -> "Registrando na Telnyx…"
                }
                refresh()
            }
        }
        session.launch {
            instance.errorFlow.collect {
                if (client !== instance) return@collect
                status.text = "A Telnyx reportou um erro. Confira credenciais, rede e permissões da conta."
                if (it.fatal) disconnect("Erro de voz. Reconecte e confira a conta.")
            }
        }
        session.launch {
            instance.socketResponseFlow.collect { response ->
                if (client !== instance) return@collect
                if (response.status == SocketStatus.MESSAGERECEIVED &&
                    response.data?.method == SocketMethod.INVITE.methodName) {
                    val offered = instance.getActiveCalls().values.filter {
                        it.inviteResponse != null && it.callStateFlow.value == CallState.CONNECTING
                    }
                    for (call in offered) {
                        val invite = call.inviteResponse ?: continue
                        if (currentId == invite.callId) continue
                        if (currentId != null) { runCatching { instance.endCall(invite.callId) }; continue }
                        peer = invite.callerIdNumber.ifBlank { "Número não informado" }
                        incoming = true; currentId = invite.callId
                        callStatus.text = "Recebendo chamada de " + peer
                        observe(call); refresh()
                    }
                }
            }
        }
        try {
            instance.connect(credentialConfig = CredentialConfig(
                sipUser = user, sipPassword = secret, sipCallerIDName = null,
                sipCallerIDNumber = null, fcmToken = null,
                ringtone = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
                ringBackTone = null, autoReconnect = false, debug = false
            ))
        } catch (_: Exception) { disconnect("Falha ao registrar na Telnyx.") }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, results)
        if (requestCode == 10) {
            if (results.firstOrNull() == PackageManager.PERMISSION_GRANTED) beginConnection()
            else status.text = "Permissão de microfone necessária para chamadas."
        }
    }

    private fun confirmDial() {
        val number = destination.text.toString().trim().replace(Regex("[ ()-]"), "")
        if (!number.matches(Regex("[+][1-9][0-9]{5,14}"))) {
            callStatus.text = "Digite o número internacional completo, com +."; return
        }
        AlertDialog.Builder(this).setTitle("Chamar " + number + "?")
            .setMessage("A chamada será enviada à Telnyx e poderá gerar cobrança de voz conforme sua conta.")
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Ligar") { _, _ -> place(number) }.show()
    }

    private fun place(number: String) {
        val instance = client ?: return
        if (!ready || currentId != null) return
        try {
            // Caller ID is controlled by the authorized SIP connection, not arbitrary input.
            val call = instance.newInvite("", "", number, "")
            currentId = call.callId; peer = number; incoming = false
            callStatus.text = "Chamando " + number + "…"
            observe(call); refresh()
        } catch (_: Exception) { callStatus.text = "Falha ao iniciar a chamada." }
    }

    private fun accept() {
        val instance = client ?: return
        val id = currentId ?: return
        if (!ready || !incoming) return
        val invite = currentCall()?.inviteResponse ?: return
        try {
            val call = instance.acceptCall(id, invite.callerIdNumber)
            incoming = false
            callStatus.text = "Atendendo…"; observe(call); refresh()
        } catch (_: Exception) { callStatus.text = "Falha ao atender. Você pode recusar e tentar novamente." }
    }

    private fun currentCall(): Call? = currentId?.let { client?.getActiveCalls()?.get(it) }
    private fun terminate() {
        val id = currentId ?: return
        try { client?.endCall(id) } catch (_: Exception) { disconnect("Falha ao desligar. Sessão encerrada.") }
    }

    private fun observe(call: Call) {
        callJob?.cancel()
        callJob = scope.launch {
            call.callStateFlow.collect { state ->
                if (currentId != call.callId) return@collect
                when (state) {
                    CallState.ACTIVE -> { active = true; incoming = false; callStatus.text = "Em chamada · " + peer }
                    CallState.RINGING -> callStatus.text = "Chamando " + peer + "…"
                    CallState.CONNECTING -> callStatus.text = if (incoming) "Chamada recebida · " + peer else "Conectando chamada…"
                    is CallState.DONE -> finishCall("Encerrada")
                    CallState.ERROR -> finishCall("Falha na chamada")
                    is CallState.DROPPED, is CallState.RECONNECTING -> { active = false; callStatus.text = "Recuperando conexão…" }
                    else -> Unit
                }
                refresh()
            }
        }
    }

    private fun finishCall(message: String) {
        if (currentId != null) {
            recent.add(0, message + " · " + peer)
            if (recent.size > 10) recent.removeAt(recent.lastIndex)
            renderHistory()
        }
        currentId = null; incoming = false; active = false; micMuted = false; speaker = false
        mute.text = "Silenciar"; loud.text = "Viva-voz"; callStatus.text = message
    }
    private fun renderHistory() { history.text = if (recent.isEmpty()) "Nenhuma chamada registrada." else recent.joinToString("\n") }
    private fun disconnect(message: String) {
        val instance = client; client = null; ready = false; connected = false
        sessionJob?.cancel(); sessionJob = null; callJob?.cancel(); callJob = null
        currentId?.let { id -> runCatching { instance?.endCall(id) } }
        runCatching { instance?.disconnect() }
        if (currentId != null) finishCall("Sessão encerrada")
        password.text.clear(); status.text = message; refresh()
    }
    override fun onStop() {
        // No push/background service in this personal prototype; do not keep microphone/session hidden.
        if (client != null) disconnect("Sessão encerrada ao sair desta tela.")
        super.onStop()
    }
    override fun onDestroy() { scope.cancel(); super.onDestroy() }
}
