package com.dswan.mtg.service;

import com.dswan.mtg.entity.CardEntity;
import lombok.extern.slf4j.Slf4j;
import org.postgresql.PGConnection;
import org.postgresql.copy.CopyIn;
import org.postgresql.copy.CopyManager;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.Date;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.IntConsumer;

@Service
@Slf4j
public class CardBatchService {

    private static final String COLUMNS = """
            id, oracle_id, name, flavor_name, printed_name, scryfall_uri,
            images, lang, released_at, type_line, color, mana_cost,
            set_code, set_name, set_type, rarity, collector_number,
            games_list, prices_list, legalities, layout
            """;

    private static final String UPSERT_SET_AND_WHERE = """
            ON CONFLICT (id) DO UPDATE SET
                oracle_id = EXCLUDED.oracle_id,
                name = EXCLUDED.name,
                flavor_name = EXCLUDED.flavor_name,
                printed_name = EXCLUDED.printed_name,
                scryfall_uri = EXCLUDED.scryfall_uri,
                images = EXCLUDED.images,
                lang = EXCLUDED.lang,
                released_at = EXCLUDED.released_at,
                type_line = EXCLUDED.type_line,
                color = EXCLUDED.color,
                mana_cost = EXCLUDED.mana_cost,
                set_code = EXCLUDED.set_code,
                set_name = EXCLUDED.set_name,
                set_type = EXCLUDED.set_type,
                rarity = EXCLUDED.rarity,
                collector_number = EXCLUDED.collector_number,
                games_list = EXCLUDED.games_list,
                prices_list = EXCLUDED.prices_list,
                legalities = EXCLUDED.legalities,
                layout = EXCLUDED.layout
            WHERE (
                card.oracle_id, card.name, card.flavor_name, card.printed_name,
                card.scryfall_uri, card.images, card.lang, card.released_at,
                card.type_line, card.color, card.mana_cost, card.set_code,
                card.set_name, card.set_type, card.rarity, card.collector_number,
                card.games_list, card.prices_list, card.legalities, card.layout
            ) IS DISTINCT FROM (
                EXCLUDED.oracle_id, EXCLUDED.name, EXCLUDED.flavor_name, EXCLUDED.printed_name,
                EXCLUDED.scryfall_uri, EXCLUDED.images, EXCLUDED.lang, EXCLUDED.released_at,
                EXCLUDED.type_line, EXCLUDED.color, EXCLUDED.mana_cost, EXCLUDED.set_code,
                EXCLUDED.set_name, EXCLUDED.set_type, EXCLUDED.rarity, EXCLUDED.collector_number,
                EXCLUDED.games_list, EXCLUDED.prices_list, EXCLUDED.legalities, EXCLUDED.layout
            )
            """;

    private static final String BATCH_UPSERT_SQL =
            "INSERT INTO card (" + COLUMNS + ") VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) "
                    + UPSERT_SET_AND_WHERE;

    private static final String CREATE_STAGING_SQL =
            "CREATE TEMP TABLE card_staging (LIKE card INCLUDING DEFAULTS) ON COMMIT DROP";

    private static final String COPY_STAGING_SQL =
            "COPY card_staging (" + COLUMNS + ") FROM STDIN (FORMAT text)";

    private static final String MERGE_STAGING_SQL =
            "INSERT INTO card (" + COLUMNS + ") "
                    + "SELECT DISTINCT ON (id) " + COLUMNS + " FROM card_staging ORDER BY id "
                    + UPSERT_SET_AND_WHERE;

    public record BulkUpsertResult(int stagedCount, int changedCount) {}

    private final DataSource dataSource;
    private final JdbcTemplate jdbcTemplate;

    public CardBatchService(DataSource dataSource, JdbcTemplate jdbcTemplate) {
        this.dataSource = dataSource;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void saveBatch(List<CardEntity> batch) {
        if (batch == null || batch.isEmpty()) {
            return;
        }
        jdbcTemplate.batchUpdate(BATCH_UPSERT_SQL, batch, batch.size(), (ps, card) -> {
            ps.setObject(1, card.getId());
            ps.setString(2, card.getOracleId());
            ps.setString(3, card.getName());
            ps.setString(4, card.getFlavorName());
            ps.setString(5, card.getPrintedName());
            ps.setString(6, card.getScryfallUri());
            ps.setString(7, card.getImages());
            ps.setString(8, card.getLang());
            if (card.getReleasedAt() != null) {
                ps.setDate(9, Date.valueOf(card.getReleasedAt()));
            } else {
                ps.setNull(9, Types.DATE);
            }
            ps.setString(10, card.getTypeLine());
            ps.setString(11, card.getColor() == null ? "" : card.getColor());
            ps.setString(12, card.getManaCost());
            ps.setString(13, card.getSetCode());
            ps.setString(14, card.getSetName());
            ps.setString(15, card.getSetType());
            ps.setString(16, card.getRarity());
            ps.setString(17, card.getCollectorNumber());
            ps.setString(18, card.getGamesList());
            ps.setString(19, card.getPricesList());
            ps.setString(20, card.getLegalities());
            ps.setString(21, card.getLayout());
        });
    }

    /**
     * Streams card batches from a bounded queue into a PostgreSQL temporary staging table via COPY,
     * then performs a single INSERT ... ON CONFLICT DO UPDATE skipping unchanged rows.
     * Falls back to JDBC batched upserts if the underlying connection is not PostgreSQL.
     */
    public BulkUpsertResult bulkCopyUpsert(BlockingQueue<List<CardEntity>> queue,
                                           List<CardEntity> poisonPill,
                                           AtomicReference<Throwable> producerError,
                                           IntConsumer onProgress,
                                           Runnable onMergeStart) throws Exception {
        try (Connection conn = dataSource.getConnection()) {
            if (!conn.isWrapperFor(PGConnection.class)) {
                log.info("Connection is not PostgreSQL; falling back to JDBC batched upsert.");
                return fallbackBatchUpsert(queue, poisonPill, producerError, onProgress);
            }

            boolean previousAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);
            CopyIn copyIn = null;
            boolean copyFinished = false;
            int stagedCount = 0;

            try {
                try (Statement stmt = conn.createStatement()) {
                    stmt.execute("DROP TABLE IF EXISTS card_staging");
                    stmt.execute(CREATE_STAGING_SQL);
                }

                CopyManager copyManager = conn.unwrap(PGConnection.class).getCopyAPI();
                copyIn = copyManager.copyIn(COPY_STAGING_SQL);
                StringBuilder buffer = new StringBuilder(256 * 1024);

                while (true) {
                    List<CardEntity> batch = queue.take();
                    if (batch == poisonPill) {
                        break;
                    }
                    checkProducerError(producerError);
                    if (batch.isEmpty()) {
                        continue;
                    }

                    buffer.setLength(0);
                    for (CardEntity card : batch) {
                        appendCopyLine(buffer, card);
                    }
                    byte[] bytes = buffer.toString().getBytes(StandardCharsets.UTF_8);
                    copyIn.writeToCopy(bytes, 0, bytes.length);

                    stagedCount += batch.size();
                    if (onProgress != null) {
                        onProgress.accept(stagedCount);
                    }
                }

                checkProducerError(producerError);
                long copiedRows = copyIn.endCopy();
                copyFinished = true;
                log.info("Staged {} card rows via PostgreSQL COPY.", copiedRows);

                if (onMergeStart != null) {
                    onMergeStart.run();
                }

                int changedRows;
                try (Statement stmt = conn.createStatement()) {
                    changedRows = stmt.executeUpdate(MERGE_STAGING_SQL);
                }

                conn.commit();
                log.info("Merged staged cards into card table. Rows inserted/updated: {} of {}", changedRows, stagedCount);
                return new BulkUpsertResult(stagedCount, changedRows);
            } catch (Exception e) {
                if (copyIn != null && !copyFinished) {
                    try {
                        copyIn.cancelCopy();
                    } catch (SQLException cancelEx) {
                        log.warn("Failed to cancel active COPY operation", cancelEx);
                    }
                }
                try {
                    conn.rollback();
                } catch (SQLException rollbackEx) {
                    log.warn("Failed to rollback bulk card upsert transaction", rollbackEx);
                }
                throw e;
            } finally {
                try {
                    conn.setAutoCommit(previousAutoCommit);
                } catch (SQLException autoCommitEx) {
                    log.warn("Failed to restore autoCommit state", autoCommitEx);
                }
            }
        }
    }

    private BulkUpsertResult fallbackBatchUpsert(BlockingQueue<List<CardEntity>> queue,
                                                 List<CardEntity> poisonPill,
                                                 AtomicReference<Throwable> producerError,
                                                 IntConsumer onProgress) throws Exception {
        int processed = 0;
        while (true) {
            List<CardEntity> batch = queue.take();
            if (batch == poisonPill) {
                break;
            }
            checkProducerError(producerError);
            if (!batch.isEmpty()) {
                saveBatch(batch);
                processed += batch.size();
                if (onProgress != null) {
                    onProgress.accept(processed);
                }
            }
        }
        checkProducerError(producerError);
        return new BulkUpsertResult(processed, processed);
    }

    private static void checkProducerError(AtomicReference<Throwable> producerError) throws Exception {
        Throwable error = producerError.get();
        if (error == null) {
            return;
        }
        if (error instanceof Exception ex) {
            throw ex;
        }
        throw new RuntimeException("Bulk card parser failed", error);
    }

    static void appendCopyLine(StringBuilder sb, CardEntity card) {
        appendCopyField(sb, card.getId() != null ? card.getId().toString() : null);
        sb.append('\t');
        appendCopyField(sb, card.getOracleId());
        sb.append('\t');
        appendCopyField(sb, card.getName());
        sb.append('\t');
        appendCopyField(sb, card.getFlavorName());
        sb.append('\t');
        appendCopyField(sb, card.getPrintedName());
        sb.append('\t');
        appendCopyField(sb, card.getScryfallUri());
        sb.append('\t');
        appendCopyField(sb, card.getImages());
        sb.append('\t');
        appendCopyField(sb, card.getLang());
        sb.append('\t');
        appendCopyField(sb, card.getReleasedAt() != null ? card.getReleasedAt().toString() : null);
        sb.append('\t');
        appendCopyField(sb, card.getTypeLine());
        sb.append('\t');
        appendCopyField(sb, card.getColor() == null ? "" : card.getColor());
        sb.append('\t');
        appendCopyField(sb, card.getManaCost());
        sb.append('\t');
        appendCopyField(sb, card.getSetCode());
        sb.append('\t');
        appendCopyField(sb, card.getSetName());
        sb.append('\t');
        appendCopyField(sb, card.getSetType());
        sb.append('\t');
        appendCopyField(sb, card.getRarity());
        sb.append('\t');
        appendCopyField(sb, card.getCollectorNumber());
        sb.append('\t');
        appendCopyField(sb, card.getGamesList());
        sb.append('\t');
        appendCopyField(sb, card.getPricesList());
        sb.append('\t');
        appendCopyField(sb, card.getLegalities());
        sb.append('\t');
        appendCopyField(sb, card.getLayout());
        sb.append('\n');
    }

    static void appendCopyField(StringBuilder sb, String value) {
        if (value == null) {
            sb.append("\\N");
            return;
        }
        int len = value.length();
        for (int i = 0; i < len; i++) {
            char c = value.charAt(i);
            switch (c) {
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                case '\0' -> {
                    // PostgreSQL text columns do not allow NUL bytes
                }
                default -> sb.append(c);
            }
        }
    }
}
