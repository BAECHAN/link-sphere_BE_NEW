-- 값마다 무엇을 할 수 있는지는 코드에만 있어(domain/member/MemberRole.kt), Supabase 화면에서 표를 볼 때도 알 수 있게 한다.
COMMENT ON COLUMN public.members.role IS '회원 역할 (USER: 일반 회원, DEMO: 비밀번호를 공개한 공유 계정이라 계정 설정을 바꾸지 못함)';
