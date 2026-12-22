package com.example.linksphere.domain.member

import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.Instant
import java.util.UUID

interface MemberRepository : JpaRepository<TableMember, UUID> {
    fun findByEmail(email: String): TableMember?
    fun existsByEmail(email: String): Boolean
    fun existsByNicknameIgnoreCase(nickname: String): Boolean

    // 로그인한 요청마다 그 회원의 역할을 읽는다(MemberService.findRole). 엔티티를 통째로 읽지 않고 컬럼 하나만 가져온다.
    // 매 요청 DB를 보므로 역할을 바꾸면 다음 요청부터 반영된다.
    @Query("SELECT m.role FROM TableMember m WHERE m.id = :id")
    fun findRoleById(@Param("id") id: UUID?): MemberRole?

    // 회원을 잠그고 지금 저장된 비밀번호 해시를 읽는다(MemberService.holdSessions). 엔티티로 읽으면 앞에서 읽어 둔 옛값이 돌아온다.
    // FOR UPDATE보다 약한 잠금이라, 이 회원의 글·댓글을 INSERT할 때 외래 키 검사가 거는 잠금과는 서로 기다리지 않는다.
    @Query(value = "SELECT password FROM members WHERE id = :id FOR NO KEY UPDATE", nativeQuery = true)
    fun lockAndFindPassword(@Param("id") id: UUID): String?

    // 글 목록의 닉네임 필터(MemberService.findIdsByNicknameContaining). pattern은 호출부가 소문자로 만들어 '!'로 이스케이프한 `%글자%`다.
    // 탈퇴 신청 중인 회원은 실제 닉네임이 아직 남아 있어 이 조건이 없으면 검색에 걸린다. 익명화가 끝난 회원은
    // nickname이 null이라 LIKE에 걸리지 않는다(TableMember.isWithdrawn과 같은 기준).
    @Query("SELECT m.id FROM TableMember m WHERE LOWER(m.nickname) LIKE :pattern ESCAPE '!' AND m.deletionRequestedAt IS NULL")
    fun findIdsByNicknamePattern(@Param("pattern") pattern: String): List<UUID>

    // 글 목록의 작성자 필터(MemberService.findIdsByNicknameIn). nicknames는 호출부가 소문자로 만든다 - LOWER(nickname)의 고유 색인
    // (members_nickname_lower_key)으로 찾는다. 탈퇴 신청 중인 회원을 빼는 기준은 위 닉네임 필터와 같다.
    @Query("SELECT m.id FROM TableMember m WHERE LOWER(m.nickname) IN :nicknames AND m.deletionRequestedAt IS NULL")
    fun findIdsByNicknameIn(@Param("nicknames") nicknames: Collection<String>): List<UUID>

    // 글 목록의 봇 제외 필터(MemberService.findBotIds)
    @Query("SELECT m.id FROM TableMember m WHERE m.isBot = true")
    fun findBotIds(): List<UUID>

    // 고아 이미지 정리 도구(OrphanImageCleanupRunner)용
    @Query("SELECT m.image FROM TableMember m WHERE m.image IS NOT NULL")
    fun findAllImageUrls(): List<String>

    // 댓글 이미지를 지우기 직전에 이 URL(새 이미지는 확장자를 뗀 앞부분)을 누군가 아바타로 쓰는지 확인한다(CommentImageService)
    fun existsByImageStartingWith(prefix: String): Boolean

    // RSS 피드 자동 수집 봇 계정 조회. 파생 쿼리(findFirstByIsBotTrue)는 "Is" 접두어가
    // 프로퍼티명(isBot)과 겹쳐 파싱이 모호해질 수 있어 명시적 @Query를 쓴다. @Query가 있으면 메서드 이름의 First는
    // 무시되고 단건으로 실행된다(spring-data-jpa 4.2.1 AbstractJpaQuery) - LIMIT이 없으면 봇이 두 행일 때
    // IncorrectResultSizeDataAccessException으로 피드 크롤링 전체가 실패한다. 가장 먼저 만든 봇 하나를 고른다.
    @Query("SELECT m FROM TableMember m WHERE m.isBot = true ORDER BY m.createdAt ASC, m.id ASC LIMIT 1")
    fun findFirstByIsBotTrue(): TableMember?

    // AccountPurgeService가 4일마다 퍼지 대상을 고를 때 쓴다. WHERE를 claimForPurge와 정확히
    // 같은 조건(cutoff 이전, 아직 퍼지 전)으로 맞춰야 여기서 뽑은 id가 claim에서 다시
    // 걸러지지 않는다.
    @Query("SELECT m.id FROM TableMember m WHERE m.deletionRequestedAt < :cutoff AND m.deletedAt IS NULL ORDER BY m.deletionRequestedAt")
    fun findIdsPendingPurge(@Param("cutoff") cutoff: Instant?, pageable: Pageable): List<UUID>

    // 로그인 성공 시 탈퇴 신청을 취소한다(AuthService.login). WHERE 조건이 있는 조건부
    // UPDATE라 취소할 신청이 있었는지를 영향받은 행 수로 알 수 있다. 퍼지(claimForPurge)와
    // 겹치면 로그인이 먼저 회원을 잠그거나(퍼지가 0행), 퍼지가 바꾼 비밀번호에 걸려 여기까지
    // 오지 않는다(MemberService.holdSessionsIfPasswordUnchanged).
    @Modifying
    @Query("UPDATE TableMember m SET m.deletionRequestedAt = NULL WHERE m.id = :id AND m.deletionRequestedAt IS NOT NULL AND m.deletedAt IS NULL")
    fun cancelDeletionRequest(@Param("id") id: UUID?): Int

    // AccountPurgeService가 퍼지를 시작하기 전에 "내가 이 회원을 처리할 권리를 얻었는지"
    // 확정하는 데 쓴다. cutoff 재검증(WHERE ... < :cutoff)이 findIdsPendingPurge로 목록을
    // 뽑은 뒤 그 사이 로그인으로 복구된 회원을 걸러낸다. deletedAt을 이 UPDATE에서 같이
    // 세팅해 "claim 성공 = 퍼지 완료로 확정"을 한 문장으로 만든다.
    @Modifying
    @Query("UPDATE TableMember m SET m.deletedAt = :now WHERE m.id = :id AND m.deletionRequestedAt < :cutoff AND m.deletedAt IS NULL")
    fun claimForPurge(@Param("id") id: UUID?, @Param("cutoff") cutoff: Instant?, @Param("now") now: Instant?): Int
}
