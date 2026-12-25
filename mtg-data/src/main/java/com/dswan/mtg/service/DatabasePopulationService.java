package com.dswan.mtg.service;

import com.dswan.mtg.client.ScryfallBulkDataWebClientService;
import com.dswan.mtg.config.MTGProperties;
import com.dswan.mtg.domain.cards.Card;
import com.dswan.mtg.dto.BulkDataItem;
import com.dswan.mtg.dto.BulkDataResponse;
import com.dswan.mtg.dto.StatusMessage;
import com.dswan.mtg.dto.UpdateResult;
import com.dswan.mtg.entity.CardEntity;
import com.dswan.mtg.entity.DataVersionEntity;
import com.dswan.mtg.mapper.CardMapper;
import com.dswan.mtg.repository.DataVersionRepository;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectReader;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import java.util.zip.GZIPInputStream;

@Service
@Slf4j
public class DatabasePopulationService {
    private static final String ALL_CARDS = "All Cards";
    private static final File BULK_FILE = new File("data/scryfall-all-cards.jsonl.gz");
    private static final int IO_BUFFER_SIZE = 65536;
    private static final int BATCH_SIZE = 1000;
    private static final int QUEUE_CAPACITY = 8;

    private final ScryfallBulkDataWebClientService scryfallBulkDataWebClientService;
    private final DataVersionRepository dataVersionRepository;
    private final CardBatchService cardBatchService;
    private final ObjectMapper objectMapper;
    private final MTGProperties mtgProperties;
    private final SimpMessagingTemplate messagingTemplate;

    public DatabasePopulationService(ScryfallBulkDataWebClientService scryfallBulkDataWebClientService,
                                     DataVersionRepository dataVersionRepository,
                                     CardBatchService cardBatchService,
                                     @Qualifier("jsonObjectMapper") ObjectMapper objectMapper,
                                     MTGProperties mtgProperties,
                                     SimpMessagingTemplate messagingTemplate) {
        this.scryfallBulkDataWebClientService = scryfallBulkDataWebClientService;
        this.dataVersionRepository = dataVersionRepository;
        this.cardBatchService = cardBatchService;
        this.objectMapper = objectMapper;
        this.mtgProperties = mtgProperties;
        this.messagingTemplate = messagingTemplate;
    }

    public UpdateResult checkAndUpdateDatabase(boolean forceUpdate) {
        int count = 0;
        boolean success = false;

        try {
            List<DataVersionEntity> all = (List<DataVersionEntity>) dataVersionRepository.findAll();
            log.info("Last Database Update: {}", all);
            LocalDateTime dataNeedsRefresh = LocalDateTime.now().minusDays(1);

            DataVersionEntity version = CollectionUtils.isEmpty(all) ? new DataVersionEntity() : all.getFirst();
            if (version.getId() == null) {
                version.setId(UUID.randomUUID().toString());
            }
            if (forceUpdate || version.getLastRefresh() == null || version.getLastRefresh().isBefore(dataNeedsRefresh)) {
                ObjectReader cardReader = objectMapper.readerFor(Card.class);
                BulkDataResponse bulkDataResponse = scryfallBulkDataWebClientService.getBulkDataURLs();
                log.info("Bulk Data info: {}", bulkDataResponse);

                for (BulkDataItem dataItem : bulkDataResponse.getData()) {
                    if (ALL_CARDS.equals(dataItem.getName())) {
                        log.info("Found all cards data item: {}", dataItem);

                        boolean shouldDownload = !BULK_FILE.exists();
                        if (!shouldDownload) {
                            Instant fileUpdated = Instant.ofEpochMilli(BULK_FILE.lastModified());
                            Instant scryfallUpdated = dataItem.getUpdatedAt();
                            if (fileUpdated.isBefore(scryfallUpdated)) {
                                shouldDownload = true;
                                log.info("Local file is older than Scryfall data. Updating... [Local: {}, Scryfall: {}]",
                                        fileUpdated, scryfallUpdated);
                            } else {
                                log.info("Local file is up-to-date. Using cached copy. [Local: {}, Scryfall: {}]",
                                        fileUpdated, scryfallUpdated);
                            }
                        }

                        if (shouldDownload) {
                            log.info("Downloading Scryfall All Cards data...");
                            BULK_FILE.getParentFile().mkdirs();
                            messagingTemplate.convertAndSend("/topic/refresh-status", new StatusMessage("Downloading Scryfall datafile"));
                            downloadWithRetry(new URL(dataItem.getDownloadUri()), BULK_FILE, 3);
                            BULK_FILE.setLastModified(dataItem.getUpdatedAt().toEpochMilli());
                            messagingTemplate.convertAndSend("/topic/refresh-status", new StatusMessage("File downloaded"));
                        }

                        long startNanos = System.nanoTime();
                        CardBatchService.BulkUpsertResult upsertResult = ingestBulkFile(cardReader);
                        count = upsertResult.stagedCount();
                        long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000;

                        log.info("Finished processing {} cards total ({} inserted/updated) in {} ms.", count, upsertResult.changedCount(), elapsedMs);
                        version.setLastRefresh(LocalDateTime.now());
                        dataVersionRepository.save(version);
                        success = true;
                    }
                }
            } else {
                log.info("No update needed. Skipping refresh.");
                success = true;
            }
        } catch (Exception e) {
            log.error("Error during database update", e);
            return new UpdateResult(false, count, e.getMessage());
        }
        log.info("Database update completed. Success: {}, Cards processed: {}", success, count);
        return new UpdateResult(success, count, null);
    }

    private CardBatchService.BulkUpsertResult ingestBulkFile(ObjectReader cardReader) throws Exception {
        Set<String> allowedLanguages = mtgProperties.ingest().languages().stream()
                .map(String::toLowerCase)
                .collect(Collectors.toSet());
        String[] langTokens = allowedLanguages.stream()
                .map(lang -> "\"lang\":\"" + lang + "\"")
                .toArray(String[]::new);

        BlockingQueue<List<CardEntity>> queue = new ArrayBlockingQueue<>(QUEUE_CAPACITY);
        List<CardEntity> poisonPill = new ArrayList<>(0);
        AtomicReference<Throwable> producerError = new AtomicReference<>();

        Thread producer = Thread.ofPlatform()
                .name("card-bulk-parser")
                .start(() -> parseBulkFileToQueue(cardReader, allowedLanguages, langTokens, queue, poisonPill, producerError));

        try {
            return cardBatchService.bulkCopyUpsert(queue, poisonPill, producerError,
                    processed -> {
                        messagingTemplate.convertAndSend("/topic/refresh-status", new StatusMessage("Processing cards", processed));
                        log.info("Processed {} cards...", processed);
                    },
                    () -> messagingTemplate.convertAndSend("/topic/refresh-status", new StatusMessage("Merging cards into database"))
            );
        } finally {
            if (producer.isAlive()) {
                producer.interrupt();
            }
            try {
                producer.join(5000);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private void parseBulkFileToQueue(ObjectReader cardReader,
                                      Set<String> allowedLanguages,
                                      String[] langTokens,
                                      BlockingQueue<List<CardEntity>> queue,
                                      List<CardEntity> poisonPill,
                                      AtomicReference<Throwable> producerError) {
        try (InputStream fileStream = new BufferedInputStream(Files.newInputStream(BULK_FILE.toPath()), IO_BUFFER_SIZE);
             InputStream gzipStream = new GZIPInputStream(fileStream, IO_BUFFER_SIZE);
             BufferedReader reader = new BufferedReader(new InputStreamReader(gzipStream, StandardCharsets.UTF_8), IO_BUFFER_SIZE)) {

            List<CardEntity> batch = new ArrayList<>(BATCH_SIZE);
            String line;

            while ((line = reader.readLine()) != null) {
                if (Thread.currentThread().isInterrupted()) {
                    return;
                }
                if (!matchesLanguageToken(line, langTokens)) {
                    continue;
                }
                Card card = cardReader.readValue(line);
                if (card.getLang() == null || !allowedLanguages.contains(card.getLang().toLowerCase())) {
                    continue;
                }
                batch.add(CardMapper.toEntity(card));

                if (batch.size() >= BATCH_SIZE) {
                    queue.put(batch);
                    batch = new ArrayList<>(BATCH_SIZE);
                }
            }

            if (!batch.isEmpty()) {
                queue.put(batch);
            }
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        } catch (Throwable t) {
            producerError.compareAndSet(null, t);
        } finally {
            try {
                queue.put(poisonPill);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
            }
        }
    }

    static boolean matchesLanguageToken(String line, String[] langTokens) {
        for (String token : langTokens) {
            if (line.contains(token)) {
                return true;
            }
        }
        // Fallback for non-compact JSON (e.g. "lang": "en") so we never silently drop valid cards
        return line.contains("\"lang\": ");
    }

    private void downloadWithRetry(URL url, File target, int maxRetries) throws Exception {
        int attempt = 0;
        while (true) {
            try (InputStream in = url.openStream()) {
                Files.copy(in, target.toPath(), StandardCopyOption.REPLACE_EXISTING);
                log.info("Downloaded bulk file successfully to {}", target.getAbsolutePath());
                return;
            } catch (Exception e) {
                attempt++;
                if (attempt >= maxRetries) {
                    log.error("Failed to download bulk file after {} attempts", attempt, e);
                    throw e;
                }
                long backoff = 10000L * attempt;
                log.warn("Download failed (attempt {}/{}). Retrying in {} ms...", attempt, maxRetries, backoff, e);
                Thread.sleep(backoff);
            }
        }
    }
}
