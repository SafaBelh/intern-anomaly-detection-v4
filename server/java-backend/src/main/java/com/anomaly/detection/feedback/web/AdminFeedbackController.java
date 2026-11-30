package com.anomaly.detection.feedback.web;
import com.anomaly.detection.feedback.dto.FeedbackDTO;

import com.anomaly.detection.dashboard.service.AdminService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import java.util.UUID;

@RestController
@RequestMapping("/admin/feedbacks")
@PreAuthorize("hasAuthority('ADMIN')")
public class AdminFeedbackController {

    private final AdminService adminService;

    public AdminFeedbackController(AdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping
    public ResponseEntity<Page<FeedbackDTO>> getAll(Pageable pageable) {
        return ResponseEntity.ok(adminService.getAllFeedbacks(pageable));
    }

    @GetMapping("/tenant/{tenantId}")
    public ResponseEntity<Page<FeedbackDTO>> getByTenant(@PathVariable UUID tenantId, Pageable pageable) {
        return ResponseEntity.ok(adminService.getFeedbacksByTenant(tenantId, pageable));
    }
}
