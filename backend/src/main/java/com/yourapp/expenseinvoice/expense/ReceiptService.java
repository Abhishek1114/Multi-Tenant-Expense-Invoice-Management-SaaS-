package com.yourapp.expenseinvoice.expense;

import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.yourapp.expenseinvoice.common.exception.BusinessRuleException;
import com.yourapp.expenseinvoice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.UUID;

/** Validates (size, declared type, real file signature) and stores receipts under tenant/expense scoped keys. */
@Service
@Slf4j
@RequiredArgsConstructor
public class ReceiptService {

    public record Stored(String key, String filename, String contentType, long size) {}

    private final ReceiptStorage storage;
    private final ExpenseProperties props;

    public Stored store(UUID expenseId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessRuleException("Receipt file is empty");
        }
        if (file.getSize() > props.getMaxReceiptSize().toBytes()) {
            throw new BusinessRuleException("Receipt exceeds the maximum size of " + props.getMaxReceiptSize().toMegabytes() + " MB");
        }
        String detected = detectType(file);
        String declared = file.getContentType();
        if (declared == null || !declared.equalsIgnoreCase(detected)) {
            throw new BusinessRuleException("Receipt must be a PDF, PNG or JPEG file (content does not match the declared type)");
        }
        String key = TenantContext.require() + "/" + expenseId + "/" + UUID.randomUUID() + extension(detected);
        try (InputStream in = file.getInputStream()) {
            storage.store(key, in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        onRollback(key); // do not leave an orphan file if the database change fails
        return new Stored(key, sanitize(file.getOriginalFilename()), detected, file.getSize());
    }

    public Resource load(String key) {
        return storage.load(key);
    }

    /** Inside a transaction the file is removed only after commit, so a rollback keeps it. */
    public void delete(String key) {
        if (key == null) {
            return;
        }
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            storage.delete(key);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                deleteQuietly(key);
            }
        });
    }

    private void onRollback(String key) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    deleteQuietly(key);
                }
            }
        });
    }

    private void deleteQuietly(String key) {
        try {
            storage.delete(key);
        } catch (RuntimeException e) {
            log.warn("Could not delete receipt file {}", key, e);
        }
    }

    /** Real type from the first bytes, so a renamed .exe sent with a PDF content type is rejected. */
    static String detectType(MultipartFile f) {
        byte[] h = new byte[8];
        int n;
        try (InputStream in = f.getInputStream()) {
            n = in.readNBytes(h, 0, h.length);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        if (n >= 4 && h[0] == '%' && h[1] == 'P' && h[2] == 'D' && h[3] == 'F') return "application/pdf";
        if (n >= 8 && (h[0] & 0xFF) == 0x89 && h[1] == 'P' && h[2] == 'N' && h[3] == 'G') return "image/png";
        if (n >= 3 && (h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8 && (h[2] & 0xFF) == 0xFF) return "image/jpeg";
        throw new BusinessRuleException("Receipt must be a PDF, PNG or JPEG file");
    }

    private static String extension(String type) {
        return switch (type) {
            case "application/pdf" -> ".pdf";
            case "image/png" -> ".png";
            default -> ".jpg";
        };
    }

    /** Display name only (never used as a path): strip directories and control characters, cap length. */
    static String sanitize(String name) {
        if (name == null || name.isBlank()) return "receipt";
        String base = name.replace('\\', '/');
        base = base.substring(base.lastIndexOf('/') + 1).replaceAll("\\p{Cntrl}", "").trim();
        if (base.isEmpty()) base = "receipt";
        return base.length() > 120 ? base.substring(base.length() - 120) : base;
    }
}
