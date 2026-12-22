package com.yourapp.expenseinvoice.expense;

import com.yourapp.expenseinvoice.common.exception.BusinessRuleException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReceiptServiceTest {

    private static MockMultipartFile file(String type, byte[] bytes) {
        return new MockMultipartFile("file", "r.bin", type, bytes);
    }

    @Test
    void detectsRealTypeFromSignature() {
        assertThat(ReceiptService.detectType(file("application/pdf", "%PDF-1.7 x".getBytes()))).isEqualTo("application/pdf");
        assertThat(ReceiptService.detectType(file("image/png", new byte[]{(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10})))
                .isEqualTo("image/png");
        assertThat(ReceiptService.detectType(file("image/jpeg", new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0})))
                .isEqualTo("image/jpeg");
    }

    @Test
    void rejectsExecutablesAndText() {
        assertThatThrownBy(() -> ReceiptService.detectType(file("application/pdf", "MZ\u0090\u0000 exe".getBytes())))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> ReceiptService.detectType(file("text/plain", "hello world".getBytes())))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void sanitizesDisplayNames() {
        assertThat(ReceiptService.sanitize("../../etc/passwd")).isEqualTo("passwd");
        assertThat(ReceiptService.sanitize("C:\\temp\\a.pdf")).isEqualTo("a.pdf");
        assertThat(ReceiptService.sanitize("  ")).isEqualTo("receipt");
        assertThat(ReceiptService.sanitize(null)).isEqualTo("receipt");
        assertThat(ReceiptService.sanitize("a".repeat(300)).length()).isEqualTo(120);
    }
}
