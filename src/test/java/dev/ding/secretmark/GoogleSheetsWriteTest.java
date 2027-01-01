package dev.ding.secretmark;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GoogleSheetsWriteTest {
    @Test
    @EnabledIfSystemProperty(named = "verifySheetWrite", matches = "true")
    void appendsAndDeletesARealRow() {
        GoogleSheetsStore sheet = new GoogleSheetsStore(
                System.getenv().getOrDefault("APP_SHEET_ID", ""), "secret_mark");
        String marker = "__secret-mark-test-" + UUID.randomUUID() + "__";

        sheet.append(marker, "did");
        try {
            List<Integer> matchingRows = matchingRows(sheet.readRows(), marker);
            assertFalse(matchingRows.isEmpty(), "Test row was not appended");

            sheet.deleteRows(matchingRows);
            assertTrue(matchingRows(sheet.readRows(), marker).isEmpty(), "Test row was not deleted");
        } finally {
            List<Integer> leftoverRows = matchingRows(sheet.readRows(), marker);
            if (!leftoverRows.isEmpty()) sheet.deleteRows(leftoverRows);
        }
    }

    private static List<Integer> matchingRows(List<List<String>> rows, String marker) {
        List<Integer> result = new ArrayList<>();
        for (int index = 1; index < rows.size(); index++) {
            if (!rows.get(index).isEmpty() && marker.equals(rows.get(index).get(0))) {
                result.add(index + 1);
            }
        }
        return result;
    }
}
