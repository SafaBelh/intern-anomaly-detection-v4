package com.anomaly.detection.budget.service.shared;

import com.anomaly.detection.budget.dto.BudgetConsumptionSourceDTO;
import com.anomaly.detection.budget.dto.BudgetFormulaDTO;
import com.anomaly.detection.budget.dto.BudgetTemplateDTO;
import com.anomaly.detection.budget.dto.FormulaTokenDTO;
import com.anomaly.detection.config.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static com.anomaly.detection.support.TenantFixtures.TENANT_A;
import static org.assertj.core.api.Assertions.assertThat;

class BudgetFormulaEvaluatorTest {
    private final BudgetFormulaEvaluator evaluator = new BudgetFormulaEvaluator();

    @BeforeEach void setTenant() { TenantContext.setTenantId(TENANT_A); }
    @AfterEach void clearTenant() { TenantContext.clear(); }

    private BudgetConsumptionSourceDTO source(String kind) {
        BudgetConsumptionSourceDTO source = new BudgetConsumptionSourceDTO();
        source.setKind(kind);
        return source;
    }

    private FormulaTokenDTO variable(String name) {
        FormulaTokenDTO token = new FormulaTokenDTO(); token.setType("var"); token.setCol(name); return token;
    }
    private FormulaTokenDTO operator(String operator) {
        FormulaTokenDTO token = new FormulaTokenDTO(); token.setType("op"); token.setOp(operator); return token;
    }
    private FormulaTokenDTO constant(double value) {
        FormulaTokenDTO token = new FormulaTokenDTO(); token.setType("const"); token.setValue(value); return token;
    }

    @Nested
    @DisplayName("formula modes")
    class FormulaModes {
        @Test void defaultFormulaHonorsFactureAndOrderFlags() {
            BudgetTemplateDTO config = new BudgetTemplateDTO();
            config.getFormula().setIncludeFactures(true);
            config.getFormula().setIncludeOrders(false);
            double remaining = evaluator.evalRemaining(config, 1000, Map.of("FACTURE", 300.0, "COMMANDE", 200.0), List.of(source("FACTURE"), source("COMMANDE")));
            assertThat(remaining).isEqualTo(700);
        }

        @Test void customTokensRespectArithmeticPrecedenceAndOrder() {
            BudgetTemplateDTO config = new BudgetTemplateDTO();
            BudgetFormulaDTO formula = config.getFormula();
            formula.setMode("CUSTOM");
            formula.setTokens(List.of(variable("allocatedbudget"), operator("-"), variable("factures"), operator("*"), constant(2)));
            assertThat(evaluator.evalRemaining(config, 1000, Map.of("FACTURE", 100.0), List.of())).isEqualTo(800);
        }

        @Test void divisionByZeroTokenReturnsGuardedZero() {
            BudgetTemplateDTO config = new BudgetTemplateDTO();
            config.getFormula().setMode("CUSTOM");
            config.getFormula().setTokens(List.of(variable("allocatedbudget"), operator("/"), constant(0)));
            assertThat(evaluator.evalRemaining(config, 1000, Map.of(), List.of())).isZero();
        }

        @Test void unknownVariableCurrentlySilentlyEvaluatesAsZero() {
            // FINDING #6: BF-4 requires an unknown token to be rejected clearly.
            BudgetTemplateDTO config = new BudgetTemplateDTO();
            config.getFormula().setMode("CUSTOM");
            config.getFormula().setTokens(List.of(variable("does_not_exist")));
            assertThat(evaluator.evalRemaining(config, 1000, Map.of(), List.of())).isZero();
        }
    }
}
