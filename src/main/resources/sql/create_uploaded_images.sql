-- 이미지 업로드 기록 - 스키마 생성
-- ddl-auto: none 이므로 수동 실행 필요. 이 표를 쓰는 코드를 배포하기 전에 실행한다.
-- 되돌리기: DROP TABLE uploaded_images; (다른 표가 이 표를 가리키지 않는다)

-- 1. 업로드 주소 하나에 행 하나다. 검사가 끝나면 status와 completed_at을 채운다
CREATE TABLE IF NOT EXISTS uploaded_images (
    id           UUID        NOT NULL, -- 공개 주소의 파일 이름. 앱이 만든다
    member_id    UUID        NOT NULL,
    status       VARCHAR(20) NOT NULL, -- PENDING, READY, REJECTED
    reason       VARCHAR(40),          -- 거절 이유: NOT_IMAGE, TOO_LARGE, TOO_MANY_PIXELS, TOO_MANY_FRAMES, TOO_SLOW
    created_at   TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    completed_at TIMESTAMPTZ,
    CONSTRAINT pk_uploaded_images PRIMARY KEY (id),
    CONSTRAINT fk_uploaded_images_member FOREIGN KEY (member_id) REFERENCES members (id) ON DELETE CASCADE
);

-- 2. 하루 지난 PENDING을 지우는 정리 작업용 인덱스
CREATE INDEX IF NOT EXISTS idx_uploaded_images_created ON uploaded_images (created_at);

-- 3. 다른 표와 같이 Supabase 공개 API에서 읽지 못하게 한다
ALTER TABLE uploaded_images ENABLE ROW LEVEL SECURITY;
