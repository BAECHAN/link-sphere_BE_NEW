package com.example.linksphere.domain.auth

import com.webauthn4j.WebAuthnManager
import com.webauthn4j.converter.util.ObjectConverter
import com.webauthn4j.credential.CredentialRecordImpl
import com.webauthn4j.data.AuthenticationParameters
import com.webauthn4j.data.PublicKeyCredentialParameters
import com.webauthn4j.data.PublicKeyCredentialType
import com.webauthn4j.data.RegistrationParameters
import com.webauthn4j.data.attestation.authenticator.AAGUID
import com.webauthn4j.data.attestation.authenticator.AttestedCredentialData
import com.webauthn4j.data.attestation.authenticator.COSEKey
import com.webauthn4j.data.attestation.statement.COSEAlgorithmIdentifier
import com.webauthn4j.data.client.Origin
import com.webauthn4j.data.client.challenge.DefaultChallenge
import com.webauthn4j.server.ServerProperty
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import java.net.URI

/**
 * 브라우저가 보낸 패스키 응답이 맞는지 본다. 관리자 사이트의 주소에서 만들었는지, 이번 요청의 일회용 값에 답한 것인지, 지문이나 PIN으로
 * 본인을 확인했는지, 서명이 맞는지를 webauthn4j가 확인한다. 하나라도 틀리면 null이다.
 *
 * 어느 회사의 인증기인지는 묻지도 확인하지도 않는다(attestation none) - 쓸 사람이 관리자 본인이라 기기를 가릴 이유가 없다.
 */
@Component
class PasskeyValidator(@Value("\${app.admin.url}") adminUrl: String) {

    private val logger = LoggerFactory.getLogger(PasskeyValidator::class.java)

    private val origin = Origin(adminUrl)

    /** 패스키가 묶이는 사이트. 다른 주소의 화면에서는 이 패스키로 서명할 수 없다. */
    val relyingPartyId: String = URI(adminUrl).host

    private val objectConverter = ObjectConverter()
    private val manager = WebAuthnManager.createNonStrictWebAuthnManager(objectConverter)

    /** @param registrationJSON 브라우저의 `PublicKeyCredential.toJSON()`을 글자로 바꾼 것 */
    fun validateRegistration(registrationJSON: String, challenge: String): ValidPasskey? {
        val parameters = RegistrationParameters(serverProperty(challenge), CREDENTIAL_PARAMETERS, true)
        val data = rejectOnFailure { manager.verifyRegistrationResponseJSON(registrationJSON, parameters) } ?: return null
        val authenticatorData = data.attestationObject?.authenticatorData ?: return null
        val credential = authenticatorData.attestedCredentialData ?: return null

        return ValidPasskey(credential.credentialId, objectConverter.cborMapper.writeValueAsBytes(credential.coseKey), authenticatorData.signCount)
    }

    /** @return 이번에 인증기가 알려 준 사용 횟수 */
    fun validateAuthentication(authenticationJSON: String, challenge: String, passkey: ValidPasskey): Long? {
        val publicKey = objectConverter.cborMapper.readValue(passkey.publicKey, COSEKey::class.java)
        val credential = AttestedCredentialData(AAGUID.ZERO, passkey.credentialId, publicKey)
        val record = CredentialRecordImpl(null, null, null, null, passkey.signCount, credential, null, null, null, null)
        val parameters = AuthenticationParameters(serverProperty(challenge), record, listOf(passkey.credentialId), true)

        return rejectOnFailure { manager.verifyAuthenticationResponseJSON(authenticationJSON, parameters) }?.authenticatorData?.signCount
    }

    private fun serverProperty(challenge: String) = ServerProperty.builder().origin(origin).rpId(relyingPartyId).challenge(DefaultChallenge(challenge)).build()

    // 확인에 실패하면 WebAuthnException이지만, 모양이 깨진 JSON은 라이브러리가 감싸지 않아 JacksonException이나 NullPointerException으로
    // 온다(0.31.11에서 확인). 무엇이든 확인하지 못했으면 거절한다
    private fun <T> rejectOnFailure(block: () -> T): T? = try {
        block()
    } catch (e: RuntimeException) {
        logger.warn("[Passkey] 응답을 받아들이지 않음: {}", e.javaClass.simpleName)
        null
    }

    companion object {
        /** 받는 서명 방식. ES256만 적으면 Windows Hello 일부가, RS256만 적으면 휴대폰이 빠진다. */
        val ALGORITHMS: List<COSEAlgorithmIdentifier> = listOf(COSEAlgorithmIdentifier.ES256, COSEAlgorithmIdentifier.RS256)

        private val CREDENTIAL_PARAMETERS = ALGORITHMS.map { PublicKeyCredentialParameters(PublicKeyCredentialType.PUBLIC_KEY, it) }
    }
}

/** 확인을 마친 패스키. 저장하고 다시 읽는 값만 담는다. */
class ValidPasskey(val credentialId: ByteArray, val publicKey: ByteArray, val signCount: Long)
