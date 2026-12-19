package com.example.realtime.audit.repository;

import com.example.realtime.audit.domain.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    Optional<AuditLog> findFirstByRequestIdAndEventTypeAndProcessingStatusOrderByCreatedAtDescIdDesc(
            java.util.UUID requestId, String eventType, String processingStatus);

    Optional<AuditLog> findByConsumerGroupAndSourceTopicAndSourceTopicIdAndSourcePartitionAndSourceOffsetAndEventType(
            String consumerGroup, String sourceTopic, String sourceTopicId, Integer sourcePartition, Long sourceOffset,
            String eventType
    );

    /** One message's audit of one event type; the topic ID separates a recreated topic's offsets. */
    default Optional<AuditLog> findMessageEvent(String consumerGroup, String sourceTopic, String sourceTopicId,
                                                Integer sourcePartition, Long sourceOffset, String eventType) {
        return findByConsumerGroupAndSourceTopicAndSourceTopicIdAndSourcePartitionAndSourceOffsetAndEventType(
                consumerGroup, sourceTopic, sourceTopicId, sourcePartition, sourceOffset, eventType);
    }

    @Modifying
    @Query(value = """
            INSERT INTO audit_log (
                transfer_id, request_id, event_type, processing_status, error_code, error_message,
                consumer_group, source_topic, source_topic_id, source_partition, source_offset, attempt_count
            ) VALUES (
                :#{#audit.transfer == null ? null : #audit.transfer.id}, :#{#audit.requestId},
                :#{#audit.eventType}, :#{#audit.processingStatus}, :#{#audit.errorCode}, :#{#audit.errorMessage},
                :#{#audit.consumerGroup}, :#{#audit.sourceTopic}, :#{#audit.sourceTopicId}, :#{#audit.sourcePartition},
                :#{#audit.sourceOffset}, :#{#audit.attemptCount}
            )
            ON CONFLICT ON CONSTRAINT uk_audit_log_message_event DO NOTHING
            """, nativeQuery = true)
    int insertMessageIfAbsent(@Param("audit") AuditLog audit);
}
