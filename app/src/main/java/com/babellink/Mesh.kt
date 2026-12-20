package com.babellink

import android.content.Context
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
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
 * Host relays every message to all other peers. Links are encrypted by Nearby;
 * the session PIN filters who may connect.
 */
class Mesh(
    context: Context,
    private val onStatus: (String) -> Unit,
    private val onRoster: (List<String>) -> Unit,
    private val onMessage: (JSONObject) -> Unit,
) {
    private val client = Nearby.getConnectionsClient(context)
    private val strategy = Strategy.P2P_STAR
    private val service = "com.babellink.v1"

    private val connected = linkedSetOf<String>()
    private val pendingNames = mutableMapOf<String, String>()
    private val peerInfo = linkedMapOf<String, String>()
    private var pin = ""
    private var me = ""
    private var myLang = Lang.EN
    private var host = false

    fun host(pin: String, name: String, lang: Lang) {
        stop(); this.pin = pin; me = name; myLang = lang; host = true
        client.startAdvertising(
            "BL|$pin|$name", service, lifecycle,
            AdvertisingOptions.Builder().setStrategy(strategy).build(),
        ).addOnSuccessListener { onStatus("Hosting · waiting for others"); broadcastRoster() }
            .addOnFailureListener { onStatus("Could not host: ${it.message}") }
    }

    fun join(pin: String, name: String, lang: Lang) {
        stop(); this.pin = pin; me = name; myLang = lang; host = false
        discover()
    }

    private fun discover() {
        client.startDiscovery(
            service, discovery,
            DiscoveryOptions.Builder().setStrategy(strategy).build(),
        ).addOnSuccessListener { onStatus("Looking for session $pin…") }
            .addOnFailureListener { onStatus("Could not search: ${it.message}") }
    }

    fun broadcast(j: JSONObject) = sendTo(connected.toList(), j)

    fun stop() {
        client.stopAdvertising(); client.stopDiscovery(); client.stopAllEndpoints()
        connected.clear(); pendingNames.clear(); peerInfo.clear()
    }

    private fun sendTo(ids: List<String>, j: JSONObject) {
        if (ids.isEmpty()) return
        client.sendPayload(ids, Payload.fromBytes(j.toString().toByteArray(Charsets.UTF_8)))
    }

    private fun broadcastRoster() {
        if (!host) return
        val list = listOf("$me · ${myLang.code.uppercase()}") + peerInfo.values
        onRoster(list)
        broadcast(JSONObject().put("type", "roster").put("list", JSONArray(list)))
    }

    private val discovery = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            if (!info.endpointName.startsWith("BL|$pin|")) return
            client.stopDiscovery()
            onStatus("Connecting…")
            client.requestConnection("$pin|$me", endpointId, lifecycle)
                .addOnFailureListener { onStatus("Connect failed, retrying…"); discover() }
        }

        override fun onEndpointLost(endpointId: String) {}
    }

    private val lifecycle = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            if (host && !info.endpointName.startsWith("$pin|")) {
                client.rejectConnection(endpointId); return
            }
            pendingNames[endpointId] =
                if (host) info.endpointName.substringAfter("|")
                else info.endpointName.split("|").getOrElse(2) { "Host" }
            client.acceptConnection(endpointId, payloads)
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            if (!result.status.isSuccess) {
                onStatus("Connection refused"); if (!host) discover(); return
            }
            connected += endpointId
            if (host) {
                onStatus("Hosting · ${connected.size} joined")
            } else {
                onStatus("Connected to ${pendingNames[endpointId]}")
                sendTo(listOf(endpointId), JSONObject().put("type", "hello")
                    .put("name", me).put("lang", myLang.code))
            }
        }

        override fun onDisconnected(endpointId: String) {
            connected -= endpointId
            peerInfo.remove(endpointId)
            if (host) { onStatus("Hosting · ${connected.size} joined"); broadcastRoster() }
            else { onStatus("Lost host, searching again…"); onRoster(emptyList()); discover() }
        }
    }

    private val payloads = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            val bytes = payload.asBytes() ?: return
            val j = runCatching { JSONObject(String(bytes, Charsets.UTF_8)) }.getOrNull() ?: return
            when (j.optString("type")) {
                "hello" -> if (host) {
                    peerInfo[endpointId] = "${j.optString("name")} · ${j.optString("lang").uppercase()}"
                    broadcastRoster()
                }
                "roster" -> {
                    val a = j.optJSONArray("list") ?: JSONArray()
                    onRoster(List(a.length()) { a.optString(it) })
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
