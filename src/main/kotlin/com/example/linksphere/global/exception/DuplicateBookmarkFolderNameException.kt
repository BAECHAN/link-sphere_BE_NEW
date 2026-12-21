package com.example.linksphere.global.exception

class DuplicateBookmarkFolderNameException(name: String) : RuntimeException("Folder name already exists: $name")
