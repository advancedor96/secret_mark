package dev.ding.secretmark;

import java.util.List;

public interface SheetStore {
    List<List<String>> readRows();

    void updateStatus(int rowNumber, String status);

    void deleteRows(List<Integer> rowNumbers);

    void append(String date, String status);
}
