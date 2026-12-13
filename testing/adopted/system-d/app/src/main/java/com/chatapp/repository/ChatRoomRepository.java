package com.chatapp.repository;

import com.chatapp.entity.ChatRoom;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ChatRoomRepository extends JpaRepository<ChatRoom, Long> {

    /**
     * Finds the existing DIRECT room between exactly these two users, if any. DIRECT
     * rooms are never extensible beyond their original two members (see
     * {@code RoomServiceImpl#addParticipant}), so a join on both memberships is
     * sufficient to identify it uniquely -- no separate "exactly 2 members" count is
     * needed.
     */
    @Query("select r from ChatRoom r " +
            "join RoomMembership m1 on m1.room = r and m1.user.id = :userAId " +
            "join RoomMembership m2 on m2.room = r and m2.user.id = :userBId " +
            "where r.type = com.chatapp.entity.ChatRoomType.DIRECT")
    Optional<ChatRoom> findDirectRoomBetween(@Param("userAId") Long userAId, @Param("userBId") Long userBId);
}
