package com.example.launcher

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.Socket

data class ServerPingResult(
    val isOnline: Boolean,
    val latencyMs: Int?,
    val playersOnline: Int?,
    val playersMax: Int?,
    val motd: String,
    val versionName: String
)

/**
 * Real Minecraft Java Edition Server List Ping (SLP 1.7+ TCP protocol).
 */
object ServerPingClient {

    suspend fun ping(host: String, port: Int = 25565, timeoutMs: Int = 4500): ServerPingResult =
        withContext(Dispatchers.IO) {
            runCatching {
                val start = System.currentTimeMillis()
                Socket().use { socket ->
                    socket.soTimeout = timeoutMs
                    socket.connect(InetSocketAddress(host.trim(), port), timeoutMs)
                    val connectLatency = (System.currentTimeMillis() - start).toInt()
                    val out = DataOutputStream(socket.getOutputStream())
                    val inp = DataInputStream(socket.getInputStream())

                    // Handshake packet (ID 0x00)
                    val handshake = ByteArrayOutputStream()
                    val hsOut = DataOutputStream(handshake)
                    writeVarInt(hsOut, 0x00)
                    writeVarInt(hsOut, 767) // 1.21 protocol
                    writeString(hsOut, host.trim())
                    hsOut.writeShort(port)
                    writeVarInt(hsOut, 1) // next state: status
                    val hsBytes = handshake.toByteArray()
                    writeVarInt(out, hsBytes.size)
                    out.write(hsBytes)

                    // Status request packet (ID 0x00)
                    writeVarInt(out, 1)
                    out.writeByte(0x00)
                    out.flush()

                    // Read status response packet
                    readVarInt(inp) // total length
                    val packetId = readVarInt(inp)
                    if (packetId != 0x00) error("Unexpected packet ID $packetId")
                    val jsonLen = readVarInt(inp)
                    val jsonBytes = ByteArray(jsonLen.coerceIn(0, 256 * 1024))
                    inp.readFully(jsonBytes)
                    val json = JSONObject(String(jsonBytes, Charsets.UTF_8))

                    val players = json.optJSONObject("players")
                    val online = players?.optInt("online")
                    val max = players?.optInt("max")
                    val versionName = json.optJSONObject("version")?.optString("name", "") ?: ""
                    val motd = parseMotd(json.opt("description"))

                    // Measure ping RTT packet
                    val pingStart = System.currentTimeMillis()
                    val rtt = runCatching {
                        writeVarInt(out, 9)
                        out.writeByte(0x01)
                        out.writeLong(pingStart)
                        out.flush()
                        readVarInt(inp)
                        readVarInt(inp)
                        inp.readLong()
                        (System.currentTimeMillis() - pingStart).toInt()
                    }.getOrDefault(connectLatency)

                    ServerPingResult(
                        isOnline = true,
                        latencyMs = rtt.coerceAtLeast(1),
                        playersOnline = online,
                        playersMax = max,
                        motd = motd.ifBlank { "Online" },
                        versionName = versionName
                    )
                }
            }.getOrElse { e ->
                ServerPingResult(
                    isOnline = false,
                    latencyMs = null,
                    playersOnline = null,
                    playersMax = null,
                    motd = e.message?.take(60) ?: "Unreachable",
                    versionName = ""
                )
            }
        }

    private fun parseMotd(desc: Any?): String {
        val raw = when (desc) {
            is String -> desc
            is JSONObject -> {
                val base = desc.optString("text", "")
                val extras = desc.optJSONArray("extra")
                val sb = StringBuilder(base)
                if (extras != null) {
                    for (i in 0 until extras.length()) {
                        val item = extras.opt(i)
                        if (item is JSONObject) sb.append(item.optString("text", ""))
                        else if (item is String) sb.append(item)
                    }
                }
                sb.toString()
            }
            else -> ""
        }
        return raw.replace(Regex("§[0-9a-fk-or]"), "").replace(Regex("\\s+"), " ").trim()
    }

    private fun writeVarInt(out: DataOutputStream, value: Int) {
        var v = value
        while (true) {
            if ((v and 0x7F.inv()) == 0) {
                out.writeByte(v)
                return
            }
            out.writeByte((v and 0x7F) or 0x80)
            v = v ushr 7
        }
    }

    private fun readVarInt(inp: DataInputStream): Int {
        var numRead = 0
        var result = 0
        var read: Int
        do {
            read = inp.readUnsignedByte()
            val value = read and 0x7F
            result = result or (value shl (7 * numRead))
            numRead++
            if (numRead > 5) error("VarInt too big")
        } while ((read and 0x80) != 0)
        return result
    }

    private fun writeString(out: DataOutputStream, s: String) {
        val bytes = s.toByteArray(Charsets.UTF_8)
        writeVarInt(out, bytes.size)
        out.write(bytes)
    }
}
