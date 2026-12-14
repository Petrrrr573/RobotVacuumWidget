package com.eta.aquilowidget.cloud

import com.eta.aquilowidget.data.CleanMode
import com.eta.aquilowidget.data.CleaningConfig
import org.junit.Assert.assertEquals
import org.junit.Test

class AquiloCryptoTest {

    @Test
    fun aesKeyAndEncryptDecryptMatchReference() {
        val tenant = AquiloCloudClient.TENANT_ID
        val key = String(AquiloCrypto.aesKey(tenant), Charsets.UTF_8)
        assertEquals(16, key.length)

        val plain = "user@example.com"
        val cipherText = AquiloCrypto.encrypt(tenant, plain)
        val decrypted = AquiloCrypto.decrypt(tenant, cipherText)
        assertEquals(plain, decrypted)
    }

    @Test
    fun signDataMatchesPythonOrderAndFormat() {
        val body = linkedMapOf<String, Any?>(
            "tenantId" to AquiloCloudClient.TENANT_ID,
            "lang" to "en",
            "token" to null,
            "phoneSys" to 1,
            "noticeSetting" to linkedMapOf("andIpad" to "abc", "android" to "abc"),
        )
        val expected = "tenantId1683377117091946496langen" +
            "tokennullphoneSys1noticeSetting{\"andIpad\":\"abc\",\"android\":\"abc\"}"
        assertEquals(expected, AquiloCrypto.signData(body))
    }

    @Test
    fun mqttCommandPayloadsMatchExactSpec() {
        val client = AquiloCloudClient()
        val (cleanTopic, cleanBody) = client.buildCommandPacket("4412508000680", VacuumCommand.CLEAN, "1700000000000")
        assertEquals("/mqtt/1683391201315745792/4412508000680/thing/service_invoke/set_room_clean", cleanTopic)
        assertEquals(
            """{"msgId":"1700000000000","version":"3.0","tenantId":"1683377117091946496","method":"service.set_room_clean","params":{"ctrl_value":1,"room_ids":[],"clean_type":0}}""",
            cleanBody
        )

        val (pauseTopic, pauseBody) = client.buildCommandPacket("4412508000680", VacuumCommand.PAUSE, "1700000000000")
        assertEquals("/mqtt/1683391201315745792/4412508000680/thing/service_invoke/set_room_clean", pauseTopic)
        assertEquals(
            """{"msgId":"1700000000000","version":"3.0","tenantId":"1683377117091946496","method":"service.set_room_clean","params":{"ctrl_value":2,"room_ids":[],"clean_type":0}}""",
            pauseBody
        )

        val (dockTopic, dockBody) = client.buildCommandPacket("4412508000680", VacuumCommand.DOCK, "1700000000000")
        assertEquals("/mqtt/1683391201315745792/4412508000680/thing/service_invoke/start_recharge", dockTopic)
        assertEquals(
            """{"msgId":"1700000000000","version":"3.0","tenantId":"1683377117091946496","method":"service.start_recharge","params":{}}""",
            dockBody
        )

        val customConfig = CleaningConfig(
            selectedRoomIds = listOf(12, 13),
            mode = CleanMode.VAC_AND_MOP,
            suctionLevel = 4,
            waterLevel = 2,
            passes = 2,
        )
        val (_, roomCleanBody) = client.buildCommandPacket("4412508000680", VacuumCommand.CLEAN, "1700000000000", customConfig)
        assertEquals(
            """{"msgId":"1700000000000","version":"3.0","tenantId":"1683377117091946496","method":"service.set_room_clean","params":{"ctrl_value":1,"room_ids":[12,13],"clean_type":0}}""",
            roomCleanBody
        )
        val propsBody = client.buildCleanPropsPayload(customConfig, "1700000000000")
        assertEquals(
            """{"msgId":"1700000000000","version":"3.0","tenantId":"1683377117091946496","method":"prop.set","params":{"custom_type":0,"wind":4,"water":2,"repeat_state":1}}""",
            propsBody
        )
    }
}
