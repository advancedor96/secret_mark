package dev.ding.secretmark;

import com.google.auth.oauth2.GoogleCredentials;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.List;

@Component
@Profile("!demo")
public class GoogleSheetsStore implements SheetStore {
    private static final String SHEETS_SCOPE = "https://www.googleapis.com/auth/spreadsheets";

    private final RestClient client = RestClient.create();
    private final String spreadsheetId;
    private final String sheetName;
    private GoogleCredentials credentials;

    public GoogleSheetsStore(@Value("${app.sheet.id}") String spreadsheetId,
                             @Value("${app.sheet.name}") String sheetName) {
        this.spreadsheetId = spreadsheetId;
        this.sheetName = sheetName;
    }

    @Override
    public List<List<String>> readRows() {
        try {
            ValueRange result = client.get()
                    .uri(URI.create(valuesUrl("A:B")))
                    .headers(headers -> headers.setBearerAuth(accessToken()))
                    .retrieve()
                    .body(ValueRange.class);
            return result == null || result.values() == null ? List.of() : result.values();
        } catch (RestClientException error) {
            throw new SheetAccessException("Could not read Google Sheet", error);
        }
    }

    @Override
    public void updateStatus(int rowNumber, String status) {
        try {
            client.put()
                    .uri(URI.create(valuesUrl("B" + rowNumber) + "?valueInputOption=RAW"))
                    .headers(headers -> headers.setBearerAuth(accessToken()))
                    .body(new ValueRange(List.of(List.of(status))))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException error) {
            throw new SheetAccessException("Could not update Google Sheet", error);
        }
    }

    @Override
    public void deleteRows(List<Integer> rowNumbers) {
        if (rowNumbers.isEmpty()) return;

        int sheetId = sheetId();
        List<BatchRequest> requests = rowNumbers.stream()
                .distinct()
                .sorted(Comparator.reverseOrder())
                .map(rowNumber -> new BatchRequest(new DeleteDimension(
                        new DimensionRange(sheetId, "ROWS", rowNumber - 1, rowNumber))))
                .toList();

        try {
            client.post()
                    .uri(URI.create(spreadsheetUrl() + ":batchUpdate"))
                    .headers(headers -> headers.setBearerAuth(accessToken()))
                    .body(new BatchUpdateRequest(requests))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException error) {
            throw new SheetAccessException("Could not delete Google Sheet rows", error);
        }
    }

    private int sheetId() {
        try {
            Spreadsheet metadata = client.get()
                    .uri(URI.create(spreadsheetUrl() + "?fields=sheets(properties(sheetId,title))"))
                    .headers(headers -> headers.setBearerAuth(accessToken()))
                    .retrieve()
                    .body(Spreadsheet.class);
            if (metadata != null && metadata.sheets() != null) {
                for (SheetInfo sheet : metadata.sheets()) {
                    if (sheet.properties() != null && sheetName.equals(sheet.properties().title())) {
                        return sheet.properties().sheetId();
                    }
                }
            }
            throw new SheetAccessException("Worksheet not found: " + sheetName, null);
        } catch (RestClientException error) {
            throw new SheetAccessException("Could not read Google Sheet metadata", error);
        }
    }

    @Override
    public void append(String date, String status) {
        try {
            client.post()
                    .uri(URI.create(valuesUrl("A:B") + ":append?valueInputOption=RAW&insertDataOption=INSERT_ROWS"))
                    .headers(headers -> headers.setBearerAuth(accessToken()))
                    .body(new ValueRange(List.of(List.of(date, status))))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException error) {
            throw new SheetAccessException("Could not update Google Sheet", error);
        }
    }

    private String valuesUrl(String range) {
        String quotedSheet = "'" + sheetName.replace("'", "''") + "'!" + range;
        String encodedRange = URLEncoder.encode(quotedSheet, StandardCharsets.UTF_8);
        return spreadsheetUrl() + "/values/" + encodedRange;
    }

    private String spreadsheetUrl() {
        if (spreadsheetId.isBlank()) {
            throw new SheetAccessException("APP_SHEET_ID is not set", null);
        }
        return "https://sheets.googleapis.com/v4/spreadsheets/" + spreadsheetId;
    }

    private synchronized String accessToken() {
        if (credentials == null) {
            try {
                credentials = GoogleCredentials.getApplicationDefault().createScoped(SHEETS_SCOPE);
            } catch (IOException error) {
                throw new SheetAccessException("Google credentials are unavailable", error);
            }
        }
        try {
            credentials.refreshIfExpired();
            return credentials.getAccessToken().getTokenValue();
        } catch (IOException error) {
            throw new SheetAccessException("Could not obtain Google access token", error);
        }
    }

    public record ValueRange(List<List<String>> values) {
    }

    public record Spreadsheet(List<SheetInfo> sheets) {
    }

    public record SheetInfo(SheetProperties properties) {
    }

    public record SheetProperties(int sheetId, String title) {
    }

    public record BatchUpdateRequest(List<BatchRequest> requests) {
    }

    public record BatchRequest(DeleteDimension deleteDimension) {
    }

    public record DeleteDimension(DimensionRange range) {
    }

    public record DimensionRange(int sheetId, String dimension, int startIndex, int endIndex) {
    }
}
