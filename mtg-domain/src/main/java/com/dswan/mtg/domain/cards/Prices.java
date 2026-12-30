package com.dswan.mtg.domain.cards;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class Prices {
    private String usd;
    private String usd_foil;
    private String usd_etched;

    public BigDecimal getNormalPrice() {
        return parsePrice(usd);
    }

    public BigDecimal getFoilPrice() {
        return parsePrice(usd_foil);
    }

    public BigDecimal getEtchedPrice() {
        return parsePrice(usd_etched);
    }

    /**
     * Resolves the effective unit price for a card.
     * If only one finish price is available (normal, foil, or etched), that price is always returned.
     * Otherwise prefers foil -> etched -> normal when foil is true, and normal -> foil -> etched when false.
     */
    public BigDecimal resolvePrice(boolean foil) {
        BigDecimal normal = getNormalPrice();
        BigDecimal foilPrice = getFoilPrice();
        BigDecimal etched = getEtchedPrice();

        List<BigDecimal> available = Stream.of(normal, foilPrice, etched)
                .filter(Objects::nonNull)
                .toList();
        if (available.isEmpty()) {
            return null;
        }
        if (available.size() == 1) {
            return available.getFirst();
        }

        if (foil) {
            return firstNonNull(foilPrice, etched, normal);
        }
        return firstNonNull(normal, foilPrice, etched);
    }

    public String resolvePriceFormatted(boolean foil) {
        BigDecimal price = resolvePrice(foil);
        if (price == null) {
            return null;
        }
        return "$" + price.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static BigDecimal firstNonNull(BigDecimal... values) {
        for (BigDecimal value : values) {
            if (value != null) {
                return value;
            }
        }
        return null;
    }

    private static BigDecimal parsePrice(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return new BigDecimal(raw.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    @Override
    public String toString() {
        return "Normal: $" + usd + '\n' +
                "Foil: $" + usd_foil + '\n' +
                "Etched: $" + usd_etched;
    }
}
