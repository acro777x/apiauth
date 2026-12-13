package com.chatapp.repository;

import com.chatapp.entity.PresenceStatus;
import com.chatapp.entity.UserPresence;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserPresenceRepository extends JpaRepository<UserPresence, Long> {

    Optional<UserPresence> findByUser_Id(Long userId);

    List<UserPresence> findAllByStatus(PresenceStatus status);
}
