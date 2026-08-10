package com.github.daoyou.simplestbook;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import org.junit.Test;

public class AmountExpressionTest {
    @Test
    public void evaluatesOperatorsWithPrecedence() {
        assertEquals(14, AmountExpression.evaluateToInt("2+3×4"));
        assertEquals(5, AmountExpression.evaluateToInt("20÷5+1"));
    }

    @Test
    public void roundsFractionalCurrencyToNearestInteger() {
        assertEquals(3, AmountExpression.evaluateToInt("5/2"));
    }

    @Test
    public void rejectsIncompleteAndZeroDivision() {
        assertThrows(IllegalArgumentException.class, () -> AmountExpression.evaluateToInt("1+"));
        assertThrows(IllegalArgumentException.class, () -> AmountExpression.evaluateToInt("1÷0"));
    }
}
