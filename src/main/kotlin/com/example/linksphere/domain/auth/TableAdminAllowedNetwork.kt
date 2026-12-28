package com.example.linksphere.domain.auth

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table

/**
 * 관리자 사이트에 들어올 수 있는 인터넷 주소. 앱은 이 표를 고치지 않고, 읽을 때도 cidr 비교가 필요해 네이티브 쿼리만 쓴다
 * (AdminAllowedNetworkRepository). 엔티티는 저장소를 만들려고 둔다.
 */
@Entity
@Table(name = "admin_allowed_networks")
class TableAdminAllowedNetwork(@Id @Column(name = "network", nullable = false) val network: String)
