package com.example.linksphere.domain.auth

import com.example.linksphere.global.common.SecureToken
import com.example.linksphere.support.FakePasskeyDevice
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.util.Base64

/** 가짜 인증기가 실제로 서명한 응답으로 무엇을 받아들이고 거절하는지 본다. */
class PasskeyValidatorTest {

    private val validator = PasskeyValidator(FakePasskeyDevice.ORIGIN)
    private val device = FakePasskeyDevice()

    @Test
    fun `이번 요청에 답한 패스키를 받아들인다`() {
        val passkey = register()
        val challenge = SecureToken.generate()

        val signCount = validator.validateAuthentication(device.sign(requestOptions(challenge, passkey)), challenge, passkey)

        assertNotNull(signCount)
    }

    // 가짜 로그인 화면에 속아 지문을 대도 그 주소가 서명에 들어 있어 쓸 수 없다
    @Test
    fun `다른 사이트 주소에서 만든 응답은 거절한다`() {
        val passkey = register()
        val challenge = SecureToken.generate()

        assertNull(validator.validateRegistration(device.register(creationOptions(challenge), PHISHING), challenge))
        assertNull(validator.validateAuthentication(device.sign(requestOptions(challenge, passkey), PHISHING), challenge, passkey))
    }

    @Test
    fun `다른 요청의 일회용 값에 답한 응답은 거절한다`() {
        val passkey = register()
        val old = SecureToken.generate()

        assertNull(validator.validateRegistration(device.register(creationOptions(old)), SecureToken.generate()))
        assertNull(validator.validateAuthentication(device.sign(requestOptions(old, passkey)), SecureToken.generate(), passkey))
    }

    @Test
    fun `지문이나 PIN으로 본인을 확인하지 않은 응답은 거절한다`() {
        val passkey = register()
        val challenge = SecureToken.generate()
        val registration = creationOptions(challenge).copy(authenticatorSelection = PasskeyAuthenticatorSelection("required", true, "discouraged"))
        val authentication = requestOptions(challenge, passkey).copy(userVerification = "discouraged")

        assertNull(validator.validateRegistration(device.register(registration), challenge))
        assertNull(validator.validateAuthentication(device.sign(authentication), challenge, passkey))
    }

    @Test
    fun `다른 사이트에 묶인 패스키는 거절한다`() {
        val challenge = SecureToken.generate()
        val registration = creationOptions(challenge).copy(rp = PasskeyRelyingParty("example.com", "다른 사이트"))

        assertNull(validator.validateRegistration(device.register(registration), challenge))
    }

    @Test
    fun `등록하지 않은 패스키와 다른 키의 서명은 거절한다`() {
        val passkey = register()
        val stranger = register()
        val challenge = SecureToken.generate()
        val signedByStranger = device.sign(requestOptions(challenge, stranger))

        assertNull(validator.validateAuthentication(signedByStranger, challenge, passkey))
        // 번호는 맞는데 키가 다르다
        assertNull(validator.validateAuthentication(signedByStranger, challenge, ValidPasskey(stranger.credentialId, passkey.publicKey, 0)))
    }

    // 복제된 패스키를 쓰면 횟수가 뒤로 간다
    @Test
    fun `사용 횟수가 늘지 않은 응답은 거절한다`() {
        val passkey = register()
        val challenge = SecureToken.generate()
        val ahead = ValidPasskey(passkey.credentialId, passkey.publicKey, signCount = 100)

        assertNull(validator.validateAuthentication(device.sign(requestOptions(challenge, ahead)), challenge, ahead))
    }

    @Test
    fun `모양이 깨진 응답은 예외 없이 거절한다`() {
        val passkey = register()
        val challenge = SecureToken.generate()

        listOf("", "not json", "null", "[]", "{}", """{"id":"a","rawId":"a","type":"public-key","response":{}}""", """{"id":1,"rawId":null}""").forEach {
            assertNull(validator.validateRegistration(it, challenge), it)
            assertNull(validator.validateAuthentication(it, challenge, passkey), it)
        }
        // 등록과 확인의 응답을 서로 바꿔 보내도 같다
        assertNull(validator.validateRegistration(device.sign(requestOptions(challenge, passkey)), challenge))
        assertNull(validator.validateAuthentication(device.register(creationOptions(challenge)), challenge, passkey))
    }

    @Test
    fun `패스키는 관리자 사이트의 호스트에 묶인다`() {
        assertEquals("admin.linksphere.click", validator.relyingPartyId)
        assertEquals("localhost", PasskeyValidator("http://localhost:31120").relyingPartyId)
    }

    private fun register(): ValidPasskey {
        val challenge = SecureToken.generate()

        return validator.validateRegistration(device.register(creationOptions(challenge)), challenge)!!
    }

    private fun creationOptions(challenge: String) = PasskeyCreationOptions(
        rp = PasskeyRelyingParty(validator.relyingPartyId, "LinkSphere 관리자"),
        // 인증기는 같은 사용자의 패스키를 새것으로 바꾼다 - 여러 개를 만들어 견주려고 매번 다른 사용자로 등록한다
        user = PasskeyUser(SecureToken.generate(), "admin@example.com", "admin@example.com"),
        challenge = challenge,
        pubKeyCredParams = listOf(PasskeyAlgorithm("public-key", -7)),
        timeout = 300_000,
        authenticatorSelection = PasskeyAuthenticatorSelection("required", true, "required"),
        attestation = "none",
    )

    private fun requestOptions(challenge: String, passkey: ValidPasskey) = PasskeyRequestOptions(
        challenge = challenge,
        timeout = 300_000,
        rpId = validator.relyingPartyId,
        allowCredentials = listOf(PasskeyDescriptor("public-key", Base64.getUrlEncoder().withoutPadding().encodeToString(passkey.credentialId))),
        userVerification = "required",
    )

    private companion object {
        const val PHISHING = "https://admin.linksphere.example"
    }
}
