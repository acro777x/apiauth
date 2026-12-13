package com.chatapp.repository;

import com.chatapp.entity.ChatRoom;
import com.chatapp.entity.RoomMembership;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface RoomMembershipRepository extends JpaRepository<RoomMembership, Long> {

    boolean existsByRoom_IdAndUser_Id(Long roomId, Long userId);

    long countByRoom_Id(Long roomId);

    List<RoomMembership> findByRoom_Id(Long roomId);

    @Query("select rm.room from RoomMembership rm where rm.user.id = :userId order by rm.room.createdAt desc")
    Page<ChatRoom> findRoomsForUser(@Param("userId") Long userId, Pageable pageable);
}
