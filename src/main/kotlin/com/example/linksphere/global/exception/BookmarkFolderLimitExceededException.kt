package com.example.linksphere.global.exception

class BookmarkFolderLimitExceededException(limit: Int) : RuntimeException("Bookmark folder limit exceeded: $limit")
