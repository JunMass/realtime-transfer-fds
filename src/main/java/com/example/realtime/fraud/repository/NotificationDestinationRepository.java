package com.example.realtime.fraud.repository;

import com.example.realtime.fraud.domain.NotificationDestination;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.Optional;

public interface NotificationDestinationRepository extends JpaRepository<NotificationDestination, String> {
    @Query(value = "SELECT * FROM notification_destination WHERE destination_key = 'SLACK' FOR UPDATE", nativeQuery = true)
    Optional<NotificationDestination> lockSlack();
}
