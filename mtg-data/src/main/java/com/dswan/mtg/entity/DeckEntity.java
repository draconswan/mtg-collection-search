package com.dswan.mtg.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "user_decks")
public class DeckEntity {

    @Id
    @GeneratedValue
    @Column(columnDefinition = "UUID")
    private UUID id;

    @Column(name = "deckname", nullable = false)
    private String deckName;

    @Column(name = "decktype", nullable = false)
    private String deckType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity userEntity;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "last_updated", nullable = false)
    private OffsetDateTime lastUpdated;

    @Column(name = "colors", nullable = false)
    private String colors;

    @OneToMany(
            mappedBy = "deckEntity",
            cascade = CascadeType.ALL,
            orphanRemoval = true
    )
    private List<DeckCardEntity> cards = new ArrayList<>();
}