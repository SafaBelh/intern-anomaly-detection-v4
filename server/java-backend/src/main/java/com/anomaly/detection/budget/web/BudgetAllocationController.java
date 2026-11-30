package com.anomaly.detection.budget.web;

import com.anomaly.detection.config.TenantContext;
import com.anomaly.detection.budget.dto.BudgetAllocationDTO;
import com.anomaly.detection.budget.service.allocation.BudgetAllocationService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/budget/allocations")
public class BudgetAllocationController {
    private final BudgetAllocationService budgetAllocationService;

    public BudgetAllocationController(BudgetAllocationService budgetAllocationService) {
        this.budgetAllocationService = budgetAllocationService;
    }

    @GetMapping
    public ResponseEntity<List<BudgetAllocationDTO>> list(@RequestParam(required = false) UUID connectorId,
                                                          @RequestParam(required = false) Integer fiscalYear) {
        UUID tenantId = TenantContext.getTenantId();
        if (tenantId == null) return ResponseEntity.ok(List.of());
        return ResponseEntity.ok(budgetAllocationService.list(tenantId, connectorId, fiscalYear));
    }

    @PutMapping
    public ResponseEntity<List<BudgetAllocationDTO>> replace(@RequestParam(required = false) UUID connectorId,
                                                             @RequestParam Integer fiscalYear,
                                                             @RequestBody(required = false) List<BudgetAllocationDTO> allocations) {
        UUID tenantId = TenantContext.getTenantId();
        if (tenantId == null) return ResponseEntity.status(401).build();
        return ResponseEntity.ok(budgetAllocationService.replace(tenantId, connectorId, fiscalYear, allocations));
    }
}
