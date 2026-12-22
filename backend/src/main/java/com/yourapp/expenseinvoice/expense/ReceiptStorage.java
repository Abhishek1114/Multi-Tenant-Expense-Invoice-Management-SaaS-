package com.yourapp.expenseinvoice.expense;

import org.springframework.core.io.Resource;

import java.io.IOException;
import java.io.InputStream;

/** Storage abstraction. Only a server-generated key is ever passed in, never a client-supplied path. */
public interface ReceiptStorage {
    void store(String key, InputStream in) throws IOException;
    Resource load(String key);
    void delete(String key);
}
