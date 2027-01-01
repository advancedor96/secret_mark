package dev.ding.secretmark;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class GoogleSheetsConnectionTest {
    @Test
    @EnabledIfSystemProperty(named = "verifySheet", matches = "true")
    void readsConfiguredSheet() {
        GoogleSheetsStore sheet = new GoogleSheetsStore(
                System.getenv().getOrDefault("APP_SHEET_ID", ""), "secret_mark");
        List<List<String>> rows = sheet.readRows();

        assertFalse(rows.isEmpty(), "Google Sheet is empty");
        assertEquals(List.of("Date", "Status"), rows.getFirst());
    }
}
