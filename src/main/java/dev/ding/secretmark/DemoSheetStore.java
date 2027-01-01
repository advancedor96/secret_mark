package dev.ding.secretmark;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
@Profile("demo")
public class DemoSheetStore implements SheetStore {
    private final List<List<String>> rows = new ArrayList<>();

    public DemoSheetStore() {
        rows.add(new ArrayList<>(List.of("Date", "Status")));
    }

    @Override
    public synchronized List<List<String>> readRows() {
        return rows.stream().map(List::copyOf).toList();
    }

    @Override
    public synchronized void updateStatus(int rowNumber, String status) {
        rows.get(rowNumber - 1).set(1, status);
    }

    @Override
    public synchronized void deleteRows(List<Integer> rowNumbers) {
        rowNumbers.stream().sorted((a, b) -> Integer.compare(b, a))
                .forEach(rowNumber -> rows.remove(rowNumber - 1));
    }

    @Override
    public synchronized void append(String date, String status) {
        rows.add(new ArrayList<>(List.of(date, status)));
    }
}
