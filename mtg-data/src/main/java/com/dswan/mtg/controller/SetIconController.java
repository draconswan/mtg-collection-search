package com.dswan.mtg.controller;

import com.dswan.mtg.repository.SetRepository;
import lombok.AllArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

@RestController
@AllArgsConstructor
public class SetIconController {

    private final SetRepository setRepository;

    @Cacheable("setIcon")
    @GetMapping(value = "/set-icon/{code}.svg", produces = "image/svg+xml")
    public ResponseEntity<String> getIcon(@PathVariable String code,
                                          @RequestParam(required = false, defaultValue = "") String rarity) {
        return setRepository.findById(code)
                .map(set -> {
                    String iconSvg = set.getIconSvg();
                    String color = switch (rarity) {
                        case "common" -> "#1a1718";
                        case "uncommon" -> "#707883";
                        case "rare" -> "#a58e4a";
                        case "mythic" -> "#bf4427";
                        default -> "#1a1718";
                    };
                    Pattern fillPattern = Pattern.compile("\\bfill\\s*=\\s*(['\"])[^'\"]*\\1");
                    Matcher matcher = fillPattern.matcher(iconSvg);
                    String coloredIcon;
                    if (matcher.find()) {
                        coloredIcon = matcher.replaceAll("fill=\"" + color + "\"");
                    } else {
                        coloredIcon = iconSvg.replace(
                                "<svg ",
                                "<svg fill=\"" + color + "\" "
                        );
                    }
                    return ResponseEntity.ok()
                            .header("Content-Security-Policy", "sandbox")
                            .header("X-Content-Type-Options", "nosniff")
                            .body(coloredIcon);
                })
                .orElse(ResponseEntity.notFound().build());
    }
}