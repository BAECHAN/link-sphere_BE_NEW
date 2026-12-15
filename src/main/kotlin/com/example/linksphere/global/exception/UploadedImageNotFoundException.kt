package com.example.linksphere.global.exception

/** 없는 업로드이거나 남의 업로드일 때. 둘을 구분해 알려 주지 않는다. */
class UploadedImageNotFoundException : RuntimeException("Uploaded image not found")
