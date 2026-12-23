package com.dswan.mtg.service;

import com.dswan.mtg.domain.cards.Card;
import com.dswan.mtg.entity.CardEntity;
import com.dswan.mtg.mapper.CardMapper;
import com.dswan.mtg.repository.CardRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CardService {
    public static final List<String> SET_TYPE_FILTER = List.of("memorabilia");

    private final CardRepository cardRepository;

    public List<Card> findCards(String cardName) {
        List<CardEntity> allPrintingsForCardName = cardRepository.findAllPrintingsByPartialName(cardName);
        allPrintingsForCardName = allPrintingsForCardName.stream()
                .filter(cardEntity -> !SET_TYPE_FILTER.contains(cardEntity.getSetType()))
                .toList();
        return allPrintingsForCardName.stream()
                .collect(Collectors.toMap(
                        cardEntity -> cardEntity.getName().toLowerCase(),
                        cardEntity -> cardEntity,
                        (existing, replacement) -> existing,
                        LinkedHashMap::new
                ))
                .values()
                .stream()
                .map(CardMapper::toDomain)
                .toList();
    }
}
