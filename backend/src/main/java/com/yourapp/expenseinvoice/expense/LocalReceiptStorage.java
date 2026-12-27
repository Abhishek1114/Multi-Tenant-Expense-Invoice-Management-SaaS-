package com.yourapp.expenseinvoice.expense;

import com.yourapp.expenseinvoice.common.exception.ResourceNotFoundException;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Local-disk implementation. A MinIO/S3 implementation can replace it behind the same interface. */
@Component
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(
        name = "RECEIPT_STORAGE", havingValue = "local", matchIfMissing = true)
public class LocalReceiptStorage implements ReceiptStorage {

    private final Path root;

    public LocalReceiptStorage(ExpenseProperties props) {
        this.root = props.getReceiptsDir().toAbsolutePath().normalize();
    }

    @Override
    public void store(String key, InputStream in) throws IOException {
        Path target = resolve(key);
        Files.createDirectories(target.getParent());
        Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
    }

    @Override
    public Resource load(String key) {
        Path p = resolve(key);
        if (!Files.isRegularFile(p)) {
            throw new ResourceNotFoundException("Receipt", key);
        }
        return new FileSystemResource(p);
    }

    @Override
    public void delete(String key) {
        try {
            Files.deleteIfExists(resolve(key));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Path resolve(String key) {
        Path p = root.resolve(key).normalize();
        if (!p.startsWith(root)) {
            throw new IllegalArgumentException("Illegal storage key");
        }
        return p;
    }
}
