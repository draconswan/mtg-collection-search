package com.dswan.mtg.controller;

import com.dswan.mtg.client.CollectionApiClient;
import com.dswan.mtg.client.DeckApiClient;
import com.dswan.mtg.domain.cards.DeckFormats;
import com.dswan.mtg.domain.entity.UserLandGroupReportDto;
import com.dswan.mtg.domain.entity.UserProxyReportDto;
import com.dswan.mtg.dto.DeckSummaryView;
import com.dswan.mtg.dto.MissingCardsPageResponse;
import com.dswan.mtg.dto.UserDetailsDto;
import com.dswan.mtg.util.DeckColorComparator;
import com.dswan.mtg.util.DeckTypeComparator;
import lombok.AllArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@Controller
@AllArgsConstructor
@RequestMapping("/user")
public class UserController {
    private final DeckApiClient deckApiClient;
    private final CollectionApiClient collectionApiClient;

    @GetMapping("/login")
    public String loginPage(Model model) {
        model.addAttribute("pageTitle", "Login");
        return "login";
    }

    @GetMapping("/register")
    public String registrationPage(Model model) {
        model.addAttribute("pageTitle", "Registration");
        return "register";
    }

    @GetMapping("/decks")
    public String decks(Model model) {
        List<DeckSummaryView> decks = deckApiClient.getDeckSummaries().stream()
                .map(d -> new DeckSummaryView(
                        d.id(),
                        d.name(),
                        d.type(),
                        d.zoneCounts(),
                        d.checkedCount(),
                        d.proxyCount(),
                        d.deckColors(),
                        d.computeBadgeClass(d)
                ))
                .sorted(new DeckColorComparator<>())
                .sorted(new DeckTypeComparator<>())
                .toList();
        model.addAttribute("decks", decks);
        model.addAttribute("pageTitle", "User Decks");
        model.addAttribute("deckCount", decks.size());
        model.addAttribute("deckFormats", DeckFormats.FORMATS);
        return "user/decks";
    }

    @GetMapping("/collection")
    public String collection(@AuthenticationPrincipal UserDetailsDto details, Model model) {
        var collectionOverview = collectionApiClient.getOverview();
        model.addAttribute("overview", collectionOverview);
        model.addAttribute("userId", details.getUser().getId());
        model.addAttribute("pageTitle", details.getUsername() + "'s Collection");
        model.addAttribute("deckFormats", DeckFormats.FORMATS);
        return "user/collection";
    }

    @GetMapping("/decks/land-audit")
    public String landAudit(Model model) {
        List<UserLandGroupReportDto> audit = deckApiClient.getLandAudit();
        model.addAttribute("landAudit", audit);
        model.addAttribute("pageTitle", "User Land Audit Report");
        return "decks/land-audit";
    }

    @GetMapping("/decks/proxy-audit")
    public String proxyAudit(Model model) {
        List<UserProxyReportDto> audit = deckApiClient.getProxyAudit();
        Long proxyCount = audit.stream().mapToLong(UserProxyReportDto::totalCount).sum();
        model.addAttribute("proxyAudit", audit);
        model.addAttribute("pageTitle", "User Proxy Audit Report");
        model.addAttribute("proxyCount", proxyCount);
        return "decks/proxy-audit";
    }

    @GetMapping("/decks/all-missing")
    public String allMissingCards(@RequestParam(required = false) List<String> type,
                                  @RequestParam(required = false) List<UUID> deckIds,
                                  @RequestParam(defaultValue = "0") Integer page,
                                  @RequestParam(defaultValue = "10") Integer numSets,
                                  Model model) {
        MissingCardsPageResponse response = deckApiClient.getMissingCards(type, deckIds, page, numSets);
        model.addAttribute("groupedBySet", response.groupedBySet());
        model.addAttribute("page", page);
        model.addAttribute("numSets", numSets);
        model.addAttribute("types", type);
        model.addAttribute("deckIds", deckIds);
        model.addAttribute("totalPages", response.totalPages());
        return "decks/all-missing-checklist";
    }
}
