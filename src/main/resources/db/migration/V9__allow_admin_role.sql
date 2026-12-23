-- 관리자 페이지를 쓰는 역할(docs/plans/2026-12-23-admin-ai-analysis.md). 값의 뜻은 domain/member/MemberRole.kt에 있다.
-- 이 역할을 아는 코드가 배포된 뒤에 회원에게 준다. 먼저 주면 그 회원을 읽을 때 enum 변환이 실패한다.
SET LOCAL lock_timeout = '5s';

ALTER TABLE public.members
    DROP CONSTRAINT members_role_check,
    ADD CONSTRAINT members_role_check CHECK (role IN ('USER', 'DEMO', 'ADMIN'));

COMMENT ON COLUMN public.members.role IS '회원 역할 (USER: 일반 회원, DEMO: 비밀번호를 공개한 공유 계정이라 계정 설정을 바꾸지 못함, ADMIN: 관리자 페이지를 쓰는 회원)';
