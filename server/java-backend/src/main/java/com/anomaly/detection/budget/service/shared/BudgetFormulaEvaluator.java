package com.anomaly.detection.budget.service.shared;

import com.anomaly.detection.budget.dto.BudgetConsumptionSourceDTO;
import com.anomaly.detection.budget.dto.BudgetFormulaDTO;
import com.anomaly.detection.budget.dto.BudgetTemplateDTO;
import com.anomaly.detection.budget.dto.FormulaTokenDTO;
import com.anomaly.detection.budget.service.preview.BudgetPreviewService;
import org.springframework.stereotype.Service;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class BudgetFormulaEvaluator {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(BudgetFormulaEvaluator.class);

    public double evalRemaining(BudgetTemplateDTO cfg, double allocated,
            Map<String, Double> byKind, List<BudgetConsumptionSourceDTO> sources) {
        BudgetFormulaDTO f = cfg.getFormula() != null ? cfg.getFormula() : new BudgetFormulaDTO();
        if (hasCustomFormula(f)) {
            Double custom = evalCustomRemaining(f, allocated, byKind);
            if (custom != null) return custom;
        }
        double total = allocated;
        for (BudgetConsumptionSourceDTO s : sources) {
            total -= includedSourceAmount(f, byKind, s);
        }
        return total;
    }

    private double evalTokens(List<FormulaTokenDTO> tokens, Map<String, Double> vars) {
        return evalRpn(toRpn(tokens, vars));
    }

    private boolean hasCustomFormula(BudgetFormulaDTO f) {
        return "CUSTOM".equalsIgnoreCase(String.valueOf(f.getMode()))
                && f.getTokens() != null
                && !f.getTokens().isEmpty();
    }

    private Double evalCustomRemaining(BudgetFormulaDTO f, double allocated, Map<String, Double> byKind) {
        try {
            return evalTokens(f.getTokens(), formulaVars(allocated, byKind));
        } catch (Exception e) {
            log.debug("Custom formula evaluation failed, falling back to default: {}", e.getMessage());
            return null;
        }
    }

    private Map<String, Double> formulaVars(double allocated, Map<String, Double> byKind) {
        Map<String, Double> vars = new LinkedHashMap<>();
        vars.put("allocatedbudget", allocated);
        vars.put("commandes", byKind.getOrDefault("COMMANDE", 0d));
        vars.put("factures", byKind.getOrDefault("FACTURE", 0d));
        vars.put("factureencours", byKind.getOrDefault(BudgetPreviewService.KIND_FACTURE_EN_COURS, 0d));
        return vars;
    }

    private double includedSourceAmount(BudgetFormulaDTO f, Map<String, Double> byKind, BudgetConsumptionSourceDTO source) {
        String kind = source.getKind() != null ? source.getKind().toUpperCase() : "";
        if ("COMMANDE".equals(kind)) {
            return Boolean.TRUE.equals(f.getIncludeOrders()) ? byKind.getOrDefault(source.getKind(), 0d) : 0d;
        }
        if (("FACTURE".equals(kind) || "INVOICE".equals(kind)) && !Boolean.FALSE.equals(f.getIncludeFactures())) {
            return byKind.getOrDefault(source.getKind(), 0d);
        }
        return 0d;
    }

    private List<Object> toRpn(List<FormulaTokenDTO> tokens, Map<String, Double> vars) {
        List<Object> rpn = new ArrayList<>();
        Deque<String> ops = new ArrayDeque<>();
        for (FormulaTokenDTO t : tokens) {
            appendToken(t, vars, rpn, ops);
        }
        while (!ops.isEmpty()) rpn.add(ops.pop());
        return rpn;
    }

    private void appendToken(FormulaTokenDTO token, Map<String, Double> vars, List<Object> rpn, Deque<String> ops) {
        String type = String.valueOf(token.getType());
        if ("op".equals(type)) {
            appendOperator(normalizeOp(token.getOp()), rpn, ops);
        } else if ("const".equals(type)) {
            rpn.add(token.getValue() != null ? token.getValue() : 0d);
        } else if ("var".equals(type)) {
            String name = token.getCol() != null ? token.getCol() : token.getLabel();
            rpn.add(vars.getOrDefault(String.valueOf(name).toLowerCase(), 0d));
        }
    }

    private void appendOperator(String op, List<Object> rpn, Deque<String> ops) {
        if ("(".equals(op)) {
            ops.push(op);
        } else if (")".equals(op)) {
            popUntilOpen(rpn, ops);
        } else {
            popPrecedingOperators(op, rpn, ops);
            ops.push(op);
        }
    }

    private void popUntilOpen(List<Object> rpn, Deque<String> ops) {
        while (!ops.isEmpty() && !"(".equals(ops.peek())) rpn.add(ops.pop());
        if (!ops.isEmpty()) ops.pop();
    }

    private void popPrecedingOperators(String op, List<Object> rpn, Deque<String> ops) {
        while (!ops.isEmpty() && !"(".equals(ops.peek()) && precedence(ops.peek()) >= precedence(op)) rpn.add(ops.pop());
    }

    private double evalRpn(List<Object> rpn) {
        Deque<Double> stack = new ArrayDeque<>();
        for (Object o : rpn) {
            if (o instanceof Double d) {
                stack.push(d);
            } else {
                applyRpnOperator(stack, (String) o);
            }
        }
        return stack.isEmpty() ? 0 : stack.pop();
    }

    private void applyRpnOperator(Deque<Double> stack, String op) {
        if ("(".equals(op) || ")".equals(op)) return;
        double b = stack.isEmpty() ? 0 : stack.pop();
        double a = stack.isEmpty() ? 0 : stack.pop();
        switch (op) {
            case "+" -> stack.push(a + b);
            case "-" -> stack.push(a - b);
            case "*" -> stack.push(a * b);
            case "/" -> stack.push(b == 0 ? 0 : a / b);
            default -> stack.push(b);
        }
    }

    private String normalizeOp(String op) {
        if (op == null) return "+";
        return switch (op) {
            case "＋" -> "+";
            case "−" -> "-";
            case "×" -> "*";
            case "÷" -> "/";
            default -> op;
        };
    }

    private int precedence(String op) {
        return ("*".equals(op) || "/".equals(op)) ? 2 : 1;
    }
}
