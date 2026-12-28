package com.example.linksphere.domain.auth

import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.Repository
import org.springframework.data.repository.query.Param

interface AdminAllowedNetworkRepository : Repository<TableAdminAllowedNetwork, String> {

    @Query(value = "SELECT EXISTS (SELECT 1 FROM admin_allowed_networks n WHERE n.network >>= CAST(:clientIP AS inet))", nativeQuery = true)
    fun containsIP(@Param("clientIP") clientIP: String): Boolean

    // 목록에 넣을 단위로 바꾼 주소. IPv6은 같은 집에서도 뒤 64비트가 자주 바뀌어 앞 64비트만 본다
    @Query(
        value = "SELECT CAST(network(set_masklen(CAST(:clientIP AS inet), CASE family(CAST(:clientIP AS inet)) WHEN 4 THEN 32 ELSE 64 END)) AS text)",
        nativeQuery = true,
    )
    fun toNetwork(@Param("clientIP") clientIP: String): String
}
