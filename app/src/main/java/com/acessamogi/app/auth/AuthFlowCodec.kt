package com.acessamogi.app.auth

import kotlinx.serialization.json.*

object AuthFlowCodec {
    fun encode(record: AuthFlowRecord): String = buildJsonObject {
        put("pending",record.pending?.let { p -> buildJsonObject {
            put("purpose",p.purpose.name); put("state",p.state); put("consuming",p.consuming)
        } } ?: JsonNull)
        put("verifier",record.verifier?.let(::JsonPrimitive) ?: JsonNull)
        put("recovery",record.recovery)
    }.toString()
    fun decode(encoded: String): AuthFlowRecord {
        val json=Json.parseToJsonElement(encoded).jsonObject
        val p=json["pending"] as? JsonObject
        val pending=p?.let { PendingEmail(EmailPurpose.valueOf(it.getValue("purpose").jsonPrimitive.content),
            it.getValue("state").jsonPrimitive.content,it.getValue("consuming").jsonPrimitive.boolean) }
        return AuthFlowRecord(pending,json["verifier"]?.jsonPrimitive?.contentOrNull,json.getValue("recovery").jsonPrimitive.boolean)
    }
}
