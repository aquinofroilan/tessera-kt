package com.aquinofroilan.tessera.domain.notification.repository

import com.aquinofroilan.tessera.domain.notification.model.Notification
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.time.LocalDateTime

@Repository
interface NotificationRepository : JpaRepository<Notification, java.util.UUID> {
    fun findByRecipientUserIdAndOrganizationIdAndInAppTrueOrderByCreatedAtDesc(
        recipientUserId: java.util.UUID,
        organizationId: java.util.UUID,
    ): List<Notification>

    fun countByRecipientUserIdAndOrganizationIdAndInAppTrueAndReadAtIsNull(
        recipientUserId: java.util.UUID,
        organizationId: java.util.UUID,
    ): Long

    @Modifying
    @Query(
        """
        UPDATE Notification n
           SET n.readAt = :readAt
         WHERE n.recipientUserId = :recipientUserId
           AND n.organizationId = :organizationId
           AND n.inApp = true
           AND n.readAt IS NULL
        """,
    )
    fun markAllReadFor(
        @Param("recipientUserId") recipientUserId: java.util.UUID,
        @Param("organizationId") organizationId: java.util.UUID,
        @Param("readAt") readAt: LocalDateTime,
    ): Int
}
