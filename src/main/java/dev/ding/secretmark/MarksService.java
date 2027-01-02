package dev.ding.secretmark;

import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.springframework.http.HttpStatus.BAD_REQUEST;

@Service
public class MarksService {
    private final SheetStore sheet;

    public MarksService(SheetStore sheet) {
        this.sheet = sheet;
    }

    public List<String> getMarkedDates(YearMonth... months) {
        Set<YearMonth> wanted = Set.copyOf(Arrays.asList(months));
        List<List<String>> rows = checkedRows();
        List<String> dates = new ArrayList<>();
        for (int index = 1; index < rows.size(); index++) {
            List<String> row = rows.get(index);
            if (row.size() > 1 && "did".equals(row.get(1)) && isInMonths(row.get(0), wanted)) {
                dates.add(row.get(0));
            }
        }
        return dates;
    }

    public synchronized void setMark(String date, boolean marked) {
        if (!isValidDate(date)) {
            throw new ResponseStatusException(BAD_REQUEST, "date must be YYYY-MM-DD");
        }

        List<List<String>> rows = checkedRows();
        if (!marked) {
            List<Integer> rowsToDelete = new ArrayList<>();
            for (int index = 1; index < rows.size(); index++) {
                List<String> row = rows.get(index);
                if (isBlankRow(row) || (!row.isEmpty() && date.equals(row.get(0)))) {
                    rowsToDelete.add(index + 1);
                }
            }
            sheet.deleteRows(rowsToDelete);
            return;
        }

        for (int index = 1; index < rows.size(); index++) {
            List<String> row = rows.get(index);
            if (!row.isEmpty() && date.equals(row.get(0))) {
                sheet.updateStatus(index + 1, "did");
                return;
            }
        }
        sheet.append(date, "did");
    }

    private static boolean isBlankRow(List<String> row) {
        return row.size() < 2 || row.get(1).isBlank();
    }

    private List<List<String>> checkedRows() {
        List<List<String>> rows = sheet.readRows();
        if (rows.isEmpty() || rows.getFirst().size() < 2
                || !"Date".equals(rows.getFirst().get(0))
                || !"Status".equals(rows.getFirst().get(1))) {
            throw new SheetAccessException("Sheet headers must be Date and Status", null);
        }
        return rows;
    }

    private static boolean isInMonths(String text, Set<YearMonth> months) {
        try {
            return months.contains(YearMonth.from(LocalDate.parse(text)));
        } catch (RuntimeException error) {
            return false;
        }
    }

    private static boolean isValidDate(String text) {
        try {
            LocalDate.parse(text);
            return true;
        } catch (RuntimeException error) {
            return false;
        }
    }
}
