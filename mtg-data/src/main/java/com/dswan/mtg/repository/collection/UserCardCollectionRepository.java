package com.dswan.mtg.repository.collection;

import com.dswan.mtg.entity.CardEntity;
import com.dswan.mtg.entity.UserEntity;
import com.dswan.mtg.entity.UserCardCollectionEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserCardCollectionRepository extends JpaRepository<UserCardCollectionEntity, UUID> {

    List<UserCardCollectionEntity> findByUserEntityId(Long userId);

    Optional<UserCardCollectionEntity> findByUserEntityAndCard(UserEntity userEntity, CardEntity card);

    boolean existsByUserEntityIdAndCardId(
            Long userId,
            UUID cardId
    );
}
