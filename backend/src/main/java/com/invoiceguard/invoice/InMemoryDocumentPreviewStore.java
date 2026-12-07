package com.invoiceguard.invoice;

import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Bounded transient in-memory preview cache for uploaded documents during the active server lifecycle.
 * Intentionally avoids writing files to ephemeral container disks and does not claim permanent storage.
 */
@Component
public class InMemoryDocumentPreviewStore {

    private static final int MAX_ENTRIES = 25;

    public record StoredDocument(byte[] bytes, String contentType, String filename) {}

    private final Map<UUID, StoredDocument> cache = Collections.synchronizedMap(
            new LinkedHashMap<>(MAX_ENTRIES + 1, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<UUID, StoredDocument> eldest) {
                    return size() > MAX_ENTRIES;
                }
            }
    );

    public void put(UUID invoiceId, byte[] bytes, String contentType, String filename) {
        if (invoiceId == null || bytes == null) {
            return;
        }
        cache.put(invoiceId, new StoredDocument(bytes, contentType, filename));
    }

    public Optional<StoredDocument> get(UUID invoiceId) {
        return Optional.ofNullable(cache.get(invoiceId));
    }

    public boolean contains(UUID invoiceId) {
        return cache.containsKey(invoiceId);
    }
}
