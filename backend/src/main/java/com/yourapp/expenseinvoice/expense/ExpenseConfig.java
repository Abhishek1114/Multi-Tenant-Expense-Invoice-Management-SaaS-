package com.yourapp.expenseinvoice.expense;

import jakarta.servlet.MultipartConfigElement;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.MultipartConfigFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.unit.DataSize;

@Configuration
@EnableConfigurationProperties(ExpenseProperties.class)
public class ExpenseConfig {

    /** Spring's default upload limit is 1 MB; align it with app.expense.max-receipt-size. */
    @Bean
    MultipartConfigElement multipartConfigElement(ExpenseProperties props) {
        MultipartConfigFactory f = new MultipartConfigFactory();
        f.setMaxFileSize(props.getMaxReceiptSize());
        f.setMaxRequestSize(DataSize.ofBytes(props.getMaxReceiptSize().toBytes() + 64 * 1024));
        return f.createMultipartConfig();
    }
}
