package com.example.linksphere.global.exception

import java.util.UUID

/** 숨겨져 있지 않거나 내가 쓰지 않은 글이나 댓글을 다시 봐 달라고 할 때. 그 사이 운영자가 되돌린 경우가 많다. */
class ContentNotHiddenException(id: UUID) : RuntimeException("Content is not hidden: $id")
