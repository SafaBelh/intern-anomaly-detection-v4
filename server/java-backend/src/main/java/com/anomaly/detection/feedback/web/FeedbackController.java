package com.anomaly.detection.feedback.web;
import com.anomaly.detection.feedback.service.FeedbackService;
import com.anomaly.detection.feedback.dto.FeedbackDTO;

import com.anomaly.detection.alert.enums.AlertStatus;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.UUID;

@RestController
@RequestMapping("/feedback")
public class FeedbackController {

    private final FeedbackService feedbackService;

    public FeedbackController(FeedbackService feedbackService) {
        this.feedbackService = feedbackService;
    }

    @PostMapping("/{alertId}")
    public ResponseEntity<FeedbackDTO> process(
            @PathVariable UUID alertId,
            @Valid @RequestBody FeedbackRequest body) {
        return ResponseEntity.ok(feedbackService.process(alertId, body.decision(), body.comment()));
    }

    @GetMapping("/log")
    public ResponseEntity<Page<FeedbackDTO>> getLog(
            @RequestParam(required = false) UUID pipelineId,
            Pageable pageable) {
        return ResponseEntity.ok(feedbackService.getLog(pipelineId, pageable));
    }

    record FeedbackRequest(AlertStatus decision, String comment) {}
}
