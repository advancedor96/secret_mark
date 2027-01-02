package dev.ding.secretmark;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MarksServiceTest {
    @Test
    void marksAndUnmarksExistingDay() {
        MemorySheet sheet = new MemorySheet();
        MarksService marks = new MarksService(sheet);

        marks.setMark("2027-01-04", true);
        assertEquals(List.of("2027-01-04"), marks.getMarkedDates(YearMonth.of(2027, 1)));
        assertEquals("did", sheet.rows.get(1).get(1));

        marks.setMark("2027-01-04", false);
        assertEquals(List.of(), marks.getMarkedDates(YearMonth.of(2027, 1)));
        assertEquals(List.of(List.of("Date", "Status")), sheet.rows);
    }

    @Test
    void unmarkDeletesDateAndCompactsBlankRows() {
        MemorySheet sheet = new MemorySheet();
        MarksService marks = new MarksService(sheet);
        marks.setMark("2027-01-01", true);
        marks.setMark("2027-01-02", true);
        marks.setMark("2027-01-03", true);
        sheet.rows.add(2, new ArrayList<>(List.of("2027-01-05", "")));
        sheet.rows.add(4, new ArrayList<>());

        marks.setMark("2027-01-01", false);

        assertEquals(List.of(
                List.of("Date", "Status"),
                List.of("2027-01-02", "did"),
                List.of("2027-01-03", "did")), sheet.rows);
    }

    @Test
    void readsOnlySelectedMonthAndAcceptsOtherMonths() {
        MarksService marks = new MarksService(new MemorySheet());
        marks.setMark("2027-01-31", true);
        marks.setMark("2027-02-01", true);

        assertEquals(List.of("2027-01-31"), marks.getMarkedDates(YearMonth.of(2027, 1)));
        assertEquals(List.of("2027-02-01"), marks.getMarkedDates(YearMonth.of(2027, 2)));
        assertEquals(List.of("2027-01-31", "2027-02-01"),
                marks.getMarkedDates(YearMonth.of(2027, 1), YearMonth.of(2027, 2)));
    }

    @Test
    void rejectsInvalidDates() {
        MarksService marks = new MarksService(new MemorySheet());
        assertThrows(ResponseStatusException.class, () -> marks.setMark("2027-02-30", true));
        assertThrows(ResponseStatusException.class, () -> marks.setMark("not-a-date", true));
    }

    @Test
    void rejectsUnexpectedSheetHeaders() {
        MemorySheet sheet = new MemorySheet();
        sheet.rows.set(0, new ArrayList<>(List.of("Wrong", "Status")));
        assertThrows(SheetAccessException.class,
                () -> new MarksService(sheet).getMarkedDates(YearMonth.of(2027, 1)));
    }

    private static class MemorySheet implements SheetStore {
        final List<List<String>> rows = new ArrayList<>();

        MemorySheet() {
            rows.add(new ArrayList<>(List.of("Date", "Status")));
        }

        @Override
        public List<List<String>> readRows() {
            return rows;
        }

        @Override
        public void updateStatus(int rowNumber, String status) {
            rows.get(rowNumber - 1).set(1, status);
        }

        @Override
        public void deleteRows(List<Integer> rowNumbers) {
            rowNumbers.stream().sorted((a, b) -> Integer.compare(b, a))
                    .forEach(rowNumber -> rows.remove(rowNumber - 1));
        }

        @Override
        public void append(String date, String status) {
            rows.add(new ArrayList<>(List.of(date, status)));
        }
    }
}
