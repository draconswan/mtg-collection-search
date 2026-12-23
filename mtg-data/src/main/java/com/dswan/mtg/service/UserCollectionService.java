package com.dswan.mtg.service;

import com.dswan.mtg.domain.cards.CollectionOverview;
import com.dswan.mtg.domain.cards.UserCardCollection;
import com.dswan.mtg.domain.cards.UserCardDeckAssignment;
import com.dswan.mtg.dto.UserCollectionSummaryProjection;
import com.dswan.mtg.entity.*;
import com.dswan.mtg.mapper.UserCardCollectionMapper;
import com.dswan.mtg.mapper.UserCardDeckAssignmentMapper;
import com.dswan.mtg.repository.*;
import com.dswan.mtg.repository.collection.UserCardCollectionRepository;
import com.dswan.mtg.repository.collection.UserCardDeckAssignmentRepository;
import com.dswan.mtg.repository.collection.UserCollectionQueriesRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class UserCollectionService {

    private final DeckCardRepository deckCardRepository;
    private final UserCardCollectionRepository collectionRepository;
    private final UserCardDeckAssignmentRepository deckAssignmentRepository;
    private final UserCollectionQueriesRepository userCollectionQueriesRepository;
    private final DataVersionRepository dataVersionRepository;

    public CollectionOverview getUserCollectionOverview(Long userId) {
        // 1. Load all collection entries for the user
        var collection = collectionRepository.findByUserEntityId(userId);

        if (collection.isEmpty()) {
            return new CollectionOverview(
                    0L, 0L, 0L, 0L, 0L,
                    Map.of(), 0L, 0L,
                    BigDecimal.ZERO,
                    LocalDateTime.now()
            );
        }

        // 2. Total cards owned
        long totalCards = collection.stream()
                .mapToLong(UserCardCollectionEntity::getQuantity)
                .sum();

        // 3. Rarity counts
        long numMythics = 0, numRares = 0, numUncommons = 0, numCommons = 0;

        for (var col : collection) {
            var card = col.getCard();
            if (card == null) {
                continue;
            }

            switch (card.getRarity().toLowerCase()) {
                case "mythic" -> numMythics += col.getQuantity();
                case "rare" -> numRares += col.getQuantity();
                case "uncommon" -> numUncommons += col.getQuantity();
                case "common" -> numCommons += col.getQuantity();
            }
        }

        // 4. Cards by color
        Map<String, Long> cardsByColor = new HashMap<>();
        for (var col : collection) {
            var card = col.getCard();
            if (card == null) {
                continue;
            }

            var color = card.getColor(); // e.g., "W", "U", "B", "R", "G", "C", "WU", etc.

            if (color != null && !color.isBlank()) {
                String formattedColor = Arrays.stream(color.split("")).map(c -> "{" + c + "}").collect(Collectors.joining());
                cardsByColor.merge(formattedColor, (long) col.getQuantity(), Long::sum);
            } else {
                cardsByColor.merge("{C}", (long) col.getQuantity(), Long::sum);
            }
        }

        Map<String, Long> sortedCardsByColor = cardsByColor.entrySet()
                .stream()
                .sorted(Map.Entry.comparingByValue(Comparator.reverseOrder()))
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        Map.Entry::getValue,
                        (oldValue, newValue) -> oldValue,
                        LinkedHashMap::new
                ));

        // 5. Number of sets represented
        long numSets = collection.stream()
                .map(col -> col.getCard().getSetCode())
                .filter(Objects::nonNull)
                .distinct()
                .count();

        // 6. Proxy count (deck-only)
        long numProxies = deckCardRepository.countProxiesByUser(userId);

        // 7. Approximate value (sum of price * quantity)
        BigDecimal approximateValue = BigDecimal.ZERO;

        for (UserCardCollectionEntity col : collection) {
            CardEntity card = col.getCard();
            if (card == null) {
                continue;
            }

            BigDecimal price = extractPrice(card.getPricesList());
            if (price != null) {
                approximateValue = approximateValue.add(price.multiply(BigDecimal.valueOf(col.getQuantity())));
            }
        }

        // 8. Last refresh from data_version
        List<DataVersionEntity> dataVersion = (List<DataVersionEntity>) dataVersionRepository.findAll();
        LocalDateTime lastRefresh;
        if (CollectionUtils.isEmpty(dataVersion)) {
            lastRefresh = LocalDateTime.now();
        } else {
            lastRefresh = dataVersion.getFirst().getLastRefresh();
        }

        return new CollectionOverview(
                totalCards,
                numMythics,
                numRares,
                numUncommons,
                numCommons,
                sortedCardsByColor,
                numProxies,
                numSets,
                approximateValue,
                lastRefresh
        );
    }

    public Page<UserCollectionSummaryProjection> getUserCollectionDetails(Long userId, int page, int size) {
        Page<UserCollectionSummaryProjection> summaryByUserId = userCollectionQueriesRepository.findSummaryByUserId(userId, PageRequest.of(page, size));
        return summaryByUserId;
    }

    @Transactional
    public UserCardCollection addOrUpdateCollection(UserEntity userEntity, CardEntity card, int quantity) {
        var existing = collectionRepository.findByUserEntityAndCard(userEntity, card);

        UserCardCollectionEntity entity;
        if (existing.isPresent()) {
            entity = existing.get();
            entity.setQuantity(entity.getQuantity() + quantity);
        } else {
            entity = new UserCardCollectionEntity();
            entity.setUserEntity(userEntity);
            entity.setCard(card);
            entity.setQuantity(quantity);
        }

        return UserCardCollectionMapper.toDomain(collectionRepository.save(entity));
    }

    @Transactional
    public UserCardDeckAssignment assignToDeck(UUID collectionId, UUID deckId, int quantity) {
        var col = collectionRepository.findById(collectionId)
                .orElseThrow(() -> new IllegalArgumentException("Collection entry not found"));

        int assigned = deckAssignmentRepository.findByUserCollectionId(collectionId)
                .stream()
                .mapToInt(UserCardDeckAssignmentEntity::getAssignedQuantity)
                .sum();

        if (assigned + quantity > col.getQuantity()) {
            throw new IllegalStateException("Cannot assign more copies than owned");
        }

        var assignment = new UserCardDeckAssignmentEntity();
        assignment.setUserCollectionId(collectionId);
        assignment.setDeckId(deckId);
        assignment.setAssignedQuantity(quantity);

        return UserCardDeckAssignmentMapper.toDomain(deckAssignmentRepository.save(assignment));
    }

    private BigDecimal extractPrice(String pricesJson) {
        if (pricesJson == null || pricesJson.isBlank()) {
            return BigDecimal.ZERO;
        }
        try {
            var mapper = new ObjectMapper();
            JsonNode node = mapper.readTree(pricesJson);
            String[] fields = {"usd", "usd_foil", "usd_etched"};
            for (String field : fields) {
                JsonNode value = node.get(field);
                if (value != null && !value.isNull()) {
                    try {
                        return new BigDecimal(value.asString());
                    } catch (NumberFormatException _) {
                        // malformed number → skip
                    }
                }
            }
        } catch (Exception _) {
            // malformed JSON → treat as zero
        }
        return BigDecimal.ZERO;
    }
}
