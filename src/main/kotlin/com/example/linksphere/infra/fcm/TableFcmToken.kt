package com.example.linksphere.infra.fcm

import jakarta.persistence.*
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "fcm_tokens")
class TableFcmToken(
    @Id
    @Column(name = "id", nullable = false)
    val id: UUID = UUID.randomUUID(),

    @Column(name = "user_id", nullable = false)
    val userId: UUID,

    // 이 기기로 알림을 보내는 주소. 2026-12-21부터 FE가 Firebase 등록 토큰 대신 FID(Firebase Installation ID)를 넣는다.
    // 그 전에 쌓인 행에는 등록 토큰이 남아 있고, 그 회원에게 알림을 보낼 때 FcmService가 세션이 죽은 행을 지운다
    @Column(name = "token", nullable = false, unique = true, columnDefinition = "text")
    val token: String,

    // WEB, ANDROID, IOS
    @Column(name = "platform", nullable = false, length = 10)
    val platform: String = "WEB",

    // 이 토큰을 등록한 세션의 회전 계열(TableMemberSession.familyId). 그 계열이 죽으면
    // (로그아웃·재사용탐지·비밀번호변경) 이 토큰도 발송 대상에서 제외된다(FcmService.sendToUser).
    // nullable: 이 컬럼 도입 이전에 등록된 레거시 행은 계열을 모르므로 즉시 비활성 취급된다.
    @Column(name = "session_family_id")
    val sessionFamilyId: UUID? = null,

    @Column(name = "created_at", nullable = false)
    val createdAt: Instant = Instant.now(),

    @Column(name = "updated_at", nullable = false)
    val updatedAt: Instant = Instant.now(),
)
