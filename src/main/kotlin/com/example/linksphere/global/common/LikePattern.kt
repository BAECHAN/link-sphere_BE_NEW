package com.example.linksphere.global.common

/** 입력한 글자를 LIKE로 그대로 찾을 때 쓰는 패턴. 와일드카드(%, _)를 글자로 바꾸므로 쿼리에도 `ESCAPE '!'`를 적는다. */
object LikePattern {
    const val ESCAPE = '!'

    private val SPECIAL_CHARS = Regex("[!%_]")

    fun escape(text: String): String = text.replace(SPECIAL_CHARS) { "$ESCAPE${it.value}" }

    /** [text]가 어디든 들어 있으면 맞는 패턴. */
    fun contains(text: String): String = "%${escape(text)}%"
}
