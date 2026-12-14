package com.rarecandy.pokedraft.integration;

import com.rarecandy.pokedraft.config.ConfigManager;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

public final class DiscordWebhookService {

    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8))
            .build();

    private DiscordWebhookService() {
    }

    private static boolean canSend(boolean flag) {
        if (!ConfigManager.discordWebhookEnabled || !flag) {
            return false;
        }
        String url = ConfigManager.discordWebhookUrl;
        return url != null && (url.startsWith("https://") || url.startsWith("http://"));
    }

    public static void sendCountdownStarted(String cupName, int entryFee, int startingPot, int countdownSeconds) {
        if (!canSend(ConfigManager.discordAnnounceCountdown)) {
            return;
        }
        StringBuilder fields = new StringBuilder();
        fields.append(fieldJson("Cup", cupName, true)).append(",");
        fields.append(fieldJson("Entry Fee", ConfigManager.formatCurrency(entryFee), true)).append(",");
        fields.append(fieldJson("Starting Prize Pool", ConfigManager.formatCurrency(startingPot), true)).append(",");
        fields.append(fieldJson("Countdown", countdownSeconds + "s", true)).append(",");
        fields.append(fieldJson("Join In-Game", "`/pokedraft`", true));

        String json = buildWebhookJson(
                "PokeDraft Arena — Queue Open!",
                "Registration is now open for **" + cupName + "**! Type `/pokedraft` in-game to draft 6 Pokemon and compete.",
                fields.toString()
        );
        postAsync(json);
    }

    public static void sendTournamentFinished(
            String cupName,
            int totalParticipants,
            String champName,
            int champPayout,
            String secondName,
            int secondPayout,
            List<String> thirdNames,
            int thirdEachPayout,
            List<String> championSquadLines
    ) {
        if (!canSend(ConfigManager.discordAnnounceWinner)) {
            return;
        }
        List<String> fieldItems = new ArrayList<>();
        fieldItems.add(fieldJson("Cup", cupName, true));
        fieldItems.add(fieldJson("Participants", String.valueOf(totalParticipants), true));
        fieldItems.add(fieldJson("1st Place", champName + " (" + ConfigManager.formatCurrency(champPayout) + ")", true));
        if (secondName != null && !secondName.isEmpty()) {
            fieldItems.add(fieldJson("2nd Place", secondName + " (" + ConfigManager.formatCurrency(secondPayout) + ")", true));
        }
        if (thirdNames != null && !thirdNames.isEmpty() && thirdEachPayout > 0) {
            fieldItems.add(fieldJson("3rd Place", String.join(", ", thirdNames) + " (" + ConfigManager.formatCurrency(thirdEachPayout) + " each)", true));
        }
        if (championSquadLines != null && !championSquadLines.isEmpty()) {
            fieldItems.add(fieldJson("Champion Squad", String.join("\n", championSquadLines), false));
        }

        String json = buildWebhookJson(
                cupName + " Champion: " + champName,
                "**" + champName + "** conquered the **" + cupName + "** PokeDraft Arena!",
                String.join(",", fieldItems)
        );
        postAsync(json);
    }

    private static String buildWebhookJson(String title, String description, String fieldsJson) {
        String serverFooter = ConfigManager.discordServerName != null && !ConfigManager.discordServerName.isBlank()
                ? ConfigManager.discordServerName
                : "PokeDraft Arena";
        return "{"
                + "\"username\":\"" + escapeJson(serverFooter) + "\","
                + "\"embeds\":[{"
                + "\"title\":\"" + escapeJson(title) + "\","
                + "\"description\":\"" + escapeJson(description) + "\","
                + "\"color\":" + ConfigManager.discordEmbedColor + ","
                + "\"fields\":[" + fieldsJson + "],"
                + "\"footer\":{\"text\":\"" + escapeJson(serverFooter) + "\"},"
                + "\"timestamp\":\"" + escapeJson(Instant.now().toString()) + "\""
                + "}]"
                + "}";
    }

    private static String fieldJson(String name, String value, boolean inline) {
        return "{\"name\":\"" + escapeJson(name) + "\",\"value\":\"" + escapeJson(value) + "\",\"inline\":" + inline + "}";
    }

    private static void postAsync(String payload) {
        String url = ConfigManager.discordWebhookUrl;
        if (url == null || url.isBlank()) {
            return;
        }
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url.trim()))
                    .timeout(Duration.ofSeconds(8))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload))
                    .build();

            HTTP_CLIENT.sendAsync(request, HttpResponse.BodyHandlers.discarding())
                    .whenComplete((response, error) -> {
                        if (error != null) {
                            System.err.println("[PokeDraft] Discord webhook failed: " + error.getMessage());
                        } else if (response != null && (response.statusCode() < 200 || response.statusCode() >= 300)) {
                            System.err.println("[PokeDraft] Discord webhook returned HTTP " + response.statusCode());
                        }
                    });
        } catch (Exception e) {
            System.err.println("[PokeDraft] Invalid Discord webhook configuration: " + e.getMessage());
        }
    }

    private static String escapeJson(String input) {
        if (input == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(input.length() + 16);
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }
}
