package com.rttl

import android.content.Context
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.BandwidthInfo
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionOptions
import com.google.android.gms.nearby.connection.ConnectionType
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import org.json.JSONArray
import org.json.JSONObject

/**
 * Star network over Nearby Connections (Bluetooth / Wi-Fi Direct, no internet).
 * Hosts advertise "RTTL|<name>" so every phone running the app sees them.
 * The PIN is never broadcast: joiners send it in the connection request and
 * the host rejects wrong ones. Links are encrypted by Nearby.
 */
class Mesh(
    context: Context,
    private val onStatusRaw: (Txt) -> Unit,
    private val onRoster: (List<String>) -> Unit,
    private val onMessage: (JSONObject) -> Unit,
    private val onSessions: (List<Session>) -> Unit,
    /** Per peer: name to link quality (1 = Bluetooth LE, 2 = Bluetooth, 3 = Wi-Fi). */
    private val onLinks: (List<Pair<String, Int>>) -> Unit = {},
    /** Host: a peer said hello (send it the history). */
    private val onPeerJoined: (String) -> Unit = {},
    private val onPeers: (List<Peer>) -> Unit = {},
) {
    private fun emitPeers(list: List<String>, q: List<Int>) = onPeers(list.mapIndexed { i, s ->
        Peer(s.substringBeforeLast(" · ").trim(), s.substringAfterLast(" · ", "").trim(), q.getOrElse(i) { 0 }, i == 0)
    })
    private val links = linkedMapOf<String, Int>()
    private var rosterLinks = listOf<Pair<String, Int>>() // other peers' links, sent by the host
    private fun pushLinks() = onLinks(links.map { (id, q) -> (pendingNames[id] ?: "?") to q } + rosterLinks)
    private val onStatus: (Txt) -> Unit = { txt -> DebugLog.d("NET", txt(En)); onStatusRaw(txt) }
    private val client = Nearby.getConnectionsClient(context)
    private val strategy = Strategy.P2P_STAR
    private val service = "com.rttl.v1"
    private val prefix = "RTTL|"

    private val connected = linkedSetOf<String>()
    private val pendingNames = mutableMapOf<String, String>()
    private val peerInfo = linkedMapOf<String, String>()
    private val found = linkedMapOf<String, Session>()
    private var pin = ""
    private var me = ""
    private var myLang = Lang.EN
    private var host = false
    private var scanning = false
    private var target: Session? = null
    private var rejoin = false

    fun host(pin: String, name: String, lang: Lang) {
        stop(); this.pin = pin; me = name; myLang = lang; host = true
        client.startAdvertising(
            prefix + name, service, lifecycle,
            AdvertisingOptions.Builder().setStrategy(strategy).build(),
        ).addOnSuccessListener { onStatus { it.hosting }; broadcastRoster() }
            .addOnFailureListener { e -> onStatus(err(e)) }
    }

    /** Find nearby hosts; results go to [onSessions]. */
    fun scan(name: String, lang: Lang) {
        me = name; myLang = lang
        if (scanning || host) return
        scanning = true
        client.startDiscovery(service, discovery, DiscoveryOptions.Builder().setStrategy(strategy).build())
            .addOnFailureListener { e ->
                if (code(e) != 8002) { scanning = false; onStatus(err(e)) }
            }
    }

    /** True = never switch radios for speed (stays on Bluetooth, Wi-Fi left untouched). */
    var btOnly = false
    private val queue = ArrayDeque<Session>()

    fun join(s: Session, pin: String, name: String, lang: Lang) = joinAny(listOf(s), pin, name, lang)

    /** Tries each session in turn until one accepts the PIN. */
    fun joinAny(list: List<Session>, pin: String, name: String, lang: Lang) {
        this.pin = pin; me = name; myLang = lang; host = false
        queue.clear(); queue.addAll(list)
        stopScan()
        tryNext()
    }

    private fun tryNext() {
        val s = queue.removeFirstOrNull() ?: run { onStatus { it.wrongPin }; return }
        target = s
        onStatus { it.connecting }
        request(s.id)
    }

    val peerCount get() = connected.size

    fun broadcast(j: JSONObject) = sendTo(connected.toList(), j)

    fun stop() {
        client.stopAdvertising(); client.stopDiscovery(); client.stopAllEndpoints()
        connected.clear(); pendingNames.clear(); peerInfo.clear(); found.clear(); links.clear(); rosterLinks = emptyList(); pushLinks()
        scanning = false; host = false; rejoin = false; target = null
        onSessions(emptyList()); onPeers(emptyList())
    }

    fun restartScan(name: String, lang: Lang) {
        if (host || connected.isNotEmpty()) return
        stopScan(); found.clear(); onSessions(emptyList())
        scan(name, lang)
    }

    private fun stopScan() { client.stopDiscovery(); scanning = false }

    private fun request(id: String) {
        val opts = ConnectionOptions.Builder()
            .setConnectionType(if (btOnly) ConnectionType.NON_DISRUPTIVE else ConnectionType.BALANCED).build()
        DebugLog.d("NET", "request connection to ${target?.host} btOnly=$btOnly")
        client.requestConnection("$pin|$me", id, lifecycle, opts)
            .addOnFailureListener { e -> if (queue.isNotEmpty()) tryNext() else onStatus(err(e)) }
    }

    private fun code(e: Exception): Int? = (e as? ApiException)?.statusCode

    private fun err(e: Exception): Txt {
        val c = code(e)
        return when {
            c == 8007 -> { s -> s.radioOff }
            c != null && c in 8030..8050 -> { s -> s.permsMissing }
            else -> { s -> s.error(c?.toString() ?: (e.message ?: "")) }
        }
    }

    private fun joined(): Txt { val n = connected.size; return { it.hostingJoined(n) } }

    fun sendOne(id: String, j: JSONObject) = sendTo(listOf(id), j)

    private fun sendTo(ids: List<String>, j: JSONObject) {
        if (ids.isEmpty()) return
        client.sendPayload(ids, Payload.fromBytes(j.toString().toByteArray(Charsets.UTF_8)))
    }

    private fun broadcastRoster() {
        if (!host) return
        val list = listOf("$me · ${myLang.code.uppercase()}") + peerInfo.values
        val lk = JSONArray().put(-1)
        peerInfo.keys.forEach { lk.put(links[it] ?: 0) }
        onRoster(list)
        emitPeers(list, listOf(-1) + peerInfo.keys.map { links[it] ?: 0 })
        broadcast(JSONObject().put("type", "roster").put("list", JSONArray(list)).put("links", lk))
    }

    private val discovery = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            if (!info.endpointName.startsWith(prefix)) return
            val s = Session(endpointId, info.endpointName.removePrefix(prefix))
            found[endpointId] = s
            onSessions(found.values.toList())
            if (rejoin && s.host == target?.host) {
                rejoin = false; target = s; stopScan(); onStatus { it.connecting }; request(endpointId)
            }
        }

        override fun onEndpointLost(endpointId: String) {
            found.remove(endpointId)
            onSessions(found.values.toList())
        }
    }

    private val lifecycle = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            if (host) {
                if (info.endpointName.substringBefore("|") != pin) {
                    client.rejectConnection(endpointId); return
                }
                pendingNames[endpointId] = info.endpointName.substringAfter("|")
            } else {
                pendingNames[endpointId] = target?.host ?: "Host"
            }
            client.acceptConnection(endpointId, payloads)
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            if (!result.status.isSuccess) {
                if (!host) { if (queue.isNotEmpty()) tryNext() else onStatus { it.wrongPin } }
                return
            }
            connected += endpointId
            queue.clear()
            links[endpointId] = 0; pushLinks()
            if (host) {
                onStatus(joined())
            } else {
                val nm = pendingNames[endpointId] ?: ""
                onStatus { it.connectedTo(nm) }
                sendTo(listOf(endpointId), JSONObject().put("type", "hello")
                    .put("name", me).put("lang", myLang.code))
            }
        }

        override fun onBandwidthChanged(endpointId: String, info: BandwidthInfo) {
            links[endpointId] = info.quality; pushLinks()
            DebugLog.d("NET", "link ${pendingNames[endpointId]} quality=${info.quality}")
            if (host) broadcastRoster()
        }

        override fun onDisconnected(endpointId: String) {
            connected -= endpointId
            links.remove(endpointId); pushLinks()
            peerInfo.remove(endpointId)
            if (host) {
                onStatus(joined()); broadcastRoster()
            } else {
                onStatus { it.lostHost }; onRoster(emptyList())
                rejoin = true; scan(me, myLang)
            }
        }
    }

    private val payloads = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            val bytes = payload.asBytes() ?: return
            val j = runCatching { JSONObject(String(bytes, Charsets.UTF_8)) }.getOrNull() ?: return
            if (j.optString("type") != "act") DebugLog.d("NET", "recv ${j.optString("type")} from ${pendingNames[endpointId]} final=${j.optBoolean("final")} lang=${j.optString("lang")}")
            when (j.optString("type")) {
                "hello" -> if (host) {
                    peerInfo[endpointId] = "${j.optString("name")} · ${j.optString("lang").uppercase()}"
                    broadcastRoster()
                    onPeerJoined(endpointId)
                }
                "roster" -> {
                    val a = j.optJSONArray("list") ?: JSONArray()
                    val l = j.optJSONArray("links")
                    onRoster(List(a.length()) { a.optString(it) })
                    emitPeers(List(a.length()) { a.optString(it) }, List(a.length()) { l?.optInt(it, 0) ?: 0 })
                    rosterLinks = (0 until a.length()).mapNotNull { i ->
                        val q = l?.optInt(i, -1) ?: -1
                        val n = a.optString(i).substringBefore(" ·")
                        if (q < 0 || n == me) null else n to q
                    }
                    pushLinks()
                }
                else -> {
                    onMessage(j)
                    if (host) sendTo(connected.filter { it != endpointId }, j)
                }
            }
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {}
    }
}
