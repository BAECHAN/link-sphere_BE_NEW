package com.example.linksphere.global.exception

class DuplicateFeedSourceException(url: String) : RuntimeException("Feed source already exists: $url")
