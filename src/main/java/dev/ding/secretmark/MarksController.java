package dev.ding.secretmark;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/marks")
public class MarksController {
    private static final Logger log = LoggerFactory.getLogger(MarksController.class);
    private final MarksService marks;
    private final boolean marksEnabled;

    public MarksController(MarksService marks, @Value("${app.marks.enabled:true}") boolean marksEnabled) {
        this.marks = marks;
        this.marksEnabled = marksEnabled;
    }

    @GetMapping
    public Map<String, List<String>> getMarks(@RequestParam(name = "month", required = false) List<String> months) {
        requireMarksEnabled();
        try {
            YearMonth[] selectedMonths = months == null || months.isEmpty()
                    ? new YearMonth[] {YearMonth.now()}
                    : months.stream().map(YearMonth::parse).toArray(YearMonth[]::new);
            return Map.of("dates", marks.getMarkedDates(selectedMonths));
        } catch (DateTimeParseException error) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "month must be YYYY-MM", error);
        }
    }

    @PutMapping("/{date}")
    public MarkResult setMark(@PathVariable String date, @RequestBody MarkRequest request) {
        requireMarksEnabled();
        if (request.marked() == null) {
            throw new org.springframework.web.server.ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "marked must be true or false");
        }
        marks.setMark(date, request.marked());
        return new MarkResult(date, request.marked());
    }

    private void requireMarksEnabled() {
        if (!marksEnabled) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Marking is temporarily unavailable");
        }
    }

    @ExceptionHandler(SheetAccessException.class)
    public ProblemDetail sheetError(SheetAccessException error) {
        log.error("Google Sheet request failed", error);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY, error.getMessage());
        problem.setTitle("Google Sheet unavailable");
        return problem;
    }

    public record MarkRequest(Boolean marked) {
    }

    public record MarkResult(String date, boolean marked) {
    }
}
