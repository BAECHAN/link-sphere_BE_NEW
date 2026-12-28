package com.example.linksphere.support

import com.example.linksphere.domain.auth.PasskeyCreationOptions
import com.example.linksphere.domain.auth.PasskeyRequestOptions
import com.webauthn4j.converter.util.ObjectConverter
import com.webauthn4j.data.PublicKeyCredentialCreationOptions
import com.webauthn4j.data.PublicKeyCredentialRequestOptions
import com.webauthn4j.data.client.Origin
import com.webauthn4j.test.authenticator.webauthn.NoneAttestationAuthenticator
import com.webauthn4j.test.authenticator.webauthn.WebAuthnAuthenticatorAdaptor
import com.webauthn4j.test.client.ClientPlatform
import java.security.MessageDigest
import java.util.Base64

/**
 * 브라우저와 인증기(지문을 읽는 기기) 대신 패스키를 만들고 서명한다. 서버가 준 옵션을 브라우저처럼 JSON으로 받아 읽으므로, 옵션의 이름이나
 * 모양이 WebAuthn 표준과 다르면 여기서 실패한다.
 */
class FakePasskeyDevice {

    private val converter = ObjectConverter()
    private val authenticator = WebAuthnAuthenticatorAdaptor(NoneAttestationAuthenticator())

    fun register(options: PasskeyCreationOptions, origin: String = ORIGIN): String {
        val standard = converter.jsonMapper.convertValue(options, PublicKeyCredentialCreationOptions::class.java)
        val credential = ClientPlatform(Origin(origin), authenticator).create(standard)
        val response = credential.response!!
        val attestationObject = response.attestationObject.copyOf()

        if (options.authenticatorSelection.userVerification != "required") {
            clearUserVerified(attestationObject, options.rp.id)
        }

        return toJSON(credential.rawId, mapOf("clientDataJSON" to encode(response.clientDataJSON), "attestationObject" to encode(attestationObject)))
    }

    // 라이브러리의 가짜 인증기는 등록할 때 본인을 확인했다는 표시를 늘 켠다. 표시는 사이트 이름의 해시 바로 뒤 한 바이트에 있다
    private fun clearUserVerified(attestationObject: ByteArray, relyingPartyId: String) {
        val siteHash = MessageDigest.getInstance("SHA-256").digest(relyingPartyId.toByteArray())
        val flags = attestationObject.indices.first { start -> siteHash.indices.all { attestationObject.getOrNull(start + it) == siteHash[it] } } + siteHash.size
        attestationObject[flags] = (attestationObject[flags].toInt() and USER_VERIFIED.inv()).toByte()
    }

    fun sign(options: PasskeyRequestOptions, origin: String = ORIGIN): String {
        val standard = converter.jsonMapper.convertValue(options, PublicKeyCredentialRequestOptions::class.java)
        val credential = ClientPlatform(Origin(origin), authenticator).get(standard)
        val response = credential.response!!

        return toJSON(
            credential.rawId,
            mapOf(
                "clientDataJSON" to encode(response.clientDataJSON),
                "authenticatorData" to encode(response.authenticatorData),
                "signature" to encode(response.signature),
            ),
        )
    }

    // 브라우저의 PublicKeyCredential.toJSON()과 같은 모양
    private fun toJSON(id: ByteArray, response: Map<String, String>): String = converter.jsonMapper.writeValueAsString(
        mapOf("id" to encode(id), "rawId" to encode(id), "type" to "public-key", "response" to response, "clientExtensionResults" to emptyMap<String, Any>()),
    )

    private fun encode(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    companion object {
        const val ORIGIN = "https://admin.linksphere.click"
        private const val USER_VERIFIED = 0x04
    }
}
