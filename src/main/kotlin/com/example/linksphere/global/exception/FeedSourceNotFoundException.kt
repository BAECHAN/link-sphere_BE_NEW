package com.example.linksphere.global.exception

import java.util.UUID

class FeedSourceNotFoundException(id: UUID) : RuntimeException("Feed source not found with id: $id")
